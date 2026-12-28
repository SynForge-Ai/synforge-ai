package ai.synforge.common.port.fake.execution;

import ai.synforge.common.port.HealthProbe;
import java.util.concurrent.atomic.AtomicReference;

public class FakeHealthProbe implements HealthProbe {

    private final AtomicReference<ExecutionHealth> state =
            new AtomicReference<>(new ExecutionHealth(CircuitState.CLOSED, true, 0, 4));

    public void setHealth(ExecutionHealth health) {
        state.set(health);
    }

    @Override
    public ExecutionHealth check() {
        return state.get();
    }
}
