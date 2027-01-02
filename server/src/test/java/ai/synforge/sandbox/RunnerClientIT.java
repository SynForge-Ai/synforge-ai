package ai.synforge.sandbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import ai.synforge.sandbox.RunnerClient.ExecResult;
import ai.synforge.sandbox.RunnerClient.Sandbox;
import ai.synforge.sandbox.RunnerClient.Stack;
import ai.synforge.sandbox.RunnerException.Code;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.zip.GZIPOutputStream;
import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

/** Builds and starts the real runner from {@code runner/}, so it needs Docker. */
@Timeout(120)
class RunnerClientIT {

    private static final boolean WINDOWS = File.separatorChar == '\\';
    private static final Path RUNNER = Path.of("..", "runner").toAbsolutePath().normalize();

    @TempDir
    static Path logs;

    private static Process runner;
    private static RunnerClient client;

    @BeforeAll
    @Timeout(900)
    static void startRunner() throws Exception {
        List<String> maven = WINDOWS
                ? List.of("cmd", "/c", RUNNER.resolve("mvnw.cmd").toString()) : List.of("sh", "./mvnw");
        run(concat(maven, "-q", "-B", "-DskipTests", "package"));
        run(List.of("docker", "build", "-q", "-t", "synforge/sandbox-node:dev", "images/node"));

        int port;
        try (var socket = new ServerSocket(0)) {
            port = socket.getLocalPort();
        }
        Path log = logs.resolve("runner.log");
        runner = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "-jar",
                "target/synforge-runner-0.1.0-SNAPSHOT.jar", "--spring.profiles.active=local", "--server.port=" + port,
                "--synforge.sandbox.max-sandboxes=100")
                .directory(RUNNER.toFile()).redirectErrorStream(true).redirectOutput(log.toFile()).start();
        String url = "http://127.0.0.1:" + port;
        for (int i = 0; !healthy(url); i++) {
            assertThat(runner.isAlive() && i < 120).as(() -> read(log)).isTrue();
            Thread.sleep(500);
        }
        client = new RunnerClient(url);
    }

    @AfterAll
    static void stopRunner() throws Exception {
        if (runner != null) {
            runner.destroy();
            runner.waitFor();
        }
    }

    @Test
    void runsAProjectAndLeavesNoSandbox() throws Exception {
        UUID id;
        try (Sandbox sandbox = client.create(Stack.NODE)) {
            id = sandbox.id();
            assertThat(containers(id)).isNotEmpty();
            sandbox.upload(archive("a.txt", "a\n"));
            assertThat(sandbox.diff()).isEmpty();

            ExecResult result = sandbox.exec("cat a.txt; echo é > a.txt; exit 3", Duration.ofSeconds(30));
            assertThat(result.exitCode()).isEqualTo(3);
            assertThat(result.output()).isEqualTo("a\n");
            assertThat(new String(sandbox.diff(), StandardCharsets.UTF_8)).contains("-a\n+é\n");

            ExecResult slow = sandbox.exec("sleep 60", Duration.ofSeconds(1));
            assertThat(slow.timedOut()).isTrue();
            assertThat(slow.exitCode()).isNull();
        }
        assertThat(containers(id)).isEmpty();
    }

    @Test
    void reportsRefusals() {
        try (Sandbox sandbox = client.create(Stack.NODE)) {
            assertThat(code(sandbox::diff)).isEqualTo(Code.CONFLICT);
            assertThat(code(() -> sandbox.exec(" ", Duration.ofSeconds(1)))).isEqualTo(Code.INVALID);
            assertThat(code(() -> sandbox.upload(new ByteArrayInputStream(new byte[2_000_000]))))
                    .isEqualTo(Code.INVALID);
            // A failed upload destroys the sandbox.
            assertThat(code(() -> sandbox.exec("true", Duration.ofSeconds(1)))).isEqualTo(Code.NOT_FOUND);
        }
    }

    @Test
    void aCancelledRunLeavesNoSandbox() throws Exception {
        var id = new UUID[1];
        Thread worker = Thread.ofPlatform().start(() -> {
            try (Sandbox sandbox = client.create(Stack.NODE)) {
                id[0] = sandbox.id();
                sandbox.exec("sleep 60", Duration.ofSeconds(60));
            } catch (RunnerException e) {
                // Expected: the wait was interrupted.
            }
        });
        while (id[0] == null && worker.isAlive()) {
            Thread.sleep(50);
        }
        Thread.sleep(1500);
        worker.interrupt();

        assertThat(worker.join(Duration.ofSeconds(30))).isTrue();
        assertThat(id[0]).isNotNull();
        assertThat(containers(id[0])).isEmpty();
    }

    private static Code code(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        var failure = catchThrowableOfType(RunnerException.class, call);
        assertThat(failure).isNotNull();
        return failure.code();
    }

    private static ByteArrayInputStream archive(String name, String content) throws Exception {
        byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
        var out = new ByteArrayOutputStream();
        try (var tar = new TarArchiveOutputStream(new GZIPOutputStream(out))) {
            var entry = new TarArchiveEntry(name);
            entry.setSize(bytes.length);
            tar.putArchiveEntry(entry);
            tar.write(bytes);
            tar.closeArchiveEntry();
        }
        return new ByteArrayInputStream(out.toByteArray());
    }

    private static boolean healthy(String url) throws InterruptedException {
        try {
            return HttpClient.newHttpClient().send(
                    HttpRequest.newBuilder(URI.create(url + "/health")).build(), BodyHandlers.discarding())
                    .statusCode() == 200;
        } catch (java.io.IOException e) {
            return false;
        }
    }

    private static String containers(UUID id) throws Exception {
        return run(List.of("docker", "ps", "-aq", "--filter", "name=synforge-sandbox-" + id));
    }

    private static String run(List<String> command) throws Exception {
        Process process = new ProcessBuilder(command)
                .directory(RUNNER.toFile()).redirectErrorStream(true).start();
        String output = new String(process.getInputStream().readAllBytes());
        assertThat(process.waitFor()).as(output).isZero();
        return output.strip();
    }

    private static List<String> concat(List<String> first, String... rest) {
        var all = new java.util.ArrayList<>(first);
        all.addAll(List.of(rest));
        return all;
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (java.io.IOException e) {
            return e.toString();
        }
    }
}
