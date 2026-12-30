package ai.synforge.runner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class OutputLimiterTest {

    @Test
    void keepsOutputUpToTheLimitUnchanged() throws IOException {
        assertThat(limit(10, "")).isEqualTo(new OutputLimiter.Output("", false, 0));
        assertThat(limit(10, "abc")).isEqualTo(new OutputLimiter.Output("abc", false, 3));
        assertThat(limit(10, "0123456789")).isEqualTo(new OutputLimiter.Output("0123456789", false, 10));
    }

    @Test
    void keepsTheStartAndTheEndOfLongOutput() throws IOException {
        assertThat(limit(4, "0123456789"))
                .isEqualTo(new OutputLimiter.Output("01\n[... 6 bytes left out ...]\n89", true, 10));
        assertThat(limit(5, "0123456789").text()).isEqualTo("01\n[... 5 bytes left out ...]\n789");
    }

    @Test
    void readsLargeOutputToTheEnd() throws IOException {
        var output = limit(1000, "x".repeat(5_000_000) + "END");

        assertThat(output.totalBytes()).isEqualTo(5_000_003);
        assertThat(output.text()).endsWith("END").hasSizeLessThan(1100);
    }

    @Test
    void neverCutsACharacterInHalf() throws IOException {
        String text = "aé€😀".repeat(20);
        for (int max = 2; max < 60; max++) {
            assertThat(limit(max, text).text()).doesNotContain("\uFFFD");
        }
    }

    @Test
    void acceptsBytesThatAreNotText() throws IOException {
        var limiter = new OutputLimiter(4);
        byte[] bytes = new byte[50];
        java.util.Arrays.fill(bytes, (byte) 0x80);
        limiter.readAll(new ByteArrayInputStream(bytes));

        assertThat(limiter.output().truncated()).isTrue();
    }

    @Test
    void refusesALimitThatCannotKeepBothEnds() {
        assertThatIllegalArgumentException().isThrownBy(() -> new OutputLimiter(1));
    }

    private static OutputLimiter.Output limit(int max, String text) throws IOException {
        var limiter = new OutputLimiter(max);
        limiter.readAll(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)));
        return limiter.output();
    }
}
