package ai.synforge.common.port;

import com.fasterxml.jackson.annotation.JsonValue;
import java.util.Locale;
import java.util.Objects;

/**
 * Reports LLM circuit breaker state and runner capacity.
 * Implemented by execution; consumed by {@code controlroom/} and First-Day readiness checks.
 */
public interface HealthProbe {

    ExecutionHealth check();

    enum CircuitState {
        CLOSED, OPEN, HALF_OPEN;

        @JsonValue
        public String value() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    record ExecutionHealth(
            CircuitState llmCircuitState,
            boolean runnerAvailable,
            int runnerCapacityUsed,
            int runnerCapacityTotal) {
        public ExecutionHealth {
            Objects.requireNonNull(llmCircuitState, "llmCircuitState");
            if (runnerCapacityUsed < 0 || runnerCapacityTotal < 0) {
                throw new IllegalArgumentException("runner capacity must be >= 0");
            }
        }
    }
}
