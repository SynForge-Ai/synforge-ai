package ai.synforge.common.port;

import java.util.Map;
import java.util.UUID;

/** Activity of one run. The event and its outbox row are saved in one transaction. */
public interface ActivityLog {

    /**
     * Checks in the same transaction that the job is still held, so a stale worker cannot add events.
     *
     * @param employeeId null for platform activity
     * @param stage null when the event belongs to no stage
     * @param payload already redacted; must match the event schema of {@code type}
     * @param jobId the running job that produced the event
     * @param fence the fence of that job's claim
     * @return the sequence number: 1 for the first event of a run, then rising by 1
     * @throws StaleJobException if the job is no longer held
     * @throws PortException NOT_FOUND
     */
    long append(
            UUID runId, UUID employeeId, ActivityType type, Stage stage, Map<String, Object> payload, UUID jobId,
            long fence);
}
