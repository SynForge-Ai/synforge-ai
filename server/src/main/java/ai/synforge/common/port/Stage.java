package ai.synforge.common.port;

import com.fasterxml.jackson.annotation.JsonValue;
import java.util.Locale;

/** Values of {@code task_runs.stage}. */
public enum Stage {
    UNDERSTAND, PLAN, CODE, TEST, FINALIZE;

    @JsonValue
    public String value() {
        return name().toLowerCase(Locale.ROOT);
    }
}
