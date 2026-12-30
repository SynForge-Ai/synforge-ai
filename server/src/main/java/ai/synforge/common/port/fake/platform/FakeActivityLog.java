package ai.synforge.common.port.fake.platform;

import ai.synforge.common.port.ActivityLog;
import ai.synforge.common.port.ActivityType;
import ai.synforge.common.port.PortException;
import ai.synforge.common.port.Stage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** In-memory {@link ActivityLog} for the runs known to a {@link FakeRunContextReader}. */
public class FakeActivityLog implements ActivityLog {

    public record Event(
            UUID runId, long seq, UUID employeeId, ActivityType type, Stage stage, Map<String, Object> payload) {
    }

    private final FakeRunContextReader runs;
    private final FakeJobQueue jobs;
    private final List<Event> events = new ArrayList<>();

    public FakeActivityLog(FakeRunContextReader runs, FakeJobQueue jobs) {
        this.runs = runs;
        this.jobs = jobs;
    }

    @Override
    public synchronized long append(
            UUID runId, UUID employeeId, ActivityType type, Stage stage, Map<String, Object> payload, UUID jobId,
            long fence) {
        if (!runs.exists(runId)) {
            throw new PortException(PortException.Code.NOT_FOUND, "Unknown run");
        }
        jobs.requireHeld(jobId, fence);
        long seq = events(runId).size() + 1L;
        events.add(new Event(runId, seq, employeeId, type, stage, Collections.unmodifiableMap(new HashMap<>(payload))));
        return seq;
    }

    public synchronized List<Event> events(UUID runId) {
        return events.stream().filter(event -> event.runId().equals(runId)).toList();
    }
}
