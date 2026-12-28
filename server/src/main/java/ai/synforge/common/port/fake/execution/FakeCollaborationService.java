package ai.synforge.common.port.fake.execution;

import ai.synforge.common.port.Actor;
import ai.synforge.common.port.CollaborationService;
import ai.synforge.common.port.PortException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class FakeCollaborationService implements CollaborationService {

    private final Map<UUID, Collaboration> collaborations = new ConcurrentHashMap<>();
    private final Map<UUID, List<Finding>> taskFindings = new ConcurrentHashMap<>();
    private final Map<UUID, UUID> findingToTask = new ConcurrentHashMap<>();
    private final Map<UUID, Finding> findingsById = new ConcurrentHashMap<>();
    private final Map<UUID, List<ActiveStep>> stepsByWorkspace = new ConcurrentHashMap<>();

    public void putCollaboration(UUID taskId, Collaboration collaboration) {
        collaborations.put(taskId, collaboration);
    }

    public void putFindings(UUID taskId, List<Finding> findings) {
        taskFindings.put(taskId, new java.util.ArrayList<>(findings));
        for (Finding f : findings) {
            findingsById.put(f.id(), f);
            findingToTask.put(f.id(), taskId);
        }
    }

    public void putActiveSteps(UUID workspaceId, List<ActiveStep> steps) {
        stepsByWorkspace.put(workspaceId, List.copyOf(steps));
    }

    @Override
    public Collaboration read(UUID taskId) {
        return collaborations.getOrDefault(taskId, new Collaboration(List.of(), List.of()));
    }

    @Override
    public List<Finding> findings(UUID taskId) {
        return List.copyOf(taskFindings.getOrDefault(taskId, List.of()));
    }

    @Override
    public List<ActiveStep> activeSteps(UUID workspaceId) {
        return List.copyOf(stepsByWorkspace.getOrDefault(workspaceId, List.of()));
    }

    @Override
    public synchronized Finding resolveFinding(UUID findingId, Resolution resolution, Actor actor, String comment) {
        if (actor.type() != Actor.Type.USER) {
            throw new PortException(PortException.Code.FORBIDDEN, "Only a user may resolve a finding");
        }
        if (comment == null || comment.isBlank()) {
            throw new PortException(PortException.Code.INVALID_STATE, "A comment is required to resolve a finding");
        }
        Finding existing = findingsById.get(findingId);
        if (existing == null) {
            throw new PortException(PortException.Code.NOT_FOUND, "Finding not found: " + findingId);
        }
        if (existing.status() != FindingStatus.OPEN && existing.status() != FindingStatus.ESCALATED) {
            throw new PortException(PortException.Code.INVALID_STATE, "Finding is already closed: " + existing.status());
        }
        FindingStatus nextStatus = resolution == Resolution.ACCEPTED_RISK
                ? FindingStatus.ACCEPTED_RISK
                : FindingStatus.FIXED;
        Finding updated = new Finding(
                existing.id(),
                existing.runId(),
                existing.raisedBy(),
                existing.handoffId(),
                existing.severity(),
                existing.description(),
                existing.location(),
                nextStatus);
        findingsById.put(findingId, updated);
        UUID taskId = findingToTask.get(findingId);
        List<Finding> list = taskFindings.get(taskId);
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id().equals(findingId)) {
                list.set(i, updated);
                break;
            }
        }
        return updated;
    }
}
