package ai.synforge.agentclient;

import static ai.synforge.agentclient.ContractSchemas.assertValid;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import ai.synforge.agentclient.AgentServiceApi.*;
import ai.synforge.agentclient.AgentServiceException.Code;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** A stub plays the Python service. */
class AgentServiceClientTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final UUID ID = UUID.fromString("0190a000-0000-7000-8000-000000000001");
    private static final String KEY = "sk-very-secret-key";
    private static final LlmSettings LLM = new LlmSettings(
            new LlmConfig(Provider.FAKE, "fake", null), null, new LlmConfig(Provider.OPENAI, "m", KEY), null);
    private static final Project PROJECT = new Project(
            "a1b2c3d4", null, new Commands("mvn package", null), List.of(new Rule("Style", "Keep it small")),
            List.of(), List.of("pom.xml"));

    private record Received(String method, String path, String authorization, String key, String body) {
    }

    private HttpServer server;
    private AgentServiceClient client;
    private volatile Received received;
    private volatile int status = 200;
    private volatile String answer = "";
    private volatile long delayMs;

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/", exchange -> {
            var headers = exchange.getRequestHeaders();
            received = new Received(
                    exchange.getRequestMethod(), exchange.getRequestURI().getPath(),
                    headers.getFirst("Authorization"), headers.getFirst("Idempotency-Key"),
                    new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            try {
                Thread.sleep(delayMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            byte[] bytes = answer.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        client = new AgentServiceClient(
                "http://localhost:" + server.getAddress().getPort() + "/", Duration.ofSeconds(1));
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void draftsAContract() throws Exception {
        String contract = JSON.readTree(ContractSchemas.fixture("contract-draft")).path("contract").toString();
        answer = """
                {"result":"drafted","contract":%s,"participants":[{"employeeId":"%s","duty":"lead"}]}"""
                .formatted(contract, ID);
        assertValid("DraftContractResponse", answer);

        var response = client.draftContract("token", draft());

        assertThat(received.method() + " " + received.path()).isEqualTo("POST /draft-contract");
        assertThat(received.authorization()).isEqualTo("Bearer token");
        assertValid("DraftContractRequest", received.body());
        assertThat(response).isInstanceOfSatisfying(Drafted.class, drafted -> {
            assertThat(JSON.<com.fasterxml.jackson.databind.JsonNode>valueToTree(drafted.contract()))
                    .hasToString(contract);
            assertThat(drafted.participants()).containsExactly(new Participant(ID, "lead"));
        });
    }

    @Test
    void returnsClarifyingQuestions() {
        answer = """
                {"result":"needs_clarification","questions":["Which one?"]}""";
        assertThat(client.draftContract("token", draft())).isEqualTo(new NeedsClarification(List.of("Which one?")));
    }

    @Test
    void createsABriefing() {
        answer = """
                {"summary":"A service.","keyAreas":[{"path":"pom.xml","purpose":"Build"}]}""";
        var response = client.createBriefing("token", new BriefingRequest(
                ID, "a1b2c3d4", new Commands(null, null), "passed", "not_run", List.of("No tests found"),
                List.of("pom.xml"), List.of(new Excerpt("pom.xml", "<project/>", false)), LLM));

        assertThat(received.path()).isEqualTo("/briefing");
        assertValid("BriefingRequest", received.body());
        assertThat(response.keyAreas()).containsExactly(new KeyArea("pom.xml", "Build"));
    }

    @Test
    void startsAndResumesRuns() throws Exception {
        accepted();
        var contract = InternalJson.MAPPER.treeToValue(
                JSON.readTree(ContractSchemas.fixture("contract-draft")).path("contract"), Contract.class);
        client.startRun(ID, "token", new StartRequest(
                ID, new ApprovedContract(1, contract),
                List.of(new RunParticipant(ID, "lead", JSON.readTree(ContractSchemas.fixture("role-definition")))),
                PROJECT, LLM));
        assertThat(received.path()).isEqualTo("/runs/" + ID + "/start");
        assertValid("StartRunRequest", received.body());

        for (ResumeRequest request : List.of(
                new Answered(ID, "Yes", LLM), new Decided(ID, "approved", LLM), new Unpaused(LLM),
                new Recovered(LLM))) {
            client.resumeRun(ID, "token", ID + ":resume:1", request);
            assertThat(received.path()).isEqualTo("/runs/" + ID + "/resume");
            assertThat(received.key()).isEqualTo(ID + ":resume:1");
            assertValid("ResumeRunRequest", received.body());
        }
        assertThatIllegalArgumentException()
                .isThrownBy(() -> client.resumeRun(ID, "token", "other", new Unpaused(LLM)));
    }

    @ParameterizedTest
    @CsvSource({
        "400, VALIDATION_FAILED, false", "401, UNAUTHENTICATED, false", "409, INVALID_STATE, false",
        "422, BUDGET_EXCEEDED, false", "503, LLM_UNAVAILABLE, true", "503, RUNNER_UNAVAILABLE, true"})
    void reportsRefusals(int httpStatus, Code code, boolean temporary) {
        status = httpStatus;
        answer = """
                {"error":{"code":"%s","message":"%s","details":[],"requestId":"1"}}""".formatted(code, KEY);
        var error = failure();
        assertThat(error.code()).isEqualTo(code);
        assertThat(error.temporary()).isEqualTo(temporary);
        assertThat(error).hasMessageNotContaining(KEY).hasNoCause();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", "null", "oops", "{}", "{\"result\":\"other\"}", "{\"result\":\"needs_clarification\",\"questions\":[]}",
        "{\"result\":\"needs_clarification\",\"questions\":[\"a\"],\"extra\":1}",
        "{\"result\":\"drafted\",\"contract\":null,\"participants\":[]}"})
    void refusesUnexpectedAnswers(String body) {
        answer = body;
        assertThat(failure().code()).isEqualTo(Code.LLM_UNAVAILABLE);
    }

    @Test
    void refusesTheAnswerOfAnotherRun() {
        status = 202;
        answer = "{\"runId\":\"" + UUID.randomUUID() + "\"}";
        assertThat(catchThrowableOfType(AgentServiceException.class,
                () -> client.resumeRun(ID, "token", ID + ":1", new Unpaused(LLM)))).isNotNull();
    }

    @Test
    void givesUpOnASlowOrMissingService() {
        delayMs = 3000;
        assertThat(failure().temporary()).isTrue();
        server.stop(0);
        assertThat(failure().temporary()).isTrue();
    }

    @Test
    void keepsTheApiKeyOutOfText() {
        assertThat(draft().toString()).contains("OPENAI").doesNotContain(KEY);
        assertThatIllegalArgumentException().isThrownBy(() -> new LlmConfig(Provider.OPENAI, "m", null));
        assertThatIllegalArgumentException().isThrownBy(() -> new LlmConfig(Provider.FAKE, "m", KEY));
    }

    private void accepted() {
        status = 202;
        answer = "{\"runId\":\"" + ID + "\"}";
    }

    private AgentServiceException failure() {
        return catchThrowableOfType(AgentServiceException.class, () -> client.draftContract("token", draft()));
    }

    private static DraftRequest draft() {
        return new DraftRequest(
                ID, "Reject invalid emails", List.of(new Message("question", "Which?")), null, PROJECT,
                List.of(new Candidate(ID, "software_engineer")), LLM);
    }
}
