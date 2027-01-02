package ai.synforge.agentclient;

import ai.synforge.common.port.Stage;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.UUID;

/** Messages of the {@code /internal/*} routes in {@code contracts/internal.yaml}. */
final class InternalApi {

    private InternalApi() {
    }

    enum Purpose {
        @JsonProperty("planner") PLANNER,
        @JsonProperty("coder") CODER,
        @JsonProperty("reviewer") REVIEWER,
        @JsonProperty("summariser") SUMMARISER
    }

    /** @param employeeId null for drafts and briefings */
    record ReserveRequest(
            UUID employeeId, Purpose purpose, String model, long estimatedInputTokens, long maxOutputTokens,
            List<UUID> appliedGuidanceIds) {
        ReserveRequest {
            require(purpose != null, "purpose", "is required");
            requireText(model, "model");
            require(estimatedInputTokens >= 0, "estimatedInputTokens", "must not be negative");
            require(maxOutputTokens >= 1, "maxOutputTokens", "must be at least 1");
            appliedGuidanceIds = requireList(appliedGuidanceIds, "appliedGuidanceIds");
        }
    }

    record Guidance(UUID messageId, String body) {
    }

    record Reserved(String result, UUID reservationId, long reservedMicroUsd, List<Guidance> guidance) {
        Reserved(UUID reservationId, long reservedMicroUsd, List<Guidance> guidance) {
            this("reserved", reservationId, reservedMicroUsd, guidance);
        }
    }

    record ApprovalRequired(String result, UUID approvalId) {
        ApprovalRequired(UUID approvalId) {
            this("approval_required", approvalId);
        }
    }

    record Halted(String result, String action) {
        static final Halted PAUSE = new Halted("halted", "pause");
        static final Halted CANCEL = new Halted("halted", "cancel");
    }

    /** @param providerRequestId null if the provider gave none */
    record SettleRequest(
            UUID reservationId, String model, long inputTokens, long outputTokens, String providerRequestId,
            String promptVersion) {
        SettleRequest {
            require(reservationId != null, "reservationId", "is required");
            requireText(model, "model");
            require(inputTokens >= 0, "inputTokens", "must not be negative");
            require(outputTokens >= 0, "outputTokens", "must not be negative");
            requireText(promptVersion, "promptVersion");
        }
    }

    record SettleResponse(long costMicroUsd) {
    }

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
    @JsonSubTypes({
        @JsonSubTypes.Type(value = StageChanged.class, name = "stage.changed"),
        @JsonSubTypes.Type(value = StepSummary.class, name = "step.summary"),
        @JsonSubTypes.Type(value = HandoffCreated.class, name = "handoff.created"),
        @JsonSubTypes.Type(value = FindingRaised.class, name = "finding.raised"),
        @JsonSubTypes.Type(value = GraphStopped.class, name = "graph.stopped")
    })
    sealed interface AgentEvent {
    }

    record StageChanged(UUID employeeId, Stage stage) implements AgentEvent {
        StageChanged {
            requireSource(employeeId, stage);
        }
    }

    record StepSummary(UUID employeeId, Stage stage, Payload payload) implements AgentEvent {
        StepSummary {
            requireSource(employeeId, stage);
            require(payload != null, "payload", "is required");
        }

        enum Status {
            @JsonProperty("completed") COMPLETED,
            @JsonProperty("failed") FAILED
        }

        record Payload(int stepSeq, String summary, Status status) {
            Payload {
                require(stepSeq >= 1, "payload.stepSeq", "must be at least 1");
                requireText(summary, "payload.summary");
                require(status != null, "payload.status", "is required");
            }
        }
    }

    // Recognised but not supported yet, so their payloads are not read.

    record HandoffCreated(UUID employeeId, Stage stage, JsonNode payload) implements AgentEvent {
    }

    record FindingRaised(UUID employeeId, Stage stage, JsonNode payload) implements AgentEvent {
    }

    record GraphStopped(JsonNode payload) implements AgentEvent {
    }

    private static void requireSource(UUID employeeId, Stage stage) {
        require(employeeId != null, "employeeId", "is required");
        require(stage != null, "stage", "is required");
    }

    private static void requireText(String value, String field) {
        require(value != null && !value.isEmpty(), field, "must not be empty");
    }

    private static List<UUID> requireList(List<UUID> values, String field) {
        require(values != null && values.stream().noneMatch(java.util.Objects::isNull), field, "must be a list of IDs");
        return List.copyOf(values);
    }

    private static void require(boolean valid, String field, String issue) {
        if (!valid) {
            throw InternalApiException.invalid(field, issue);
        }
    }
}
