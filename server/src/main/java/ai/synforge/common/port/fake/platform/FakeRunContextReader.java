package ai.synforge.common.port.fake.platform;

import ai.synforge.common.port.PortException;
import ai.synforge.common.port.RunContextReader;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** In-memory {@link RunContextReader}. Add a run with {@link #put}, then change it to simulate the user. */
public class FakeRunContextReader implements RunContextReader {

    private static final Signals NONE = new Signals(false, false, false, Set.of(), List.of());

    private final Map<UUID, RunContext> runs = new HashMap<>();
    private final Map<UUID, Signals> signals = new HashMap<>();
    private final Set<UUID> unapproved = new HashSet<>();

    @Override
    public synchronized RunContext context(UUID runId) {
        RunContext run = find(runId);
        if (unapproved.contains(runId)) {
            throw new PortException(PortException.Code.CONTRACT_NOT_APPROVED, "The contract is not approved");
        }
        return run;
    }

    @Override
    public synchronized Signals signals(UUID runId) {
        find(runId);
        return signals.getOrDefault(runId, NONE);
    }

    /** Adds the run or replaces its context, for example with fewer grants. */
    public synchronized void put(RunContext context) {
        runs.put(context.runId(), context);
    }

    public synchronized void setSignals(UUID runId, Signals current) {
        find(runId);
        signals.put(runId, current);
    }

    /** As if the approved contract was superseded. */
    public synchronized void withdrawApproval(UUID runId) {
        find(runId);
        unapproved.add(runId);
    }

    synchronized boolean exists(UUID runId) {
        return runs.containsKey(runId);
    }

    /** The run's data, whether its contract is approved or not. */
    synchronized RunContext find(UUID runId) {
        RunContext run = runs.get(runId);
        if (run == null) {
            throw new PortException(PortException.Code.NOT_FOUND, "Unknown run");
        }
        return run;
    }
}
