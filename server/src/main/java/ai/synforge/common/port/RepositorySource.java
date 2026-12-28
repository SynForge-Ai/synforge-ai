package ai.synforge.common.port;

import java.io.InputStream;
import java.util.UUID;

/** Source code for the sandbox. */
public interface RepositorySource {

    /**
     * Opens a gzipped tar of one commit. Paths are relative to the repository root. It holds no {@code .git}
     * folder and no credentials. The caller closes the stream. The content is untrusted.
     *
     * @throws PortException NOT_FOUND, REPO_NOT_GRANTED or GITHUB_UNAVAILABLE
     */
    InputStream openArchive(UUID workspaceId, UUID projectId, String commitSha);
}
