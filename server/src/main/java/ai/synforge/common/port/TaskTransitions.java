package ai.synforge.common.port;

import java.util.UUID;

/** The only way to change a task's state. */
public interface TaskTransitions {

    /**
     * @param expectedVersion the task version the caller last read
     * @param reason may be null
     * @return the new task version
     * @throws PortException NOT_FOUND; FORBIDDEN for an employee actor (Reference 9.6);
     *     VERSION_CONFLICT if the task changed since; INVALID_STATE if the move is not allowed
     */
    int transition(UUID taskId, int expectedVersion, TaskState toState, Actor actor, String reason);
}
