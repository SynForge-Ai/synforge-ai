package ai.synforge.runner;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

/**
 * Limits of one sandbox. The writable folders are in memory, so they count towards {@code memory} too.
 *
 * @param maxDiff a larger diff is refused, not cut
 * @param maxUpload size of the archive; unpacked, it must fit in {@code workspace}
 * @param maxSandboxes on this machine, so that together they cannot use up its memory
 * @param maxLifetime a sandbox removes itself after this time, even if the runner has crashed
 */
@ConfigurationProperties("synforge.sandbox")
record SandboxLimits(
        double cpus,
        DataSize memory,
        int pids,
        DataSize workspace,
        DataSize home,
        DataSize tmp,
        DataSize maxOutput,
        DataSize maxDiff,
        DataSize maxUpload,
        int maxSandboxes,
        Duration maxTimeout,
        Duration maxLifetime) {

    SandboxLimits {
        if (!(cpus > 0) || pids < 1 || !positive(memory) || !positive(workspace) || !positive(home)
                || !positive(tmp) || !positive(maxOutput) || maxOutput.toBytes() > Integer.MAX_VALUE
                || !positive(maxDiff) || maxDiff.toBytes() >= Integer.MAX_VALUE
                || !positive(maxUpload) || maxSandboxes < 1
                || !positive(maxTimeout) || !positive(maxLifetime)) {
            // Docker reads 0 as "no limit", so a missing value must stop startup.
            throw new IllegalArgumentException("Every synforge.sandbox limit must be set and above 0");
        }
    }

    private static boolean positive(DataSize size) {
        return size != null && size.toBytes() > 0;
    }

    private static boolean positive(Duration duration) {
        return duration != null && duration.toSeconds() > 0;
    }
}
