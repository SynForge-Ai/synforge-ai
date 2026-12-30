package ai.synforge.common.port.fake.platform;

import ai.synforge.common.port.CommitService;
import ai.synforge.common.port.PortException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** {@link CommitService} that records commits. It checks that a patch looks like a diff but cannot apply it. */
public class FakeCommitService implements CommitService {

    public record Commit(String sha, String parentSha, String patch, String message) {
    }

    private final FakeRunContextReader runs;
    private final Map<UUID, List<Commit>> commits = new HashMap<>();

    public FakeCommitService(FakeRunContextReader runs) {
        this.runs = runs;
    }

    @Override
    public synchronized String commit(UUID runId, String patch, String message) {
        String baseSha = runs.context(runId).contract().baseCommitSha();
        if (patch.lines().noneMatch(line -> line.startsWith("@@ "))) {
            throw new PortException(PortException.Code.INVALID_STATE, "The patch is empty or not a unified diff");
        }
        List<Commit> branch = commits.computeIfAbsent(runId, key -> new ArrayList<>());
        Commit last = branch.isEmpty() ? null : branch.get(branch.size() - 1);
        if (last != null && last.patch().equals(patch) && last.message().equals(message)) {
            return last.sha();
        }
        String parent = last == null ? baseSha : last.sha();
        String sha = sha1(runId + "\n" + parent + "\n" + message + "\n" + patch);
        branch.add(new Commit(sha, parent, patch, message));
        return sha;
    }

    public synchronized List<Commit> commits(UUID runId) {
        return List.copyOf(commits.getOrDefault(runId, List.of()));
    }

    private static String sha1(String text) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-1").digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
