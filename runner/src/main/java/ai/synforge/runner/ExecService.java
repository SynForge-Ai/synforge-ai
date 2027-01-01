package ai.synforge.runner;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.annotation.PreDestroy;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.FilterInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;

/**
 * Creates sandboxes and runs untrusted commands in them (Reference section 18): non-root, read-only root file
 * system, no capabilities, no network, and limits on CPU, memory, processes and disk.
 */
@Service
@EnableConfigurationProperties(SandboxLimits.class)
class ExecService {

    /** The base images of D-05. */
    enum Stack {
        @JsonProperty("node") NODE,
        @JsonProperty("java") JAVA,
        @JsonProperty("python") PYTHON;

        String image() {
            return "synforge/sandbox-" + name().toLowerCase(Locale.ROOT) + ":dev";
        }
    }

    /**
     * @param exitCode null if the command did not finish by itself
     * @param sandboxLost the sandbox had to be destroyed, so its files are gone
     */
    record ExecResult(
            Integer exitCode, boolean timedOut, boolean sandboxLost, OutputLimiter.Output output, long durationMs) {
    }

    /** {@code baseTree} is the git tree of the uploaded files, null before the upload. Guarded by {@code lock}. */
    private static final class Sandbox {
        private final ReentrantLock lock = new ReentrantLock();
        private String baseTree;
    }

    /** @param exitCode null if the script did not finish by itself, or the sandbox was lost */
    private record Finished(Integer exitCode, boolean timedOut, boolean sandboxLost, long durationMs) {
    }

    /** Fails once the limit is passed, whatever length the caller announced. */
    private static final class LimitedStream extends FilterInputStream {
        private final long max;
        private long count;
        private volatile boolean exceeded;

        private LimitedStream(InputStream in, long max) {
            super(in);
            this.max = max;
        }

        @Override
        public int read() throws IOException {
            byte[] one = new byte[1];
            return read(one, 0, 1) == -1 ? -1 : one[0] & 0xFF;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            int n = super.read(buffer, offset, length);
            count += Math.max(n, 0);
            if (count > max) {
                exceeded = true;
                throw new IOException("The input is larger than " + max + " bytes");
            }
            return n;
        }
    }

    private interface OutputReader {
        void read(InputStream in) throws IOException;
    }

    private static final Logger log = LoggerFactory.getLogger(ExecService.class);
    private static final String USER = "10001:10001";
    private static final Duration DOCKER_TIMEOUT = Duration.ofSeconds(60);
    private static final Duration DRAIN_TIMEOUT = Duration.ofSeconds(10);
    /** Longer than Tomcat waits for a slow client (20 seconds), so the thread that reads from it has ended. */
    private static final Duration INPUT_TIMEOUT = Duration.ofSeconds(30);
    private static final Duration TRANSFER_TIMEOUT = Duration.ofMinutes(2);
    private static final int EMBEDDED_REPOSITORY = 3;

    // The scripts contain no double quotes, because Java does not escape them for Windows programs.

    /**
     * Prints a marker, then runs the command it reads from standard input. Without the marker, a Docker error
     * would look like a failed command.
     */
    private static final String STARTED = "started\n";
    private static final String RUN_COMMAND =
            "c=$(cat); IFS=; set -f; echo started; exec bash -c $c </dev/null 2>&1";

    /**
     * The baseline is kept outside {@code /workspace}, so the project does not see it. Commands in the sandbox can
     * still damage it. That can only make the diff fail or give a patch that does not apply: what is committed is
     * always the patch itself.
     */
    private static final String GIT = "export GIT_DIR=/home/sandbox/.synforge-base GIT_WORK_TREE=/workspace "
            + "GIT_CONFIG_GLOBAL=/dev/null GIT_CONFIG_NOSYSTEM=1; ";

    /** Unpacks inside the sandbox, so a hostile archive cannot reach the runner. Prints the baseline tree last. */
    private static final String UPLOAD = "echo started; set -e; " + GIT
            + "tar -xzf - -C /workspace; git init -q; "
            // Compare exact bytes, whatever the .gitattributes of the project say.
            + "echo '* -text !eol !filter !ident !working-tree-encoding !diff' > $GIT_DIR/info/attributes; "
            // Forced, because a project can track files that its .gitignore names.
            + "git add -A -f; git write-tree";

