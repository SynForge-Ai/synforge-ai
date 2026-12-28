package ai.synforge.common.port.fake.platform;

import ai.synforge.common.port.ActivityType;
import ai.synforge.common.port.EventPublisher;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

/** In-memory {@link EventPublisher}. It has no transactions. */
public class FakeEventPublisher implements EventPublisher {

    public record Event(UUID workspaceId, ActivityType type, Map<String, Object> payload) {
    }

    private final List<Event> events = new CopyOnWriteArrayList<>();

    @Override
    public void publish(UUID workspaceId, ActivityType type, Map<String, Object> payload) {
        events.add(new Event(workspaceId, type, Collections.unmodifiableMap(new HashMap<>(payload))));
    }

    public List<Event> events() {
        return List.copyOf(events);
    }
}
