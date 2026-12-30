package ai.synforge.common.port;

import java.util.UUID;

/** The only way to change a task's state. */
public interface TaskTransitions {

    /**
     * For API and user actions. Workers must use the overload with a job.
     *
     * @param expectedVersion the task version the caller last read
     * @param reason may be null
     * @return the new task version
     * @throws PortException NOT_FOUND; FORBIDDEN for an employee actor (Reference 9.6);
     *     VERSION_CONFLICT if the task changed since; INVALID_STATE if the move is not allowed
     */
    int transition(UUID taskId, int expectedVersion, TaskState toState, Actor actor, String reason);

    /**
     * For workers. Checks in the same transaction that the job is still held.
     *
     * @param fence the fence of the job's claim
     * @throws StaleJobException if the job is no longer held; checked before the version and the move
     * @throws PortException as in the other overload
     */
    int transition(
            UUID taskId, int expectedVersion, TaskState toState, Actor actor, String reason, UUID jobId, long fence);
}
