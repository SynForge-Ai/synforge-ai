package ai.synforge.common.port;

import com.fasterxml.jackson.annotation.JsonValue;
import java.time.Duration;
import java.util.Locale;

/** Background jobs with their default retries and timeout (Reference 14.3). */
public enum JobType {
    PROJECT_ANALYSIS(2, Duration.ofMinutes(15)),
    CONTRACT_GENERATE(3, Duration.ofMinutes(3)),
    TASK_RUN(2, Duration.ofMinutes(60)),
    CHECKS_RUN(1, Duration.ofMinutes(20)),
    PASSPORT_BUILD(3, Duration.ofMinutes(5)),
    PR_CREATE(5, Duration.ofMinutes(2)),
    WEBHOOK_PROCESS(5, Duration.ofMinutes(1)),
    NOTIFY(5, Duration.ofSeconds(30)),
    /** Runs on a schedule. The Reference sets no timeout, so {@link #timeout()} is null. */
    CLEANUP(0, null);

    private final int retries;
    private final Duration timeout;

    JobType(int retries, Duration timeout) {
        this.retries = retries;
        this.timeout = timeout;
    }

    @JsonValue
    public String value() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** The first attempt plus the retries: {@code jobs.max_attempts}. */
    public int maxAttempts() {
        return retries + 1;
    }

    public Duration timeout() {
        return timeout;
    }
}
