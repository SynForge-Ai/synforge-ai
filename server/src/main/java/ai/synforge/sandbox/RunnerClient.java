package ai.synforge.sandbox;

import ai.synforge.sandbox.RunnerException.Code;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublisher;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Calls the runner ({@code contracts/runner.yaml}). Use a sandbox in a {@code try} block, so that it is always
 * destroyed:
 *
 * <pre>{@code
 * try (RunnerClient.Sandbox sandbox = runner.create(Stack.NODE)) {
 *     sandbox.upload(archive);
 *     sandbox.exec("npm test", Duration.ofMinutes(5));
 * }
 * }</pre>
 *
 * Nothing but destroying is retried, because a command may already have run. Never send credentials: everything in
 * a sandbox can be read by the project's code.
 */
@Component
public class RunnerClient {

    /** The base images of D-05. */
    public enum Stack {
        @JsonProperty("node") NODE,
        @JsonProperty("java") JAVA,
        @JsonProperty("python") PYTHON
    }

    /**
     * @param exitCode null if the command did not finish by itself
     * @param sandboxLost the sandbox had to be destroyed, so its files are gone
     * @param output untrusted and not redacted; redact it before storing or showing it
     * @param truncated only the start and the end of the output are there
     */
    public record ExecResult(
            Integer exitCode, boolean timedOut, boolean sandboxLost, String output, boolean truncated,
            long totalBytes, long durationMs) {
    }

    private record CreateRequest(Stack stack) {
    }

    private record Created(UUID id) {
    }

    private record ExecRequest(String command, long timeoutSeconds) {
    }

    /**
     * How long to wait for the runner. All are above its own limits, so that it normally answers first.
     *
     * @param exec on top of the time limit of the command
     */
    record Timeouts(Duration create, Duration transfer, Duration exec, Duration destroy, Duration destroyRetry) {
    }

    private static final Logger log = LoggerFactory.getLogger(RunnerClient.class);
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final int DESTROY_ATTEMPTS = 3;
    private static final Timeouts TIMEOUTS = new Timeouts(
            Duration.ofSeconds(150), Duration.ofMinutes(5), Duration.ofMinutes(2), Duration.ofSeconds(90),
            Duration.ofSeconds(1));

    /** As strict as the contract: every field must be present, and nothing unknown is accepted. */
    private static final ObjectMapper JSON = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
            .build();

    private final String baseUrl;
    private final Timeouts timeouts;
    private final HttpClient http = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(CONNECT_TIMEOUT)
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    @Autowired
    RunnerClient(@Value("${synforge.runner-url:}") String baseUrl) {
        this(baseUrl, TIMEOUTS);
    }

    RunnerClient(String baseUrl, Timeouts timeouts) {
        this.baseUrl = baseUrl.replaceAll("/+$", "");
        this.timeouts = timeouts;
    }

    /** Creates an empty sandbox. The caller must close it. */
    public Sandbox create(Stack stack) {
        var answer = send("POST", "", "application/json", json(new CreateRequest(stack)));
        try {
            return new Sandbox(created(await(answer, timeouts.create())));
        } catch (RunnerException e) {
            // The runner may still be creating it. Nobody else will ever know its ID.
            answer.thenAcceptAsync(this::destroyLate, Thread::startVirtualThread);
            throw e;
        }
    }

    /** One sandbox. It runs one command at a time; closing it also stops a running command. */
    public final class Sandbox implements AutoCloseable {

        private final UUID id;

        private Sandbox(UUID id) {
            this.id = id;
        }

        public UUID id() {
            return id;
        }

        /**
         * Unpacks the project. Works once. If it fails, the sandbox is gone.
         *
         * @param archive gzipped tar with paths relative to the repository root; the caller closes it
         */
        public void upload(InputStream archive) {
            call("PUT", "/files", "application/gzip", BodyPublishers.ofInputStream(() -> archive), 204,
                    timeouts.transfer());
        }

        /**
         * Runs one shell command in the project folder. A command that fails or times out is a normal result.
         *
         * @param timeout whole seconds, from 1 second to 10 minutes
         */
        public ExecResult exec(String command, Duration timeout) {
            byte[] body = call("POST", "/exec", "application/json",
                    json(new ExecRequest(command, timeout.toSeconds())), 200, timeout.plus(timeouts.exec()));
            ExecResult result = read(body, ExecResult.class);
            if (result.output() == null) {
                throw unexpected();
            }
            return result;
        }

