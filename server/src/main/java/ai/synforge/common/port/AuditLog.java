package ai.synforge.common.port;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** Append-only record of denied tool calls and other audited actions. */
public interface AuditLog {

    void record(Entry entry);

    /**
     * @param targetType null if the action has no target
     * @param targetId null if the action has no target
     * @param metadata must not hold secrets or file contents
     */
    record Entry(
            UUID workspaceId, Actor actor, String action, String targetType, UUID targetId,
            Map<String, Object> metadata) {
        public Entry {
            Objects.requireNonNull(actor, "actor");
            Objects.requireNonNull(action, "action");
            metadata = Map.copyOf(metadata);
        }
    }
}
