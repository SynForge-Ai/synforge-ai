package ai.synforge.runner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import ai.synforge.runner.ExecService.ExecResult;
import ai.synforge.runner.ExecService.Stack;
import java.io.IOException;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.util.unit.DataSize;

/** Runs real containers, so it needs Docker. Uses runc; the same attacks run on gVisor in P6-01. */
@Timeout(120)
@Execution(ExecutionMode.CONCURRENT)
class ExecServiceIT {

    private static final Duration LONG = Duration.ofSeconds(30);

    private final ExecService service = service(Duration.ofMinutes(5));

    @BeforeAll
    @Timeout(600)
    static void buildImage() throws Exception {
        host("docker", "build", "-q", "-t", Stack.NODE.image(), "images/node");
    }

    @AfterEach
    void cleanUp() {
        service.destroyAll();
    }

    @Test
    void returnsOutputAndExitCode() {
        UUID id = service.create(Stack.NODE);

        ExecResult result = service.exec(id, "echo \"a  'b' *\"\necho err >&2\nexit 3", LONG);

        assertThat(result.exitCode()).isEqualTo(3);
        assertThat(result.output().text()).isEqualTo("a  'b' *\nerr\n");
        assertThat(result.timedOut()).isFalse();
        assertThat(result.sandboxLost()).isFalse();
    }

    @Test
    void keepsFilesBetweenCommandsButNotBetweenSandboxes() {
        UUID first = service.create(Stack.NODE);
        UUID second = service.create(Stack.NODE);
        run(first, "echo hi > file");

        assertThat(run(first, "cat file").output().text()).isEqualTo("hi\n");
        assertThat(run(second, "ls -A").output().text()).isEmpty();
    }

    @Test
    void killsTheWholeProcessTreeOnTimeout() {
        UUID id = service.create(Stack.NODE);

        ExecResult result = service.exec(
                id, "trap '' TERM; echo begin; (setsid sleep 987 &) ; sleep 987", Duration.ofSeconds(2));

        assertThat(result.timedOut()).isTrue();
        assertThat(result.exitCode()).isNull();
        assertThat(result.sandboxLost()).isFalse();
        assertThat(result.output().text()).isEqualTo("begin\n");
        assertThat(result.durationMs()).isLessThan(10_000);
        assertNothingLeft(id);
    }

    @Test
    void killsBackgroundProcessesAfterANormalExit() {
        UUID id = service.create(Stack.NODE);

        assertThat(run(id, "setsid sleep 987 >/dev/null 2>&1 & echo ok").exitCode()).isZero();
        assertNothingLeft(id);
    }

    @Test
    void capsOutput() {
        ExecResult result = run(service.create(Stack.NODE), "head -c 5000000 /dev/zero | tr '\\0' x; echo END");

        assertThat(result.exitCode()).isZero();
        assertThat(result.output().truncated()).isTrue();
        assertThat(result.output().totalBytes()).isEqualTo(5_000_004);
        assertThat(result.output().text()).endsWith("END\n").hasSizeLessThan(11_000);
    }

    @Test
    void survivesAForkBomb() {
        UUID id = service.create(Stack.NODE);

        ExecResult result = service.exec(id, "f() { f | f & }; f; sleep 60", Duration.ofSeconds(3));

        assertThat(result.exitCode() == null || result.exitCode() != 0).isTrue();
        // Either everything was killed, or the sandbox itself was destroyed.
        if (result.sandboxLost()) {
            assertThatExceptionOfType(SandboxException.class).isThrownBy(() -> run(id, "true"));
        } else {
            assertNothingLeft(id);
        }
    }

    @Test
    void limitsProcessesDiskAndMemory() {
        UUID id = service.create(Stack.NODE);

        assertThat(run(id, "cat /sys/fs/cgroup/pids.max").output().text()).isEqualTo("64\n");
        assertThat(run(id, "cat /sys/fs/cgroup/memory.swap.max").output().text()).isEqualTo("0\n");
        assertThat(run(id, "cat /sys/fs/cgroup/cpu.max").output().text()).isEqualTo("100000 100000\n");
        for (String folder : new String[] {"/workspace", "/home/sandbox", "/tmp"}) {
            ExecResult full = run(id, "head -c 100000000 /dev/zero > " + folder + "/big; s=$?; rm " + folder
                    + "/big; exit $s");
            assertThat(full.exitCode()).as(folder).isEqualTo(1);
            assertThat(full.output().text()).contains("No space left on device");
        }
        ExecResult memory = run(id, "node -e 'const a=[];for(;;)a.push(Buffer.alloc(1e7,1))'");
        assertThat(memory.sandboxLost() || memory.exitCode() != 0).isTrue();
    }

    @Test
    void isLockedDown() {
        UUID id = service.create(Stack.NODE);

        assertThat(run(id, "id -u; id -g").output().text()).isEqualTo("10001\n10001\n");
        assertThat(run(id, "grep -E 'CapEff|CapBnd|NoNewPrivs' /proc/self/status | tr -d '\\t '").output().text()
                .lines()).containsExactlyInAnyOrder(
                        "CapBnd:0000000000000000", "CapEff:0000000000000000", "NoNewPrivs:1");
        assertThat(run(id, "touch /probe || touch /etc/probe || touch /var/tmp/probe").exitCode()).isNotZero();
        assertThat(run(id, "ls /var/run/docker.sock").exitCode()).isNotZero();
    }