        /**
         * All changes since the upload as a git patch, empty if there are none. As bytes, because files can have
         * any encoding. Untrusted.
         */
        public byte[] diff() {
            return call("GET", "/diff", null, BodyPublishers.noBody(), 200, timeouts.transfer());
        }

        /** Destroys the sandbox. Never throws, and may be called more than once. */
        @Override
        public void close() {
            destroy(id);
        }

        private byte[] call(
                String method, String action, String type, BodyPublisher body, int expected, Duration timeout) {
            var answer = send(method, "/" + id + action, type, body);
            try {
                return expect(await(answer, timeout), expected);
            } finally {
                // Does nothing if the answer is there. Otherwise it ends the connection.
                answer.cancel(true);
            }
        }
    }

    private void destroyLate(HttpResponse<byte[]> answer) {
        UUID id;
        try {
            id = created(answer);
        } catch (RunnerException e) {
            return;
        }
        log.warn("Sandbox {} was created too late and is destroyed", id);
        destroy(id);
    }

    private void destroy(UUID id) {
        // Must also work on an interrupted thread: a cancelled run is the most common reason to get here.
        boolean interrupted = false;
        try {
            for (int attempt = 1; attempt <= DESTROY_ATTEMPTS; attempt++) {
                interrupted |= Thread.interrupted();
                var answer = send("DELETE", "/" + id, null, BodyPublishers.noBody());
                try {
                    expect(await(answer, timeouts.destroy()), 204);
                    return;
                } catch (RunnerException e) {
                    answer.cancel(true);
                    log.warn("Could not destroy sandbox {} (attempt {}): {}", id, attempt, e.getMessage());
                }
                if (attempt < DESTROY_ATTEMPTS) {
                    try {
                        Thread.sleep(timeouts.destroyRetry());
                    } catch (InterruptedException e) {
                        interrupted = true;
                    }
                }
            }
            log.error("Sandbox {} was not destroyed; it ends after its maximum lifetime", id);
        } finally {
            if (interrupted) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private CompletableFuture<HttpResponse<byte[]>> send(
            String method, String path, String type, BodyPublisher body) {
        var request = HttpRequest.newBuilder(URI.create(baseUrl + "/sandboxes" + path)).method(method, body);
        if (type != null) {
            request.header("Content-Type", type);
        }
        return http.sendAsync(request.build(), BodyHandlers.ofByteArray());
    }

    /** Waits for the whole answer. The request goes on if this fails. */
    private static HttpResponse<byte[]> await(CompletableFuture<HttpResponse<byte[]>> answer, Duration timeout) {
        try {
            return answer.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RunnerException(Code.UNAVAILABLE, "Interrupted while calling the runner");
        } catch (TimeoutException e) {
            throw new RunnerException(Code.UNAVAILABLE, "The runner did not answer in time");
        } catch (ExecutionException e) {
            throw new RunnerException(
                    Code.UNAVAILABLE, "The call to the runner failed: " + e.getCause().getClass().getSimpleName());
        }
    }

    private static byte[] expect(HttpResponse<byte[]> response, int expected) {
        if (response.statusCode() == expected) {
            return response.body();
        }
        Code code = switch (response.statusCode()) {
            case 400 -> Code.INVALID;
            case 404 -> Code.NOT_FOUND;
            case 409 -> Code.CONFLICT;
            case 422 -> Code.NO_PATCH;
            default -> Code.UNAVAILABLE;
        };
        throw new RunnerException(code, "The runner answered HTTP " + response.statusCode());
    }

    private static UUID created(HttpResponse<byte[]> response) {
        UUID id = read(expect(response, 201), Created.class).id();
        if (id == null) {
            throw unexpected();
        }
        return id;
    }

    private static BodyPublisher json(Object value) {
        try {
            return BodyPublishers.ofByteArray(JSON.writeValueAsBytes(value));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static <T> T read(byte[] body, Class<T> type) {
        try {
            T value = JSON.readValue(body, type);
            if (value == null) {
                throw unexpected();
            }
            return value;
        } catch (IOException e) {
            throw unexpected();
        }
    }

    private static RunnerException unexpected() {
        return new RunnerException(Code.UNAVAILABLE, "The runner gave an unexpected answer");
    }
}
