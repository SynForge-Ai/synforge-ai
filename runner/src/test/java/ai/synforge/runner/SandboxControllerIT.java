package ai.synforge.runner;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublisher;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

/** The runner API over real HTTP with real containers, so it needs Docker. */
@Timeout(120)
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = {
        "synforge.sandbox.memory=512MB", "synforge.sandbox.workspace=32MB", "synforge.sandbox.max-upload=5MB",
        // Counts every sandbox on this machine, so other tests need room too.
        "synforge.sandbox.max-sandboxes=100"})
@ActiveProfiles("local")
class SandboxControllerIT {

    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();

    @LocalServerPort int port;

    @BeforeAll
    @Timeout(600)
    static void buildImage() throws Exception {
        SandboxFilesIT.buildImage();
    }

    @Test
    void runsAProjectFromUploadToDestroy() throws Exception {
        String id = create();
        assertThat(upload(id, SandboxFilesIT.archive(Map.of("a.txt", "a\n"))).statusCode()).isEqualTo(204);

        var result = exec(id, "cat a.txt; echo b > a.txt; exit 3");
        assertThat(result.statusCode()).isEqualTo(200);
        RunnerContract.assertValid("ExecResult", result.body());
        assertThat(result.body()).contains("\"exitCode\":3", "\"output\":\"a\\n\"");

        var diff = send("GET", "/" + id + "/diff", null, BodyPublishers.noBody());
        assertThat(diff.statusCode()).isEqualTo(200);
        assertThat(diff.headers().firstValue("Content-Type")).contains("application/octet-stream");
        assertThat(diff.body()).contains("-a\n+b\n");

        assertError(upload(id, SandboxFilesIT.archive(Map.of())), 409);
        assertThat(destroy(id).statusCode()).isEqualTo(204);
        assertThat(destroy(id).statusCode()).isEqualTo(204);
        assertError(exec(id, "true"), 404);
    }

    /** The same connection is used again afterwards, so nothing of the refused archive may be left on it. */
    @Test
    void refusesBadArchivesAndStaysUsable() throws Exception {
        byte[] noise = new byte[4_000_000];
        new Random(1).nextBytes(noise);
        byte[] tooLarge = new byte[6_000_000];
        for (byte[] bad : new byte[][] {"no archive".getBytes(StandardCharsets.UTF_8), noise, tooLarge}) {
            String id = create();
            assertError(upload(id, bad), 400);
            assertError(exec(id, "true"), 404);
        }
        // Without a length in the header.
        String id = create();
        var chunked = BodyPublishers.ofInputStream(() -> new java.io.ByteArrayInputStream(tooLarge));
        var refused = send("PUT", "/" + id + "/files", "application/gzip", chunked);
        assertError(refused, 400);
    }

    @Test
    void refusesUnknownSandboxesAndInvalidCommands() throws Exception {
        String unknown = UUID.randomUUID().toString();
        assertError(exec(unknown, "true"), 404);
        assertError(upload(unknown, new byte[100]), 404);

        String id = create();
        assertError(exec(id, " "), 400);
        assertError(send("POST", "/" + id + "/exec", "application/json", BodyPublishers.ofString(
                "{\"command\":\"true\",\"timeoutSeconds\":601}")), 400);
        assertError(send("GET", "/" + id + "/diff", null, BodyPublishers.noBody()), 409);
        destroy(id);
    }

    private String create() throws Exception {
        var response = send("POST", "", "application/json", BodyPublishers.ofString("{\"stack\":\"node\"}"));
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return new ObjectMapper().readTree(response.body()).get("id").asText();
    }

    private HttpResponse<String> upload(String id, byte[] archive) throws Exception {
        return send("PUT", "/" + id + "/files", "application/gzip", BodyPublishers.ofByteArray(archive));
    }

    private HttpResponse<String> exec(String id, String command) throws Exception {
        String body = new ObjectMapper().writeValueAsString(Map.of("command", command, "timeoutSeconds", 30));
        return send("POST", "/" + id + "/exec", "application/json", BodyPublishers.ofString(body));
    }

    private HttpResponse<String> destroy(String id) throws Exception {
        return send("DELETE", "/" + id, null, BodyPublishers.noBody());
    }

    private HttpResponse<String> send(String method, String path, String type, BodyPublisher body) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/sandboxes" + path))
                .method(method, body);
        if (type != null) {
            request.header("Content-Type", type);
        }
        return http.send(request.build(), BodyHandlers.ofString());
    }

    private static void assertError(HttpResponse<String> response, int status) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        RunnerContract.assertValid("Error", response.body());
    }
}
