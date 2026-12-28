package ai.synforge.common.port;

import static ai.synforge.common.port.PortAssertions.assertRefused;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.zip.GZIPInputStream;
import org.apache.commons.compress.archivers.ArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.junit.jupiter.api.Test;

/** Every {@link RepositorySource} must pass this. */
public abstract class RepositorySourceContractTest {

    public record Commit(UUID workspaceId, UUID projectId, String sha) {
    }

    protected abstract RepositorySource source();

    /** A commit that holds only {@code src/App.java} with the text {@code class App {}}. */
    protected abstract Commit commit() throws Exception;

    @Test
    void returnsTheFilesWithoutGitData() throws Exception {
        Commit commit = commit();
        Map<String, String> files = new LinkedHashMap<>();
        try (InputStream archive = source().openArchive(commit.workspaceId(), commit.projectId(), commit.sha());
                TarArchiveInputStream tar = new TarArchiveInputStream(new GZIPInputStream(archive))) {
            for (ArchiveEntry entry = tar.getNextEntry(); entry != null; entry = tar.getNextEntry()) {
                if (!entry.isDirectory()) {
                    files.put(entry.getName(), new String(tar.readAllBytes()));
                }
            }
        }
        assertThat(files).containsExactly(Map.entry("src/App.java", "class App {}"));
    }

    @Test
    void hidesCommitsOfOtherWorkspacesAndUnknownOnes() throws Exception {
        Commit commit = commit();
        assertRefused(PortException.Code.NOT_FOUND,
                () -> source().openArchive(UUID.randomUUID(), commit.projectId(), commit.sha()));
        assertRefused(PortException.Code.NOT_FOUND,
                () -> source().openArchive(commit.workspaceId(), commit.projectId(), "0".repeat(40)));
    }
}
