package ai.synforge.agentclient;

import java.util.Objects;
import java.util.UUID;

/** What a verified token of the agent service stands for. */
public sealed interface AgentToken {

    UUID tokenId();

    UUID workspaceId();

    /** Belongs to one claim of one run. {@code jobId} and {@code fence} are never shown to Python (C10-01). */
    record Run(UUID tokenId, UUID workspaceId, UUID runId, UUID jobId, long fence) implements AgentToken {
        public Run {
            Objects.requireNonNull(tokenId, "tokenId");
            Objects.requireNonNull(workspaceId, "workspaceId");
            Objects.requireNonNull(runId, "runId");
            Objects.requireNonNull(jobId, "jobId");
        }
    }

    /** Belongs to one contract draft or briefing, which has no run (D-18). */
    record Service(UUID tokenId, UUID workspaceId, Purpose purpose) implements AgentToken {
        public Service {
            Objects.requireNonNull(tokenId, "tokenId");
            Objects.requireNonNull(workspaceId, "workspaceId");
            Objects.requireNonNull(purpose, "purpose");
        }
    }

    enum Purpose {
        DRAFT, BRIEFING
    }
}
