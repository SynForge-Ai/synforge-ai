package ai.synforge.common.port;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Contract tests for {@link ArtifactStore}. Enforces workspace scoping on get, signedUrl, and delete. */
public abstract class ArtifactStoreContractTest {

    protected abstract ArtifactStore store();

    @Test
    void roundTripsArtifactAndIsolatesWorkspaces() throws Exception {
        UUID wsA = UUID.randomUUID();
        UUID wsB = UUID.randomUUID();
        UUID runId = UUID.randomUUID();
        byte[] content = "hello-artifact".getBytes(StandardCharsets.UTF_8);

        ArtifactStore.StoredArtifact saved = store().put(
                wsA, runId, ArtifactStore.Kind.TEST_REPORT, new ByteArrayInputStream(content));
        assertThat(saved.workspaceId()).isEqualTo(wsA);
        assertThat(saved.runId()).isEqualTo(runId);
        assertThat(saved.sizeBytes()).isEqualTo(content.length);
        assertThat(saved.sha256()).hasSize(64);

        try (InputStream read = store().get(wsA, saved.id()).orElseThrow()) {
            assertThat(read.readAllBytes()).isEqualTo(content);
        }
        assertThat(store().signedUrl(wsA, saved.id(), Duration.ofMinutes(5))).isPresent();

        // Cross-tenant isolation: workspace B must not read, sign, or delete workspace A's artifact
        assertThat(store().get(wsB, saved.id())).isEmpty();
        assertThat(store().signedUrl(wsB, saved.id(), Duration.ofMinutes(5))).isEmpty();
        assertThat(store().delete(wsB, saved.id())).isFalse();

        // Owner workspace can delete; repeat delete returns false
        assertThat(store().delete(wsA, saved.id())).isTrue();
        assertThat(store().delete(wsA, saved.id())).isFalse();
        Optional<InputStream> afterDelete = store().get(wsA, saved.id());
        assertThat(afterDelete).isEmpty();
    }
}