    /** Uses an index of its own, so a diff changes nothing. New files that .gitignore names are left out. */
    private static final String DIFF = "echo started; IFS=; set -f; " + GIT
            + "export GIT_INDEX_FILE=$GIT_DIR/diff-index; "
            + "e=$({ rm -f $GIT_INDEX_FILE $GIT_INDEX_FILE.lock && git read-tree $1 && git add -A; } 2>&1) "
            + "|| { echo $e; exit 1; }; "
            // Git would record such a folder as a bare commit ID, and its files would be lost.
            + "git ls-files -s | grep -q ^160000 && exit " + EMBEDDED_REPOSITORY + "; "
            // Without renames, so that both paths are visible to path rules.
            + "exec git diff-index --cached -p --binary --full-index --no-renames --no-color --no-ext-diff "
            + "--no-textconv --src-prefix=a/ --dst-prefix=b/ $1 2>/dev/null";

    /** Kills everything except process 1 and itself, and succeeds only when nothing else is left. */
    private static final String KILL_ALL = "for ((i = 0; i < 50; i++)); do kill -9 -1 2>/dev/null; "
            + "p=(/proc/[0-9]*); ((${#p[@]} <= 2)) && exit 0; sleep 0.05; done; exit 1";

    private final SandboxRuntime runtime;
    private final SandboxLimits limits;
    private final Map<UUID, Sandbox> sandboxes = new ConcurrentHashMap<>();

    ExecService(SandboxRuntime runtime, SandboxLimits limits) {
        this.runtime = runtime;
        this.limits = limits;
    }

    /**
     * One at a time, so that the count is right.
     *
     * @throws SandboxException if the sandbox could not be created, or all are in use
     */
    synchronized UUID create(Stack stack) {
        // Asks Docker, because that also counts sandboxes left by a crash and not those that ended by themselves.
        long running = docker(List.of("ps", "--quiet", "--filter", "label=ai.synforge.sandbox")).lines()
                .filter(line -> line.matches("[0-9a-f]+")).count();
        if (running >= limits.maxSandboxes()) {
            throw new SandboxException("All " + limits.maxSandboxes() + " sandboxes are in use");
        }
        UUID id = UUID.randomUUID();
        try {
            docker(createCommand(id, stack));
        } catch (SandboxException e) {
            // The container may exist even though Docker reported an error or was too slow.
            removeQuietly(id);
            throw e;
        }
        sandboxes.put(id, new Sandbox());
        return id;
    }

    List<String> createCommand(UUID id, Stack stack) {
        String memory = bytes(limits.memory().toBytes());
        String owner = ",nosuid,nodev,exec,uid=10001,gid=10001,mode=0700,size=";
        return List.of("run", "--detach", "--interactive", "--rm", "--pull", "never",
                "--name", container(id), "--label", "ai.synforge.sandbox", "--log-driver", "none",
                "--runtime", runtime.name(),
                "--user", USER, "--read-only", "--network", "none",
                "--cap-drop", "ALL", "--security-opt", "no-new-privileges",
                "--cpus", String.valueOf(limits.cpus()),
                "--memory", memory, "--memory-swap", memory,
                "--pids-limit", String.valueOf(limits.pids()),
                "--tmpfs", "/workspace:rw" + owner + limits.workspace().toBytes(),
                "--tmpfs", "/home/sandbox:rw" + owner + limits.home().toBytes(),
                "--tmpfs", "/tmp:rw,nosuid,nodev,exec,mode=1777,size=" + limits.tmp().toBytes(),
                "--workdir", "/workspace", "--entrypoint", "bash", stack.image(),
                // Process 1 ends the sandbox after its maximum lifetime. Bash collects ended background processes
                // only when it starts a child, hence the empty subshell. Otherwise they fill the process limit.
                "-c", "while ((SECONDS < " + limits.maxLifetime().toSeconds() + ")); do read -r -t 0.2; (:); done");
    }

    /**
     * Runs one shell command in {@code /workspace}. All its processes are killed afterwards, including any
     * left in the background.
     *
     * @throws SandboxException if the command could not be started
     */
    ExecResult exec(UUID id, String command, Duration timeout) {
        if (command == null || command.isBlank() || command.indexOf('\0') >= 0) {
            throw new IllegalArgumentException("command must not be blank or contain a null character");
        }
        if (timeout.isNegative() || timeout.isZero() || timeout.compareTo(limits.maxTimeout()) > 0) {
            throw new IllegalArgumentException("timeout must be above 0 and at most " + limits.maxTimeout());
        }
        return locked(id, sandbox -> {
            var limiter = new OutputLimiter((int) limits.maxOutput().toBytes());
            var input = new ByteArrayInputStream(command.getBytes(StandardCharsets.UTF_8));
            Finished end = run(id, List.of(RUN_COMMAND), input, limiter::readAll, timeout);
            return new ExecResult(
                    end.exitCode(), end.timedOut(), end.sandboxLost(), limiter.output(), end.durationMs());
        });
    }

