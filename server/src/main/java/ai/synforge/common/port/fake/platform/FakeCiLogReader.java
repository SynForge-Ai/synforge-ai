package ai.synforge.common.port.fake.platform;

import ai.synforge.common.port.CiLogReader;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/** {@link CiLogReader} that serves logs given to {@link #put}. It redacts GitHub tokens only. */
public class FakeCiLogReader implements CiLogReader {

    private static final Pattern GITHUB_TOKEN = Pattern.compile("gh[a-z]_[A-Za-z0-9]{20,}");

    private final Map<UUID, String> logs = new ConcurrentHashMap<>();

    @Override
    public Optional<CiLog> read(UUID runId, int maxChars) {
        return Optional.ofNullable(logs.get(runId)).map(log -> {
            // Redact before cutting, so a token split by the cut cannot leak in part.
            String redacted = GITHUB_TOKEN.matcher(log).replaceAll("[redacted]");
            boolean truncated = redacted.length() > maxChars;
            return new CiLog(truncated ? redacted.substring(redacted.length() - maxChars) : redacted, truncated);
        });
    }

    public void put(UUID runId, String log) {
        logs.put(runId, log);
    }
}
