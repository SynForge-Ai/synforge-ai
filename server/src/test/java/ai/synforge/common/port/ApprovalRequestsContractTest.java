package ai.synforge.common.port;

import static ai.synforge.common.port.PortAssertions.assertRefused;
import static org.assertj.core.api.Assertions.assertThat;

import ai.synforge.common.port.ApprovalRequests.Status;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Every {@link ApprovalRequests} must pass this. */
public abstract class ApprovalRequestsContractTest {

    public record Subject(UUID runId, UUID employeeId) {
    }

    protected abstract ApprovalRequests approvals();

    protected abstract Subject subject();

    /** Decides as the user. */
    protected abstract void decide(UUID approvalId, Status status);

    @Test
    void raisesOnePendingRequestPerSubject() {
        Subject s = subject();
        UUID network = approvals().requestPermission(s.runId(), s.employeeId(), Capability.NETWORK_PACKAGES, "npm");

        assertThat(approvals().status(network)).isEqualTo(Status.PENDING);
        assertThat(approvals().requestPermission(s.runId(), s.employeeId(), Capability.NETWORK_PACKAGES, "again"))
                .isEqualTo(network);
        assertThat(approvals().requestPermission(s.runId(), s.employeeId(), Capability.CI_READ, "logs"))
                .isNotEqualTo(network);
        assertThat(approvals().requestBudget(s.runId(), s.employeeId(), BudgetService.Level.RUN, 10))
                .isNotEqualTo(network);
    }

    @Test
    void reportsTheDecisionAndAllowsANewRequestAfterIt() {
        Subject s = subject();
        UUID first = approvals().requestBudget(s.runId(), s.employeeId(), BudgetService.Level.EMPLOYEE, 10);
        decide(first, Status.REJECTED);

        assertThat(approvals().status(first)).isEqualTo(Status.REJECTED);
        assertThat(approvals().requestBudget(s.runId(), s.employeeId(), BudgetService.Level.EMPLOYEE, 10))
                .isNotEqualTo(first);
    }

    @Test
    void refusesUnknownIds() {
        assertRefused(PortException.Code.NOT_FOUND, () -> approvals().status(UUID.randomUUID()));
        assertRefused(PortException.Code.NOT_FOUND, () -> approvals()
                .requestPermission(UUID.randomUUID(), subject().employeeId(), Capability.CI_READ, "logs"));
    }
}
