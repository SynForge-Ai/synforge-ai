package ai.synforge.common.port;

import com.fasterxml.jackson.annotation.JsonValue;
import java.util.Locale;

/** Values of {@code tasks.state}. The allowed moves are enforced behind {@link TaskTransitions}. */
public enum TaskState {
    DRAFT, CONTRACT_PENDING, APPROVED, QUEUED, RUNNING, PAUSED, NEEDS_INPUT, READY_FOR_REVIEW,
    CHANGES_REQUESTED, APPROVED_RESULT, PR_CREATED, MERGED, REJECTED, CANCELLED, FAILED;

    @JsonValue
    public String value() {
        return name().toLowerCase(Locale.ROOT);
    }
}