    /** Uses addresses as well as a name, so a failing name lookup alone cannot pass the test. */
    @Test
    void hasNoNetwork() {
        UUID id = service.create(Stack.NODE);

        assertThat(run(id, "ls /sys/class/net | grep -v -e '^lo$' -e tunl -e sit -e ip6 -e gre -e erspan -e vti")
                .output().text()).isEmpty();
        for (String host : new String[] {"1.1.1.1", "169.254.169.254", "172.17.0.1", "host.docker.internal"}) {
            assertThat(run(id, "timeout 5 bash -c '</dev/tcp/" + host + "/80'").exitCode()).as(host).isNotZero();
        }
    }

    /** The runner's own environment must not leak in. */
    @Test
    void passesNoEnvironmentOfTheRunner() {
        String names = run(service.create(Stack.NODE), "env | cut -d= -f1").output().text();

        assertThat(names.lines()).isSubsetOf(
                "PATH", "HOME", "HOSTNAME", "PWD", "SHLVL", "_", "NODE_VERSION", "YARN_VERSION", "OLDPWD");
    }

    @Test
    void refusesASecondCommandAtTheSameTime() throws Exception {
        UUID id = service.create(Stack.NODE);
        var first = CompletableFuture.supplyAsync(() -> run(id, "sleep 3"));
        Thread.sleep(1000);

        assertThatIllegalStateException().isThrownBy(() -> run(id, "true"));
        assertThat(first.join().exitCode()).isZero();
    }

    @Test
    void refusesInvalidInput() {
        UUID id = service.create(Stack.NODE);

        assertThatIllegalArgumentException().isThrownBy(() -> run(id, " "));
        assertThatIllegalArgumentException().isThrownBy(() -> service.exec(id, "true", Duration.ZERO));
        assertThatIllegalArgumentException().isThrownBy(() -> service.exec(id, "true", Duration.ofHours(1)));
        assertThatExceptionOfType(SandboxException.class).isThrownBy(() -> run(UUID.randomUUID(), "true"));
    }

    @Test
    void destroyRemovesTheContainerAndCanBeRepeated() throws Exception {
        UUID id = service.create(Stack.NODE);
        assertThat(containers(id)).isNotEmpty();

        service.destroy(id);
        service.destroy(id);

        assertThat(containers(id)).isEmpty();
    }

    /** Counts all sandboxes of the machine, also those of a runner that crashed. */
    @Test
    void refusesMoreSandboxesThanTheMachineCanHold() {
        service.create(Stack.NODE);

        assertThatExceptionOfType(SandboxException.class)
                .isThrownBy(() -> service(Duration.ofMinutes(5), 1).create(Stack.NODE))
                .withMessageContaining("in use");
    }

    /** A command that ran in a dead sandbox must not look like a failed command. */
    @Test
    void reportsASandboxThatDied() throws Exception {
        UUID id = service.create(Stack.NODE);
        host("docker", "rm", "-f", "synforge-sandbox-" + id);

        assertThatExceptionOfType(SandboxException.class).isThrownBy(() -> run(id, "true"));
    }

    @Test
    void sandboxRemovesItselfAfterItsLifetime() throws Exception {
        UUID id = service(Duration.ofSeconds(2)).create(Stack.NODE);

        for (int i = 0; i < 40 && !containers(id).isEmpty(); i++) {
            Thread.sleep(500);
        }
        assertThat(containers(id)).isEmpty();
    }

    private void assertNothingLeft(UUID id) {
        // Process 1, this shell and nothing else, not even an ended process that was not collected. It looks more
        // than once, because process 1 briefly starts a child of its own.
        assertThat(run(id, "for i in {1..20}; do p=(/proc/[0-9]*); ((${#p[@]} == 2)) && exit 0; sleep 0.05; done; "
                + "exit 1").exitCode()).isZero();
    }

    private ExecResult run(UUID id, String command) {
        return service.exec(id, command, LONG);
    }

    private static ExecService service(Duration lifetime) {
        return service(lifetime, 100);
    }

    private static ExecService service(Duration lifetime, int maxSandboxes) {
        var environment = new MockEnvironment();
        environment.setActiveProfiles("local");
        var disk = DataSize.ofMegabytes(32);
        return new ExecService(new SandboxRuntime("runc", environment), new SandboxLimits(1,
                DataSize.ofMegabytes(512), 64, disk, disk, disk, DataSize.ofBytes(10_000),
                DataSize.ofKilobytes(100), disk, maxSandboxes,
                Duration.ofMinutes(1), lifetime));
    }

    private static String containers(UUID id) throws Exception {
        return host("docker", "ps", "-aq", "--filter", "name=synforge-sandbox-" + id);
    }

    private static String host(String... command) throws IOException, InterruptedException {
        Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        String output = new String(process.getInputStream().readAllBytes());
        assertThat(process.waitFor()).as(output).isZero();
        return output.strip();
    }
}
