package ai.synforge.common.port;

import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;

public final class PortAssertions {

    private PortAssertions() {
    }

    public static void assertRefused(PortException.Code code, ThrowingCallable call) {
        assertThatExceptionOfType(PortException.class).isThrownBy(call)
                .satisfies(e -> org.assertj.core.api.Assertions.assertThat(e.code()).isEqualTo(code));
    }
}
