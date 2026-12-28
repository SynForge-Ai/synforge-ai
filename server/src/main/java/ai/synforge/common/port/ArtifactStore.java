package ai.synforge.common.port;

import com.fasterxml.jackson.annotation.JsonValue;
import java.io.InputStream;
import java.net.URI;
import java.time.Duration;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Workspace-scoped object storage for diffs, logs, reports, docs, and Passport JSON.
 * Implemented by execution ({@code evidence/}); consumed by platform and execution.
 */
public interface ArtifactStore {

    /**
     * Stores an artifact and computes its SHA-256 and byte length. Caller closes {@code content}.
     *
     * @param runId null for workspace/project artifacts not tied to a single run
     */
    StoredArtifact put(UUID workspaceId, UUID runId, Kind kind, InputStream content);

    /** Returns empty if missing or owned by another workspace. Caller closes the stream. */
    Optional<InputStream> get(UUID workspaceId, UUID artifactId);

    /** Returns a short-lived signed download URL, or empty if missing or owned by another workspace. */
    Optional<URI> signedUrl(UUID workspaceId, UUID artifactId, Duration ttl);

    /** Deletes an artifact scoped to {@code workspaceId}; returns false if absent or owned by another workspace. */
    boolean delete(UUID workspaceId, UUID artifactId);

    enum Kind {
        DIFF, LOG, TEST_REPORT, SCAN_REPORT, DOC, PASSPORT_JSON;

        @JsonValue
        public String value() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    record StoredArtifact(
            UUID id,
            UUID workspaceId,
            UUID runId,
            Kind kind,
            String storageKey,
            String sha256,
            long sizeBytes) {
        public StoredArtifact {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(workspaceId, "workspaceId");
            Objects.requireNonNull(kind, "kind");
            Objects.requireNonNull(storageKey, "storageKey");
            Objects.requireNonNull(sha256, "sha256");
            if (sizeBytes < 0) {
                throw new IllegalArgumentException("sizeBytes must be >= 0");
            }
        }
    }
}
