package ai.synforge.agentclient;

import ai.synforge.agentclient.AgentServiceApi.BriefingRequest;
import ai.synforge.agentclient.AgentServiceApi.BriefingResponse;
import ai.synforge.agentclient.AgentServiceApi.DraftRequest;
import ai.synforge.agentclient.AgentServiceApi.DraftResponse;
import ai.synforge.agentclient.AgentServiceApi.ResumeRequest;
import ai.synforge.agentclient.AgentServiceApi.RunAccepted;
import ai.synforge.agentclient.AgentServiceApi.StartRequest;
import ai.synforge.agentclient.AgentServiceException.Code;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Calls the Python agent service ({@code contracts/internal.yaml}). It does not retry: the job that makes the call
 * does. Tokens come from {@link AgentTokens}.
 */
@Component
public class AgentServiceClient {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    /** Within the 3 minutes of a {@code contract_generate} job. */
    private static final Duration MODEL_TIMEOUT = Duration.ofSeconds(170);
    /** Starting and resuming only accept the run, so they are quick. */
    private static final Duration ACCEPT_TIMEOUT = Duration.ofSeconds(30);

    private final String baseUrl;
    private final Duration modelTimeout;
    private final HttpClient http = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(CONNECT_TIMEOUT)
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    @Autowired
    AgentServiceClient(@Value("${synforge.agents-url:}") String baseUrl) {
        this(baseUrl, MODEL_TIMEOUT);
    }

    AgentServiceClient(String baseUrl, Duration modelTimeout) {
        this.baseUrl = baseUrl.replaceAll("/+$", "");
        this.modelTimeout = modelTimeout;
    }

    /** @param token a service token for {@link AgentToken.Purpose#DRAFT} */
    public DraftResponse draftContract(String token, DraftRequest request) {
        return post("/draft-contract", token, null, request, DraftResponse.class, 200, modelTimeout);
    }

    /** @param token a service token for {@link AgentToken.Purpose#BRIEFING} */
    public BriefingResponse createBriefing(String token, BriefingRequest request) {
        return post("/briefing", token, null, request, BriefingResponse.class, 200, modelTimeout);
    }

    /** Returns once the run is accepted. Starting it again does nothing. */
    public void startRun(UUID runId, String token, StartRequest request) {
        accept(runId, "start", token, null, request);
    }

    /** @param idempotencyKey must start with the run ID */
    public void resumeRun(UUID runId, String token, String idempotencyKey, ResumeRequest request) {
        if (!idempotencyKey.startsWith(runId.toString())) {
            throw new IllegalArgumentException("The idempotency key must start with the run ID");
        }
        accept(runId, "resume", token, idempotencyKey, request);
    }

    private void accept(UUID runId, String action, String token, String key, Object request) {
        RunAccepted accepted =
                post("/runs/" + runId + "/" + action, token, key, request, RunAccepted.class, 202, ACCEPT_TIMEOUT);
        if (!runId.equals(accepted.runId())) {
            throw unexpected();
        }
    }

    private <T> T post(
            String path, String token, String key, Object body, Class<T> type, int expected, Duration timeout) {
        HttpResponse<byte[]> response;
        try {
            var request = HttpRequest.newBuilder(URI.create(baseUrl + path))
                    .timeout(timeout)
                    .header("Authorization", "Bearer " + token)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(InternalJson.MAPPER.writeValueAsBytes(body)));
            if (key != null) {
                request.header("Idempotency-Key", key);
            }
            response = http.send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
        } catch (IOException e) {
            throw new AgentServiceException(
                    Code.LLM_UNAVAILABLE, "The agent service did not answer: " + e.getClass().getSimpleName());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AgentServiceException(Code.LLM_UNAVAILABLE, "Interrupted while calling the agent service");
        }
        if (response.statusCode() != expected) {
            throw new AgentServiceException(
                    code(response), "The agent service answered HTTP " + response.statusCode() + " to " + path);
        }
        try {
            T value = InternalJson.MAPPER.readValue(response.body(), type);
            if (value == null) {
                throw unexpected();
            }
            return value;
        } catch (IOException e) {
            throw unexpected();
        }
    }

    private static Code code(HttpResponse<byte[]> response) {
        try {
            JsonNode code = InternalJson.MAPPER.readTree(response.body()).path("error").path("code");
            return Code.valueOf(code.asText());
        } catch (IOException | IllegalArgumentException e) {
            return Code.LLM_UNAVAILABLE;
        }
    }

    private static AgentServiceException unexpected() {
        return new AgentServiceException(Code.LLM_UNAVAILABLE, "The agent service gave an unexpected answer");
    }
}
