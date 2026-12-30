package ai.synforge.common.port.fake.execution;

import ai.synforge.common.port.ResultReader;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class FakeResultReader implements ResultReader {

    private final Map<UUID, TaskResult> results = new ConcurrentHashMap<>();

    public void put(UUID taskId, TaskResult result) {
        results.put(taskId, result);
    }

    @Override
    public Optional<TaskResult> read(UUID taskId) {
        return Optional.ofNullable(results.get(taskId));
    }
}
