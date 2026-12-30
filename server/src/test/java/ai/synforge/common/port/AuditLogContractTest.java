package ai.synforge.common.port;

import static org.assertj.core.api.Assertions.assertThat;

import ai.synforge.common.port.AuditLog.Entry;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Every {@link AuditLog} must pass this. */
public abstract class AuditLogContractTest {

    protected abstract AuditLog audit();

    protected abstract UUID workspace();

    /** Entries of a workspace, oldest first. */
    protected abstract List<Entry> entries(UUID workspaceId);

    @Test
    void keepsEntriesInOrder() {
        UUID workspace = workspace();
        Entry denied = new Entry(workspace, Actor.employee(UUID.randomUUID()), "tool.denied", "tool_call",
                UUID.randomUUID(), Map.of("ruleId", "POL_PROTECTED_PATH"));
        Entry other = new Entry(workspace, Actor.SYSTEM, "run.failed", null, null, Map.of());

        audit().record(denied);
        audit().record(other);

        assertThat(entries(workspace)).containsExactly(denied, other);
    }
}
