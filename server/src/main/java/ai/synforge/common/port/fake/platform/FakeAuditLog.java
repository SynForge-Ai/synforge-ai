package ai.synforge.common.port.fake.platform;

import ai.synforge.common.port.AuditLog;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** In-memory {@link AuditLog}. */
public class FakeAuditLog implements AuditLog {

    private final List<Entry> entries = new CopyOnWriteArrayList<>();

    @Override
    public void record(Entry entry) {
        entries.add(entry);
    }

    public List<Entry> entries() {
        return List.copyOf(entries);
    }
}
