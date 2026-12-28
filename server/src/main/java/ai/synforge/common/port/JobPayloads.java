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
}
