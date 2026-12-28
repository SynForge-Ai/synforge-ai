package ai.synforge.common.port;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Every {@link EventPublisher} must pass this. */
public abstract class EventPublisherContractTest {

    protected abstract EventPublisher publisher();

    protected abstract UUID workspace();

    /** Payloads published to a workspace, oldest first. */
    protected abstract List<Map<String, Object>> published(UUID workspaceId, ActivityType type);

    @Test
    void publishesOnlyToTheGivenWorkspace() {
        UUID workspace = workspace();
        UUID other = workspace();
        Map<String, Object> payload = Map.of("taskId", "t", "passportId", "p", "version", 1);

        publisher().publish(workspace, ActivityType.PASSPORT_ISSUED, payload);

        assertThat(published(workspace, ActivityType.PASSPORT_ISSUED)).containsExactly(payload);
        assertThat(published(other, ActivityType.PASSPORT_ISSUED)).isEmpty();
    }
}
