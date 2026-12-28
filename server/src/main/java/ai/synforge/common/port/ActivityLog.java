package ai.synforge.common.port;

import java.util.Map;
import java.util.UUID;

/** Activity of one run. The event and its outbox row are saved in one transaction. */
public interface ActivityLog {

    /**
     * @param employeeId null for platform activity
     * @param stage null when the event belongs to no stage
     * @param payload already redacted; must match the event schema of {@code type}
     * @return the sequence number: 1 for the first event of a run, then rising by 1
     */
    long append(UUID runId, UUID employeeId, ActivityType type, Stage stage, Map<String, Object> payload);
}
