package ai.synforge.common.port;

import java.util.Map;
import java.util.UUID;

/** Publishes workspace events through the outbox. Events of a run go through {@link ActivityLog}. */
public interface EventPublisher {

    /** Joins the caller's transaction, so a rolled-back change publishes nothing. */
    void publish(UUID workspaceId, ActivityType type, Map<String, Object> payload);
}
