package ai.synforge.common.port.fake.execution;

import ai.synforge.common.port.ArtifactStore;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class FakeArtifactStore implements ArtifactStore {

    private final Map<UUID, Entry> entries = new ConcurrentHashMap<>();

    @Override
    public StoredArtifact put(UUID workspaceId, UUID runId, Kind kind, InputStream content) {
        byte[] bytes;
        try {
            bytes = content.readAllBytes();
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
        UUID id = UUID.randomUUID();
        String storageKey = workspaceId + "/" + (runId != null ? runId : "workspace") + "/" + id;
        StoredArtifact meta = new StoredArtifact(id, workspaceId, runId, kind, storageKey, sha256Hex(bytes), bytes.length);
        entries.put(id, new Entry(meta, bytes));
        return meta;
    }

    @Override
    public Optional<InputStream> get(UUID workspaceId, UUID artifactId) {
        Entry entry = entries.get(artifactId);
        if (entry == null || !entry.meta().workspaceId().equals(workspaceId)) {
            return Optional.empty();
        }
        return Optional.of(new ByteArrayInputStream(entry.bytes()));
    }

    @Override
    public Optional<URI> signedUrl(UUID workspaceId, UUID artifactId, Duration ttl) {
        Entry entry = entries.get(artifactId);
        if (entry == null || !entry.meta().workspaceId().equals(workspaceId)) {
            return Optional.empty();
        }
        return Optional.of(URI.create("http://localhost:9000/synforge-artifacts/"
                + entry.meta().storageKey()
                + "?ttl=" + ttl.toSeconds()));
    }

    @Override
    public boolean delete(UUID workspaceId, UUID artifactId) {
        Entry entry = entries.get(artifactId);
        if (entry == null || !entry.meta().workspaceId().equals(workspaceId)) {
            return false;
        }
        return entries.remove(artifactId, entry);
    }

    private static String sha256Hex(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private record Entry(StoredArtifact meta, byte[] bytes) {
    }
}
