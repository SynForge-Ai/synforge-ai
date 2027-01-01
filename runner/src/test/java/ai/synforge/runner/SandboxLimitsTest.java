package ai.synforge.runner;

import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.util.unit.DataSize;

class SandboxLimitsTest {

    private static final DataSize SIZE = DataSize.ofMegabytes(64);
    private static final Duration TIME = Duration.ofMinutes(1);

    /** Docker reads 0 as "no limit". */
    @Test
    void refusesMissingOrZeroLimits() {
        refuses(() -> new SandboxLimits(0, SIZE, 1, SIZE, SIZE, SIZE, SIZE, SIZE, SIZE, 1, TIME, TIME));
        refuses(() -> new SandboxLimits(1, null, 1, SIZE, SIZE, SIZE, SIZE, SIZE, SIZE, 1, TIME, TIME));
        refuses(() -> new SandboxLimits(1, SIZE, 0, SIZE, SIZE, SIZE, SIZE, SIZE, SIZE, 1, TIME, TIME));
        refuses(() -> new SandboxLimits(1, SIZE, 1, DataSize.ofBytes(0), SIZE, SIZE, SIZE, SIZE, SIZE, 1, TIME, TIME));
        refuses(() -> new SandboxLimits(1, SIZE, 1, SIZE, SIZE, SIZE, SIZE, null, SIZE, 1, TIME, TIME));
        refuses(() -> new SandboxLimits(1, SIZE, 1, SIZE, SIZE, SIZE, SIZE, SIZE, null, 1, TIME, TIME));
        refuses(() -> new SandboxLimits(1, SIZE, 1, SIZE, SIZE, SIZE, SIZE, SIZE, SIZE, 0, TIME, TIME));
        refuses(() -> new SandboxLimits(1, SIZE, 1, SIZE, SIZE, SIZE, SIZE, SIZE, SIZE, 1, TIME, Duration.ZERO));
    }

    private static void refuses(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertThatIllegalArgumentException().isThrownBy(call);
    }
}
