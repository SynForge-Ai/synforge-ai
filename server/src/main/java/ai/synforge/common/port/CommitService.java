package ai.synforge.common.port;

import java.util.UUID;

/** Commits on a run's branch. Pushing and pull requests happen elsewhere, after human approval. */
public interface CommitService {

    /**
     * Commits a unified diff on top of the run's last commit, or on its base commit.
     * Repeating the last commit with the same patch and message returns the same SHA.
     *
     * @throws PortException NOT_FOUND, or INVALID_STATE if the patch is empty or does not apply
     */
    String commit(UUID runId, String patch, String message);
}
