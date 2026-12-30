package ai.synforge.common.port;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Reads the reviewable result summary, diff, files, checks, and warnings for a task.
 * Implemented by execution; consumed by {@code review/}.
 */
public interface ResultReader {

    /** Returns empty if the task has no completed result yet. */
    Optional<TaskResult> read(UUID taskId);

    /**
     * @param patchArtifactId downloadable patch artifact when PRs are disabled (D-13); may be null
     */
    record TaskResult(
            String summary,
            String headSha,
            int passportVersion,
            String diff,
            List<ChangedFile> files,
            List<CheckItem> checks,
            List<String> warnings,
            UUID patchArtifactId) {
        public TaskResult {
            Objects.requireNonNull(summary, "summary");
            Objects.requireNonNull(headSha, "headSha");
            Objects.requireNonNull(diff, "diff");
            files = List.copyOf(files);
            checks = List.copyOf(checks);
            warnings = List.copyOf(warnings);
        }
    }

    record ChangedFile(String path, int additions, int deletions) {
        public ChangedFile {
            Objects.requireNonNull(path, "path");
            if (additions < 0 || deletions < 0) {
                throw new IllegalArgumentException("line counts must be >= 0");
            }
        }
    }

    record CheckItem(String kind, String status, String notRunReason) {
        public CheckItem {
            Objects.requireNonNull(kind, "kind");
            Objects.requireNonNull(status, "status");
            if ("not_run".equals(status) && (notRunReason == null || notRunReason.isBlank())) {
                throw new IllegalArgumentException("notRunReason is required when status is not_run");
            }
        }
    }
}