    /**
     * Unpacks a gzipped tar into {@code /workspace} and remembers it as the baseline for {@link #diff}. Works once
     * per sandbox. If it fails, the sandbox is destroyed, because its files may be incomplete.
     *
     * @throws IllegalArgumentException if the archive is damaged, too large or does not fit
     */
    void upload(UUID id, InputStream archive) {
        locked(id, sandbox -> {
            if (sandbox.baseTree != null) {
                throw new IllegalStateException("Sandbox " + id + " already has its files");
            }
            try {
                var limiter = new OutputLimiter(4096);
                var input = new LimitedStream(archive, limits.maxUpload().toBytes());
                Finished end = run(id, List.of(UPLOAD), input, limiter::readAll, TRANSFER_TIMEOUT);
                if (input.exceeded) {
                    throw new IllegalArgumentException("The archive is larger than " + limits.maxUpload());
                }
                if (end.exitCode() == null) {
                    throw new SandboxException("The upload to sandbox " + id + " did not finish");
                }
                String output = limiter.output().text().strip();
                if (end.exitCode() != 0) {
                    throw new IllegalArgumentException("The archive could not be unpacked: " + output);
                }
                String tree = output.substring(output.lastIndexOf('\n') + 1);
                if (!tree.matches("[0-9a-f]{40}")) {
                    throw new SandboxException("The upload to sandbox " + id + " gave no baseline");
                }
                sandbox.baseTree = tree;
                return null;
            } catch (RuntimeException e) {
                destroy(id);
                throw e;
            }
        });
    }

    /**
     * All changes since the upload as a git patch, empty if there are none. As bytes, because files can have any
     * encoding. The content is untrusted.
     *
     * @throws DiffException if there is no usable patch; it is never cut, because a part of it would be wrong code
     */
    byte[] diff(UUID id) {
        return locked(id, sandbox -> {
            if (sandbox.baseTree == null) {
                throw new IllegalStateException("Sandbox " + id + " has no uploaded files");
            }
            int max = (int) limits.maxDiff().toBytes();
            var patch = new AtomicReference<byte[]>();
            Finished end = run(id, List.of(DIFF, "bash", sandbox.baseTree), InputStream.nullInputStream(), in -> {
                byte[] start = in.readNBytes(max + 1);
                in.transferTo(OutputStream.nullOutputStream());
                patch.set(start);
            }, TRANSFER_TIMEOUT);
            byte[] bytes = patch.get();
            if (end.exitCode() == null || bytes == null) {
                throw new SandboxException("The diff of sandbox " + id + " did not finish");
            }
            if (end.exitCode() == EMBEDDED_REPOSITORY) {
                throw new DiffException("A folder in the workspace is a git repository of its own");
            }
            if (end.exitCode() != 0) {
                String reason = new String(bytes, 0, Math.min(bytes.length, 1000), StandardCharsets.UTF_8);
                throw new DiffException("Git could not compare the files: " + reason.strip());
            }
            if (bytes.length > max) {
                throw new DiffException("The changes are larger than " + limits.maxDiff());
            }
            return bytes;
        });
    }

    private <T> T locked(UUID id, Function<Sandbox, T> action) {
        Sandbox sandbox = sandboxes.get(id);
        if (sandbox == null) {
            throw new UnknownSandboxException();
        }
        if (!sandbox.lock.tryLock()) {
            // Killing the processes of one command would also kill those of the other.
            throw new IllegalStateException("Sandbox " + id + " is already running a command");
        }
        try {
            return action.apply(sandbox);
        } finally {
            sandbox.lock.unlock();
        }
    }

