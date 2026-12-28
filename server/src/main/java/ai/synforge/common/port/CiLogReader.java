package ai.synforge.common.port;

import java.util.Optional;
import java.util.UUID;

/** CI logs of the failure a run was created for. */
public interface CiLogReader {

    /**
     * Returns the end of the log, at most {@code maxChars} long, with secrets redacted. Untrusted.
     *
     * @return empty if the run has no CI log
     */
    Optional<CiLog> read(UUID runId, int maxChars);

    record CiLog(String text, boolean truncated) {
    }
}
