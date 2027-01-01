package ai.synforge.sandbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import ai.synforge.sandbox.RunnerClient.Sandbox;
import ai.synforge.sandbox.RunnerClient.Stack;
import ai.synforge.sandbox.RunnerException.Code;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.networknt.schema.InputFormat;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.yaml.snakeyaml.Yaml;

/** A stub plays the runner. {@link RunnerClientIT} uses the real one. */
class RunnerClientTest {

    private static final UUID ID = UUID.fromString("0190a000-0000-7000-8000-000000000001");
    private static final String RESULT = """
            {"exitCode":null,"timedOut":true,"sandboxLost":false,"output":"é","truncated":false,"totalBytes":2,
             "durationMs":5}""";
    private static final Duration SECOND = Duration.ofSeconds(1);

    private record Received(String call, String type, byte[] body) {
    }

    private final List<Received> received = new CopyOnWriteArrayList<>();
    private HttpServer server;
    private RunnerClient client;
    private volatile int status = 200;
    private volatile String answer = "";
    private volatile long delayMs;
    private volatile int failingDeletes;

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/", exchange -> {
            String method = exchange.getRequestMethod();
            received.add(new Received(method + " " + exchange.getRequestURI().getPath(),
                    exchange.getRequestHeaders().getFirst("Content-Type"), exchange.getRequestBody().readAllBytes()));
            int code = status;
            String body = answer;
            if (method.equals("DELETE")) {
                code = failingDeletes-- > 0 ? 503 : 204;
                body = "";
            } else {
                sleep(delayMs);
            }
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(code, bytes.length == 0 ? -1 : bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        client = new RunnerClient("http://localhost:" + server.getAddress().getPort() + "/",
                new RunnerClient.Timeouts(SECOND, SECOND, SECOND, SECOND, Duration.ofMillis(10)));
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void sendsWhatTheContractSays() throws Exception {
        for (Stack stack : Stack.values()) {
            Sandbox sandbox = create(stack);
            assertThat(sandbox.id()).isEqualTo(ID);
            assertValid("CreateSandboxRequest", last().body());
        }
        Sandbox sandbox = create(Stack.NODE);

        answer(204, "");
        sandbox.upload(new ByteArrayInputStream(new byte[] {1, 2, 3}));
        assertThat(last().call()).isEqualTo("PUT /sandboxes/" + ID + "/files");
        assertThat(last().type()).isEqualTo("application/gzip");
        assertThat(last().body()).containsExactly(1, 2, 3);

        answer(200, RESULT);
        assertValid("ExecResult", RESULT.getBytes(StandardCharsets.UTF_8));
        var result = sandbox.exec("npm test", Duration.ofMinutes(5));
        assertThat(result).isEqualTo(new RunnerClient.ExecResult(null, true, false, "é", false, 2, 5));
        assertThat(last().call()).isEqualTo("POST /sandboxes/" + ID + "/exec");
        assertValid("ExecRequest", last().body());
        assertThat(new String(last().body())).contains("\"timeoutSeconds\":300");

        answer(200, "patch");
        assertThat(sandbox.diff()).isEqualTo("patch".getBytes());
        assertThat(last().call()).isEqualTo("GET /sandboxes/" + ID + "/diff");
    }

    @ParameterizedTest
    @CsvSource({"400,INVALID", "404,NOT_FOUND", "409,CONFLICT", "422,NO_PATCH", "503,UNAVAILABLE", "500,UNAVAILABLE",
            "302,UNAVAILABLE"})
    void namesEveryFailureWithoutQuotingTheAnswer(int code, Code expected) {
        Sandbox sandbox = create(Stack.NODE);
        answer(code, "{\"message\":\"text from the project\"}");

        var failure = failure(sandbox::diff);

        assertThat(failure.code()).isEqualTo(expected);
        assertThat(failure.temporary()).isEqualTo(expected == Code.UNAVAILABLE);
        assertThat(failure).hasMessageNotContaining("project").hasNoCause();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "null", "{}", "[]", "no json", "{\"exitCode\":0}"})
    void refusesAnUnexpectedAnswer(String body) {
        Sandbox sandbox = create(Stack.NODE);
        answer(200, body);
        assertThat(failure(() -> sandbox.exec("true", SECOND)).code()).isEqualTo(Code.UNAVAILABLE);

        answer(201, body);
        assertThat(failure(() -> client.create(Stack.NODE)).code()).isEqualTo(Code.UNAVAILABLE);
    }

