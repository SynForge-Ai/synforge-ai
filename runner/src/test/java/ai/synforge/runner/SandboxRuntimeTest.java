package ai.synforge.runner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.env.MockEnvironment;

class SandboxRuntimeTest {

    private final MockEnvironment local = new MockEnvironment();
    private final MockEnvironment production = new MockEnvironment();

    SandboxRuntimeTest() {
        local.setActiveProfiles("local");
        production.setActiveProfiles("production");
    }

    @Test
    void acceptsGvisorEverywhereAndRuncOnlyLocally() {
        assertThat(new SandboxRuntime("runsc", production).name()).isEqualTo("runsc");
        assertThat(new SandboxRuntime("runc", local).name()).isEqualTo("runc");
    }

    @ParameterizedTest
    @ValueSource(strings = {"runc", "", "RUNSC"})
    void stopsStartupWithoutIsolation(String runtime) {
        assertThatIllegalStateException().isThrownBy(() -> new SandboxRuntime(runtime, production));
        assertThatIllegalStateException().isThrownBy(() -> new SandboxRuntime(runtime, new MockEnvironment()));
    }

    @Test
    void refusesUnknownRuntimesLocally() {
        assertThatIllegalStateException().isThrownBy(() -> new SandboxRuntime("other", local));
    }
}
