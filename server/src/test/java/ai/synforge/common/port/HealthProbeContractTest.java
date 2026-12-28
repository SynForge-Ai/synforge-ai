package ai.synforge.common.port;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Contract tests for {@link HealthProbe}. Both the fake and real implementation extend this class. */
public abstract class HealthProbeContractTest {

    protected abstract HealthProbe probe();

    @Test
    void returnsValidCircuitStateAndNonNegativeCapacity() {
        HealthProbe.ExecutionHealth health = probe().check();
        assertThat(health.llmCircuitState()).isNotNull();
        assertThat(health.runnerCapacityUsed()).isGreaterThanOrEqualTo(0);
        assertThat(health.runnerCapacityTotal()).isGreaterThanOrEqualTo(health.runnerCapacityUsed());
    }
}
