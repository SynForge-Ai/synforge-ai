package ai.synforge.common.port;

import com.fasterxml.jackson.annotation.JsonValue;
import java.util.Locale;
import java.util.UUID;

/**
 * Asks the user for a permission or more budget. Only a user can decide, so this port cannot.
 * Repeating a request that is still pending returns the same approval ID.
 */
public interface ApprovalRequests {

    UUID requestPermission(UUID runId, UUID employeeId, Capability capability, String reason);

    /** @param estimateMicro the reservation that did not fit */
    UUID requestBudget(UUID runId, UUID employeeId, BudgetService.Level level, long estimateMicro);

    /** Needed to resume a run with the user's decision (C10). */
    Status status(UUID approvalId);

    enum Status {
        PENDING, APPROVED, REJECTED, EXPIRED;

        @JsonValue
        public String value() {
            return name().toLowerCase(Locale.ROOT);
        }
    }
}
