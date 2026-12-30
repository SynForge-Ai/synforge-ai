package ai.synforge.common.port;

import static org.assertj.core.api.Assertions.assertThat;

import ai.synforge.common.port.CiLogReader.CiLog;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Every {@link CiLogReader} must pass this. */
public abstract class CiLogReaderContractTest {

    protected abstract CiLogReader reader();

    protected abstract UUID runWithLog(String log);

    protected abstract UUID runWithoutLog();

    @Test
    void returnsAShortLogWhole() {
        assertThat(reader().read(runWithLog("build failed"), 100)).contains(new CiLog("build failed", false));
        assertThat(reader().read(runWithoutLog(), 100)).isEmpty();
    }

    @Test
    void keepsTheEndOfALongLog() {
        assertThat(reader().read(runWithLog("x".repeat(500) + "the error"), 9)).contains(new CiLog("the error", true));
    }

    @Test
    void redactsSecretsEvenWhenTheCutSplitsThem() {
        String token = "ghp_" + "a1".repeat(18);
        UUID run = runWithLog("token " + token + " end");

        for (int maxChars = 1; maxChars <= 60; maxChars++) {
            assertThat(reader().read(run, maxChars).orElseThrow().text()).doesNotContain("a1");
        }
    }
}
