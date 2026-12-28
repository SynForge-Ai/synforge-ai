package ai.synforge.common.port;

import com.fasterxml.jackson.annotation.JsonIgnore;
import java.util.Objects;
import java.util.UUID;

/**
 * Contract C7: job payloads. They hold IDs only; handlers load current data.
 * Kush adds the payloads of the jobs handled by the platform packages.
 */
public final class JobPayloads {

    private JobPayloads() {
    }

    public interface Payload {
        @JsonIgnore
        JobType type();
    }

    /** Starts a run, or resumes it from its checkpoint. */
    public record TaskRun(UUID runId) implements Payload {
        public TaskRun {
            Objects.requireNonNull(runId, "runId");
        }

        @Override
        public JobType type() {
            return JobType.TASK_RUN;
        }
    }

    /** Runs the platform checks on the head commit of a run. */
    public record ChecksRun(UUID runId, String commitSha) implements Payload {
        public ChecksRun {
            Objects.requireNonNull(runId, "runId");
            Objects.requireNonNull(commitSha, "commitSha");
        }

        @Override
        public JobType type() {
            return JobType.CHECKS_RUN;
        }
    }

    /** Builds and signs the Trust Passport of a run. */
    public record PassportBuild(UUID runId) implements Payload {
        public PassportBuild {
            Objects.requireNonNull(runId, "runId");
        }

        @Override
        public JobType type() {
            return JobType.PASSPORT_BUILD;
        }
    }

    /** Analyses a project repository snapshot (platform job). */
    public record ProjectAnalysis(UUID projectId, UUID analysisId) implements Payload {
        public ProjectAnalysis {
            Objects.requireNonNull(projectId, "projectId");
            Objects.requireNonNull(analysisId, "analysisId");
        }

        @Override
        public JobType type() {
            return JobType.PROJECT_ANALYSIS;
        }
    }

    /**
     * Drafts or revises a Work Contract (platform job).
     * {@code feedbackMessageId} is null for the initial draft.
     */
    public record ContractGenerate(UUID taskId, UUID feedbackMessageId) implements Payload {
        public ContractGenerate {
            Objects.requireNonNull(taskId, "taskId");
        }

        @Override
        public JobType type() {
            return JobType.CONTRACT_GENERATE;
        }
    }

    /** Pushes the approved branch and opens a GitHub pull request (platform job). */
    public record PrCreate(UUID taskId, UUID runId) implements Payload {
        public PrCreate {
            Objects.requireNonNull(taskId, "taskId");
            Objects.requireNonNull(runId, "runId");
        }

        @Override
        public JobType type() {
            return JobType.PR_CREATE;
        }
    }

    /** Processes one verified GitHub webhook delivery (platform job). */
    public record WebhookProcess(String deliveryId) implements Payload {
        public WebhookProcess {
            Objects.requireNonNull(deliveryId, "deliveryId");
        }

        @Override
        public JobType type() {
            return JobType.WEBHOOK_PROCESS;
        }
    }

    /** Dispatches notifications triggered by one outbox event (platform job). */
    public record Notify(long outboxEventId) implements Payload {
        @Override
        public JobType type() {
            return JobType.NOTIFY;
        }
    }

    /** Scheduled retention and cleanup sweep (platform job). */
    public record Cleanup() implements Payload {
        @Override
        public JobType type() {
            return JobType.CLEANUP;
        }
    }
}
