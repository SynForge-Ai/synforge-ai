package ai.synforge.common.port;

import com.fasterxml.jackson.annotation.JsonValue;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Reads Trust Passport versions, unverified items, and evidence stats, and seals a Passport after a human decision.
 * Implemented by execution ({@code evidence/}); consumed by {@code review/} and {@code employee/}.
 */
public interface PassportService {

    Optional<PassportSnapshot> current(UUID taskId);

    Optional<PassportSnapshot> version(UUID taskId, int version);

    List<PassportItem> unverifiedItems(UUID taskId);

    /** Per-employee evidence counts (demo tasks excluded). */
    EmployeeEvidenceStats evidenceStats(UUID employeeId);

    /**
     * Seals the current issued Passport against the human decision approval.
     * Sealing again with the same {@code approvalId} returns the sealed snapshot.
     *
     * @throws PortException NOT_FOUND if no passport exists; INVALID_STATE if already sealed with another approval
     */
    PassportSnapshot seal(UUID taskId, UUID approvalId);

    enum Status {
        ISSUED, SEALED, SUPERSEDED;

        @JsonValue
        public String value() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    enum Label {
        PROVEN, CHECKED, NOT_VERIFIED;

        @JsonValue
        public String value() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    record PassportSnapshot(
            UUID id,
            UUID taskId,
            UUID runId,
            int version,
            Status status,
            String headSha,
            String contentHash,
            String previousHash,
            String signature,
            String keyId,
            UUID documentArtifactId,
            UUID decisionApprovalId,
            Instant issuedAt,
            Instant sealedAt,
            List<PassportItem> items) {
        public PassportSnapshot {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(taskId, "taskId");
            Objects.requireNonNull(runId, "runId");
            Objects.requireNonNull(status, "status");
            Objects.requireNonNull(headSha, "headSha");
            Objects.requireNonNull(contentHash, "contentHash");
            Objects.requireNonNull(signature, "signature");
            Objects.requireNonNull(keyId, "keyId");
            Objects.requireNonNull(documentArtifactId, "documentArtifactId");
            Objects.requireNonNull(issuedAt, "issuedAt");
            items = List.copyOf(items);
        }
    }

    record PassportItem(
            UUID id,
            UUID criterionId,
            String statement,
            Label label,
            String reason,
            boolean needsAttention,
            List<UUID> artifactIds) {
        public PassportItem {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(statement, "statement");
            Objects.requireNonNull(label, "label");
            if (label == Label.NOT_VERIFIED && (reason == null || reason.isBlank())) {
                throw new IllegalArgumentException("reason is required when label is not_verified");
            }
            artifactIds = List.copyOf(artifactIds);
        }
    }

    record EmployeeEvidenceStats(int criteriaProven, int criteriaChecked, int criteriaNotVerified) {
    }
}
