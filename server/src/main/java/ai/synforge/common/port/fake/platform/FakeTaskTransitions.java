package ai.synforge.common.port.fake.platform;

import static ai.synforge.common.port.TaskState.*;

import ai.synforge.common.port.Actor;
import ai.synforge.common.port.PortException;
import ai.synforge.common.port.TaskState;
import ai.synforge.common.port.TaskTransitions;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** In-memory {@link TaskTransitions} with the state diagram of Reference section 8. */
public class FakeTaskTransitions implements TaskTransitions {

    private static final Map<TaskState, Set<TaskState>> MOVES = Map.ofEntries(
            Map.entry(DRAFT, Set.of(CONTRACT_PENDING, CANCELLED)),
            Map.entry(CONTRACT_PENDING, Set.of(APPROVED, DRAFT, CANCELLED)),
            Map.entry(APPROVED, Set.of(QUEUED, CANCELLED)),
            Map.entry(QUEUED, Set.of(RUNNING, PAUSED, CANCELLED)),
            Map.entry(RUNNING, Set.of(PAUSED, NEEDS_INPUT, READY_FOR_REVIEW, FAILED, CANCELLED)),
            Map.entry(PAUSED, Set.of(QUEUED, CANCELLED)),
            Map.entry(NEEDS_INPUT, Set.of(QUEUED, CANCELLED)),
            Map.entry(READY_FOR_REVIEW, Set.of(APPROVED_RESULT, CHANGES_REQUESTED, REJECTED, CANCELLED)),
            Map.entry(CHANGES_REQUESTED, Set.of(QUEUED, CONTRACT_PENDING, CANCELLED)),
            Map.entry(APPROVED_RESULT, Set.of(PR_CREATED, QUEUED, CANCELLED)),
            Map.entry(PR_CREATED, Set.of(REJECTED, MERGED, CANCELLED)),
            Map.entry(FAILED, Set.of(QUEUED, CANCELLED)),
            Map.entry(MERGED, Set.of()),
            Map.entry(REJECTED, Set.of()),
            Map.entry(CANCELLED, Set.of()));

    private record Task(TaskState state, int version) {
    }

    private final FakeJobQueue jobs;
    private final Map<UUID, Task> tasks = new HashMap<>();

    public FakeTaskTransitions(FakeJobQueue jobs) {
        this.jobs = jobs;
    }

    @Override
    public synchronized int transition(
            UUID taskId, int expectedVersion, TaskState toState, Actor actor, String reason) {
        Task task = find(taskId);
        if (actor.type() == Actor.Type.EMPLOYEE) {
            throw new PortException(PortException.Code.FORBIDDEN, "Employees cannot change a task's state");
        }
        if (task.version() != expectedVersion) {
            throw new PortException(PortException.Code.VERSION_CONFLICT, "The task changed");
        }
        if (!MOVES.get(task.state()).contains(toState)) {
            throw new PortException(
                    PortException.Code.INVALID_STATE, task.state().value() + " cannot become " + toState.value());
        }
        tasks.put(taskId, new Task(toState, expectedVersion + 1));
        return expectedVersion + 1;
    }

    @Override
    public synchronized int transition(
            UUID taskId, int expectedVersion, TaskState toState, Actor actor, String reason, UUID jobId, long fence) {
        jobs.requireHeld(jobId, fence);
        return transition(taskId, expectedVersion, toState, actor, reason);
    }

    public synchronized void add(UUID taskId, TaskState state, int version) {
        tasks.put(taskId, new Task(state, version));
    }

    public synchronized TaskState state(UUID taskId) {
        return find(taskId).state();
    }

    private Task find(UUID taskId) {
        Task task = tasks.get(taskId);
        if (task == null) {
            throw new PortException(PortException.Code.NOT_FOUND, "Unknown task");
        }
        return task;
    }
}
