package ai.synforge.agentclient;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.UUID;

/** Messages of the routes that Python serves in {@code contracts/internal.yaml}. */
public final class AgentServiceApi {

    private AgentServiceApi() {
    }

    public enum Provider {
        @JsonProperty("fake") FAKE,
        @JsonProperty("anthropic") ANTHROPIC,
        @JsonProperty("openai") OPENAI,
        @JsonProperty("gemini") GEMINI
    }

    /** @param apiKey null only for the fake provider. Never log or store it. */
    public record LlmConfig(
            Provider provider, String model, @JsonInclude(JsonInclude.Include.NON_NULL) String apiKey) {
        public LlmConfig {
            if ((provider == Provider.FAKE) != (apiKey == null)) {
                throw new IllegalArgumentException("Every provider except fake needs an API key");
            }
        }

        @Override
        public String toString() {
            return "LlmConfig[provider=" + provider + ", model=" + model + "]";
        }
    }

    /** Null means use {@code defaultModel}. */
    public record LlmSettings(
            @JsonProperty("default") LlmConfig defaultModel, LlmConfig planner, LlmConfig coder, LlmConfig reviewer) {
    }

    /** @param build null if unknown @param test null if unknown */
    public record Commands(String build, String test) {
    }

    public record Rule(String title, String body) {
    }

    /** @param briefing null if the project has none */
    public record Project(
            String baseCommitSha, String briefing, Commands commands, List<Rule> rules, List<String> limitations,
            List<String> files) {
    }

    /** @param kind question, answer or guidance */
    public record Message(String kind, String body) {
    }

    public record Candidate(UUID employeeId, String role) {
    }

    /** @param feedback null for a first draft */
    public record DraftRequest(
            UUID taskId, String request, List<Message> messages, String feedback, Project project,
            List<Candidate> employees, LlmSettings llm) {
    }

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "result")
    @JsonSubTypes({
        @JsonSubTypes.Type(value = Drafted.class, name = "drafted"),
        @JsonSubTypes.Type(value = NeedsClarification.class, name = "needs_clarification")
    })
    public sealed interface DraftResponse {
    }

    public record Drafted(Contract contract, List<Participant> participants) implements DraftResponse {
        public Drafted {
            if (contract == null) {
                throw new IllegalArgumentException("contract is required");
            }
            requireFilled(participants);
        }
    }

    public record NeedsClarification(List<String> questions) implements DraftResponse {
        public NeedsClarification {
            requireFilled(questions);
        }
    }

    /** The Work Contract content of {@code contracts/llm/contract-draft.schema.json}. */
    public record Contract(
            String summary, List<String> steps, List<String> exclusions, List<String> excludedPaths,
            List<Criterion> criteria, List<String> assumptions, List<String> risks, int estimatedSteps) {
    }

    /** @param method test, build, scan, review or manual */
    public record Criterion(String statement, String method) {
    }

    public record Participant(UUID employeeId, String duty) {
    }

    /** @param buildResult and testResult: passed, failed or not_run */
    public record BriefingRequest(
            UUID projectId, String commitSha, Commands commands, String buildResult, String testResult,
            List<String> limitations, List<String> files, List<Excerpt> excerpts, LlmSettings llm) {
    }

    public record Excerpt(String path, String content, boolean truncated) {
    }

    public record BriefingResponse(String summary, List<KeyArea> keyAreas) {
    }

    public record KeyArea(String path, String purpose) {
    }

    public record StartRequest(
            UUID taskId, ApprovedContract contract, List<RunParticipant> participants, Project project,
            LlmSettings llm) {
    }

    public record ApprovedContract(int version, Contract content) {
    }

    /** @param role the role definition of {@code contracts/llm/role-definition.schema.json} */
    public record RunParticipant(UUID employeeId, String duty, JsonNode role) {
    }

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "reason")
    @JsonSubTypes({
        @JsonSubTypes.Type(value = Answered.class, name = "answer"),
        @JsonSubTypes.Type(value = Decided.class, name = "approval"),
        @JsonSubTypes.Type(value = Unpaused.class, name = "unpaused"),
        @JsonSubTypes.Type(value = Recovered.class, name = "recovery")
    })
    public sealed interface ResumeRequest {
    }

    public record Answered(UUID questionId, String answer, LlmSettings llm) implements ResumeRequest {
    }

    /** @param decision approved or rejected */
    public record Decided(UUID approvalId, String decision, LlmSettings llm) implements ResumeRequest {
    }

    public record Unpaused(LlmSettings llm) implements ResumeRequest {
    }

    public record Recovered(LlmSettings llm) implements ResumeRequest {
    }

    record RunAccepted(UUID runId) {
    }

    private static void requireFilled(List<?> values) {
        if (values == null || values.isEmpty()) {
            throw new IllegalArgumentException("must not be empty");
        }
    }
}
