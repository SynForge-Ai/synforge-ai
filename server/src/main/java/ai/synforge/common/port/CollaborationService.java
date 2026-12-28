package ai.synforge.common.port;

import com.fasterxml.jackson.annotation.JsonValue;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/**
 * Reads hand-offs, findings, and active steps, and resolves findings on behalf of a human reviewer.
 * Implemented by execution ({@code orchestration/}); consumed by platform API and Control Room.
 */
public interface CollaborationService {

    Collaboration read(UUID taskId);

    List<Finding> findings(UUID taskId);

    List<ActiveStep> activeSteps(UUID workspaceId);

    /**
     * Resolves an open or escalated finding.
     *
     * @throws PortException NOT_FOUND if missing; FORBIDDEN for non-user actors; INVALID_STATE if already closed
     */
    Finding resolveFinding(UUID findingId, Resolution resolution, Actor actor, String comment);

    enum Resolution {
        ACCEPTED_RISK, RETRY;

        @JsonValue
        public String value() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    enum FindingStatus {
        OPEN, FIXED, ACCEPTED_RISK, ESCALATED;

        @JsonValue
        public String value() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    record Collaboration(List<ParticipantSummary> participants, List<HandoffSummary> handoffs) {
        public Collaboration {
            participants = List.copyOf(participants);
            handoffs = List.copyOf(handoffs);
        }
    }

    record ParticipantSummary(UUID employeeId, String duty) {
        public ParticipantSummary {
            Objects.requireNonNull(employeeId, "employeeId");
            Objects.requireNonNull(duty, "duty");
        }
    }

    record HandoffSummary(
            UUID id,
            UUID runId,
            UUID fromEmployeeId,
            UUID toEmployeeId,
            int round,
            String status,
            String requestedAction,
            Instant createdAt) {
        public HandoffSummary {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(runId, "runId");
            Objects.requireNonNull(fromEmployeeId, "fromEmployeeId");
            Objects.requireNonNull(toEmployeeId, "toEmployeeId");
            Objects.requireNonNull(status, "status");
            Objects.requireNonNull(requestedAction, "requestedAction");
            Objects.requireNonNull(createdAt, "createdAt");
        }
    }

    record Finding(
            UUID id,
            UUID runId,
            UUID raisedBy,
            UUID handoffId,
            String severity,
            String description,
            String location,
            FindingStatus status) {
        public Finding {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(runId, "runId");
            Objects.requireNonNull(severity, "severity");
            Objects.requireNonNull(description, "description");
            Objects.requireNonNull(status, "status");
        }
    }

    record ActiveStep(UUID runId, UUID employeeId, int seq, Stage stage, String summary, Instant startedAt) {
        public ActiveStep {
            Objects.requireNonNull(runId, "runId");
            Objects.requireNonNull(employeeId, "employeeId");
            Objects.requireNonNull(stage, "stage");
            Objects.requireNonNull(startedAt, "startedAt");
        }
    }
}
