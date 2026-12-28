package ai.synforge.common.port.fake.platform;

import ai.synforge.common.port.PortException;
import ai.synforge.common.port.RepositorySource;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** {@link RepositorySource} that serves archives given to {@link #put}. */
public class FakeRepositorySource implements RepositorySource {

    private record Key(UUID workspaceId, UUID projectId, String commitSha) {
    }

    private final Map<Key, byte[]> archives = new ConcurrentHashMap<>();

    @Override
    public InputStream openArchive(UUID workspaceId, UUID projectId, String commitSha) {
        byte[] archive = archives.get(new Key(workspaceId, projectId, commitSha));
        if (archive == null) {
            throw new PortException(PortException.Code.NOT_FOUND, "Unknown commit");
        }
        return new ByteArrayInputStream(archive);
    }

    /** @param tarGz a gzipped tar without a {@code .git} folder */
    public void put(UUID workspaceId, UUID projectId, String commitSha, byte[] tarGz) {
        archives.put(new Key(workspaceId, projectId, commitSha), tarGz.clone());
    }
}