    /** @param script a bash script that first prints {@link #STARTED}, and its arguments */
    private Finished run(UUID id, List<String> script, InputStream input, OutputReader output, Duration timeout) {
        long start = System.nanoTime();
        var arguments = new ArrayList<>(List.of("exec", "--interactive", container(id), "bash", "-c"));
        arguments.addAll(script);
        Process process = start(arguments);
        var marker = new byte[STARTED.length()];
        Thread reader = Thread.ofVirtual().start(() -> {
            try (var in = process.getInputStream()) {
                in.readNBytes(marker, 0, marker.length);
                output.read(in);
            } catch (IOException e) {
                log.debug("Output of sandbox {} ended early", id, e);
            }
        });
        // Written by its own thread, so a sandbox that does not read cannot block the timeout.
        Thread writer = Thread.ofVirtual().start(() -> {
            try (var out = process.getOutputStream()) {
                input.transferTo(out);
            } catch (IOException e) {
                log.debug("Sandbox {} did not read its input", id, e);
            }
        });

        try {
            boolean finished = process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS);
            long durationMs = Duration.ofNanos(System.nanoTime() - start).toMillis();
            boolean clean = killAll(id);
            if (!clean) {
                destroy(id);
            }
            if (!reader.join(DRAIN_TIMEOUT)) {
                process.destroyForcibly();
                reader.join(DRAIN_TIMEOUT);
            }
            // The input can belong to an HTTP request, so nothing may read it after this method returns.
            process.destroyForcibly();
            if (!writer.join(INPUT_TIMEOUT)) {
                log.error("The input of sandbox {} is still being read", id);
            }
            boolean started = new String(marker, StandardCharsets.US_ASCII).equals(STARTED);
            if (!started && finished) {
                throw new SandboxException("The command could not be started in sandbox " + id);
            }
            // If the sandbox was lost, the exit code may come from Docker and not from the command.
            Integer exitCode = finished && clean ? process.exitValue() : null;
            return new Finished(exitCode, !finished, !clean, durationMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            destroy(id);
            throw new SandboxException("Interrupted while running a command in sandbox " + id, e);
        } finally {
            process.destroyForcibly();
        }
    }

    private boolean killAll(UUID id) {
        try {
            docker(List.of("exec", container(id), "bash", "-c", KILL_ALL));
            return true;
        } catch (SandboxException e) {
            log.warn("Could not clean sandbox {}, destroying it: {}", id, e.getMessage());
            return false;
        }
    }

    /** Safe to call more than once, and while a command is running. */
    void destroy(UUID id) {
        if (sandboxes.remove(id) != null) {
            removeQuietly(id);
        }
    }

    @PreDestroy
    void destroyAll() {
        List.copyOf(sandboxes.keySet()).forEach(this::destroy);
    }

    private void removeQuietly(UUID id) {
        // Removing must also work on an interrupted thread.
        boolean interrupted = Thread.interrupted();
        try {
            docker(List.of("rm", "--force", container(id)));
        } catch (SandboxException e) {
            log.error("Could not remove sandbox {}; it ends after its maximum lifetime", id, e);
        } finally {
            if (interrupted) {
                Thread.currentThread().interrupt();
            }
        }
    }

    /** @return what Docker printed, cut in the middle if it is long */
    private static String docker(List<String> arguments) {
        Process process = start(arguments);
        var output = new OutputLimiter(16_384);
        Thread reader = Thread.ofVirtual().start(() -> {
            try (var in = process.getInputStream()) {
                output.readAll(in);
            } catch (IOException e) {
                log.debug("Docker output ended early", e);
            }
        });
        try {
            process.getOutputStream().close();
            if (!process.waitFor(DOCKER_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS)) {
                throw new SandboxException("docker " + arguments.getFirst() + " did not finish in time");
            }
            reader.join(DRAIN_TIMEOUT);
            if (process.exitValue() != 0) {
                throw new SandboxException("docker " + arguments.getFirst() + " failed: " + output.output().text());
            }
            return output.output().text();
        } catch (IOException e) {
            throw new SandboxException("docker " + arguments.getFirst() + " failed", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new SandboxException("Interrupted during docker " + arguments.getFirst(), e);
        } finally {
            process.destroyForcibly();
        }
    }

    private static Process start(List<String> arguments) {
        var command = new ArrayList<String>();
        command.add("docker");
        command.addAll(arguments);
        try {
            return new ProcessBuilder(command).redirectErrorStream(true).start();
        } catch (IOException e) {
            throw new SandboxException("Docker is not available", e);
        }
    }

    private static String container(UUID id) {
        return "synforge-sandbox-" + id;
    }

    private static String bytes(long bytes) {
        return bytes + "b";
    }
}
