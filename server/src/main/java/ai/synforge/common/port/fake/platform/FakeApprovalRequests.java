package ai.synforge.common.port.fake.platform;

import ai.synforge.common.port.ApprovalRequests;
import ai.synforge.common.port.BudgetService;
import ai.synforge.common.port.Capability;
import ai.synforge.common.port.PortException;
import com.github.f4b6a3.uuid.UuidCreator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** In-memory {@link ApprovalRequests}. {@link #decide} plays the user. */
public class FakeApprovalRequests implements ApprovalRequests {

    private final FakeRunContextReader runs;
    private final Map<List<Object>, UUID> latest = new HashMap<>();
    private final Map<UUID, Status> statuses = new HashMap<>();

    public FakeApprovalRequests(FakeRunContextReader runs) {
        this.runs = runs;
    }

    @Override
    public synchronized UUID requestPermission(UUID runId, UUID employeeId, Capability capability, String reason) {
        return request(runId, List.of(runId, employeeId, capability));
    }

    @Override
    public synchronized UUID requestBudget(
            UUID runId, UUID employeeId, BudgetService.Level level, long estimateMicro) {
        return request(runId, List.of(runId, employeeId, level));
    }

    @Override
    public synchronized Status status(UUID approvalId) {
        Status status = statuses.get(approvalId);
        if (status == null) {
            throw new PortException(PortException.Code.NOT_FOUND, "Unknown approval");
        }
        return status;
    }

    public synchronized void decide(UUID approvalId, Status status) {
        status(approvalId);
        statuses.put(approvalId, status);
    }

    private UUID request(UUID runId, List<Object> subject) {
        runs.find(runId);
        UUID id = latest.get(subject);
        if (id == null || statuses.get(id) != Status.PENDING) {
            id = UuidCreator.getTimeOrderedEpoch();
            latest.put(subject, id);
            statuses.put(id, Status.PENDING);
        }
        return id;
    }
}
