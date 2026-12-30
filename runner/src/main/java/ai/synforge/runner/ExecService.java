package ai.synforge.runner;

import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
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
        NODE, JAVA, PYTHON;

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

    private static final Logger log = LoggerFactory.getLogger(ExecService.class);
    private static final String USER = "10001:10001";
    private static final Duration DOCKER_TIMEOUT = Duration.ofSeconds(60);
    private static final Duration DRAIN_TIMEOUT = Duration.ofSeconds(10);

    // The scripts contain no double quotes, because Java does not escape them for Windows programs.

    /**
     * Prints a marker, then runs the command it reads from standard input. Without the marker, a Docker error
     * would look like a failed command.
     */
    private static final String STARTED = "started\n";
    private static final String RUN_COMMAND =
            "c=$(cat); IFS=; set -f; echo started; exec bash -c $c </dev/null 2>&1";

    /** Kills everything except process 1 and itself, and succeeds only when nothing else is left. */
    private static final String KILL_ALL = "for ((i = 0; i < 50; i++)); do kill -9 -1 2>/dev/null; "
            + "p=(/proc/[0-9]*); ((${#p[@]} <= 2)) && exit 0; sleep 0.05; done; exit 1";

    private final SandboxRuntime runtime;
    private final SandboxLimits limits;
    private final Map<UUID, ReentrantLock> sandboxes = new ConcurrentHashMap<>();

    ExecService(SandboxRuntime runtime, SandboxLimits limits) {
        this.runtime = runtime;
        this.limits = limits;
    }

    UUID create(Stack stack) {
        UUID id = UUID.randomUUID();
        try {
            docker(createCommand(id, stack));
        } catch (SandboxException e) {
            // The container may exist even though Docker reported an error or was too slow.
            removeQuietly(id);
            throw e;
        }
        sandboxes.put(id, new ReentrantLock());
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
        ReentrantLock lock = sandboxes.get(id);
        if (lock == null) {
            throw new SandboxException("Unknown sandbox " + id);
        }
        if (!lock.tryLock()) {
            // Killing the processes of one command would also kill those of the other.
            throw new IllegalStateException("Sandbox " + id + " is already running a command");
        }
        try {
            return run(id, command, timeout);
        } finally {
            lock.unlock();
        }
    }

    private ExecResult run(UUID id, String command, Duration timeout) {
        long start = System.nanoTime();
        Process process = start(List.of("exec", "--interactive", container(id), "bash", "-c", RUN_COMMAND));
        var limiter = new OutputLimiter((int) limits.maxOutput().toBytes());
        var marker = new byte[STARTED.length()];
        Thread reader = Thread.ofVirtual().start(() -> {
            try (var in = process.getInputStream()) {
                in.readNBytes(marker, 0, marker.length);
                limiter.readAll(in);
            } catch (IOException e) {
                log.debug("Output of sandbox {} ended early", id, e);
            }
        });
        // Written by its own thread, so a sandbox that does not read cannot block the timeout.
        Thread.ofVirtual().start(() -> {
            try (var out = process.getOutputStream()) {
                out.write(command.getBytes(StandardCharsets.UTF_8));
            } catch (IOException e) {
                log.debug("Sandbox {} did not read its command", id, e);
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
            boolean started = new String(marker, StandardCharsets.US_ASCII).equals(STARTED);
            if (!started && finished) {
                throw new SandboxException("The command could not be started in sandbox " + id);
            }
            // If the sandbox was lost, the exit code may come from Docker and not from the command.
            Integer exitCode = finished && clean ? process.exitValue() : null;
            return new ExecResult(exitCode, !finished, !clean, limiter.output(), durationMs);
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

    private static void docker(List<String> arguments) {
        Process process = start(arguments);
        var output = new OutputLimiter(4096);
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
