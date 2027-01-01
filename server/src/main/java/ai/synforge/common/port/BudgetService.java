package ai.synforge.common.port;

import com.fasterxml.jackson.annotation.JsonValue;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/**
 * Reserves and records spending. All amounts are micro-USD.
 *
 * <p>A reservation can be closed only from its own scope: the same workspace and the same run (or no run). Otherwise
 * {@code settle} and {@code release} throw {@link PortException} NOT_FOUND, as for an unknown reservation. The
 * employee is not compared, because the agent service does not name one when it settles.
 */
public interface BudgetService {

    /** Reserves only if spent + reserved + estimate stays within every limit of the scope. */
    Decision reserve(Scope scope, long estimateMicro);

    /**
     * Records the actual cost, even above the estimate, and frees the reservation.
     * Settling a closed reservation again changes nothing.
     */
    void settle(Scope scope, UUID reservationId, long actualMicro, Usage usage);

    /** Frees an unused reservation. Does nothing if it is already closed. */
    void release(Scope scope, UUID reservationId);

    /**
     * @param employeeId null for contract drafts and briefings
     * @param runId null for contract drafts and briefings
     */
    record Scope(UUID workspaceId, UUID employeeId, UUID runId) {
        public Scope {
            Objects.requireNonNull(workspaceId, "workspaceId");
        }
    }

    /** Matches {@code scope} of the budget.warning event. RUN is the budget cap of the contract. */
    enum Level {
        RUN, EMPLOYEE, WORKSPACE;

        @JsonValue
        public String value() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    sealed interface Decision {
    }

    record Reserved(UUID reservationId, long reservedMicro) implements Decision {
    }

    /** Nothing was reserved. {@code level} is the first limit reached: run, then employee, then workspace. */
    record LimitReached(Level level, long spentMicro, long limitMicro) implements Decision {
    }

    /** @param providerRequestId null if the provider gave none */
    record Usage(String model, String providerRequestId, long inputTokens, long outputTokens, int sandboxSeconds) {
    }
}