    @Test
    void reportsARunnerThatIsDown() {
        server.stop(0);
        assertThat(failure(() -> client.create(Stack.NODE)).code()).isEqualTo(Code.UNAVAILABLE);
    }

    /** Half a project must not look like a whole one. */
    @Test
    void failsIfTheArchiveCannotBeRead() {
        Sandbox sandbox = create(Stack.NODE);
        answer(204, "");
        var broken = new InputStream() {
            private int left = 100_000;

            @Override
            public int read() throws IOException {
                if (left-- > 0) {
                    return 1;
                }
                throw new IOException("connection lost");
            }
        };
        assertThat(failure(() -> sandbox.upload(broken)).code()).isEqualTo(Code.UNAVAILABLE);
    }

    // No orphan sandboxes

    @Test
    void destroysTheSandboxWhenTheWorkFails() {
        var failure = failure(() -> {
            try (Sandbox sandbox = create(Stack.NODE)) {
                answer(503, "");
                sandbox.exec("npm test", SECOND);
            }
        });
        assertThat(failure.code()).isEqualTo(Code.UNAVAILABLE);
        assertThat(deletes()).isEqualTo(1);
    }

    @Test
    void retriesToDestroyAndNeverThrows() {
        Sandbox sandbox = create(Stack.NODE);
        failingDeletes = 2;
        sandbox.close();
        assertThat(deletes()).isEqualTo(3);

        failingDeletes = 100;
        sandbox.close();
        assertThat(deletes()).isEqualTo(6);
        server.stop(0);
        sandbox.close();
    }

    /** A cancelled run interrupts the thread, also while a command runs. */
    @Test
    void destroysTheSandboxOnAnInterruptedThread() throws Exception {
        Sandbox sandbox = create(Stack.NODE);
        answer(200, RESULT);
        delayMs = 3000;
        var stillInterrupted = new boolean[1];
        Thread worker = Thread.ofPlatform().start(() -> {
            try (sandbox) {
                sandbox.exec("sleep 100", Duration.ofSeconds(100));
            } catch (RunnerException e) {
                stillInterrupted[0] = Thread.currentThread().isInterrupted();
            }
        });
        waitFor(() -> last().call().endsWith("/exec"));
        worker.interrupt();

        assertThat(worker.join(Duration.ofSeconds(2))).isTrue();
        assertThat(stillInterrupted[0]).isTrue();
        assertThat(deletes()).isEqualTo(1);
    }

    /** The caller never learns the ID, so the client has to clean up by itself. */
    @Test
    void destroysASandboxThatWasCreatedTooLate() throws Exception {
        answer(201, "{\"id\":\"" + ID + "\"}");
        delayMs = 1500;
        assertThat(failure(() -> client.create(Stack.NODE))).hasMessageContaining("in time");
        waitFor(() -> deletes() == 1);

        Thread worker = Thread.ofPlatform().start(() -> failure(() -> client.create(Stack.NODE)));
        waitFor(() -> last().call().equals("POST /sandboxes"));
        worker.interrupt();
        waitFor(() -> deletes() == 2);
        assertThat(last().call()).isEqualTo("DELETE /sandboxes/" + ID);
    }

    private Sandbox create(Stack stack) {
        answer(201, "{\"id\":\"" + ID + "\"}");
        return client.create(stack);
    }

    private void answer(int status, String body) {
        this.status = status;
        this.answer = body;
    }

    private Received last() {
        return received.getLast();
    }

    private long deletes() {
        return received.stream().filter(r -> r.call().startsWith("DELETE")).count();
    }

    private static RunnerException failure(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        var failure = catchThrowableOfType(RunnerException.class, call);
        assertThat(failure).isNotNull();
        return failure;
    }

    private static void waitFor(java.util.function.BooleanSupplier condition) throws InterruptedException {
        for (int i = 0; i < 100 && !condition.getAsBoolean(); i++) {
            Thread.sleep(50);
        }
        assertThat(condition.getAsBoolean()).isTrue();
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void assertValid(String schema, byte[] json) throws IOException {
        String url = "https://contracts.test/runner.yaml";
        Object spec = new Yaml().load(Files.readString(Path.of("..", "contracts", "runner.yaml")));
        var registry = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12,
                builder -> builder.schemas(Map.of(url, write(spec))));
        String text = new String(json, StandardCharsets.UTF_8);
        assertThat(registry.getSchema(SchemaLocation.of(url + "#/components/schemas/" + schema))
                .validate(text, InputFormat.JSON)).as(text).isEmpty();
    }

    private static String write(Object value) {
        try {
            return new ObjectMapper().writeValueAsString(value);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
