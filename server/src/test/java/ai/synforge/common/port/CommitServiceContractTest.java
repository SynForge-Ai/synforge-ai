package ai.synforge.common.port;

import static ai.synforge.common.port.PortAssertions.assertRefused;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Every {@link CommitService} must pass this. */
public abstract class CommitServiceContractTest {

    protected abstract CommitService commits();

    /** A new run whose base commit does not contain {@code a.txt} or {@code b.txt}. */
    protected abstract UUID run();

    private static String addFile(String name) {
        return """
                diff --git a/%1$s b/%1$s
                new file mode 100644
                --- /dev/null
                +++ b/%1$s
                @@ -0,0 +1 @@
                +hello
                """.formatted(name);
    }

    @Test
    void returnsANewShaPerCommitAndRepeatsTheLastOne() {
        UUID run = run();

        String first = commits().commit(run, addFile("a.txt"), "Add a");
        assertThat(first).matches("[0-9a-f]{40}");
        assertThat(commits().commit(run, addFile("a.txt"), "Add a")).isEqualTo(first);
        assertThat(commits().commit(run, addFile("b.txt"), "Add b")).isNotEqualTo(first);
    }

    @Test
    void refusesAnEmptyOrInvalidPatchAndAnUnknownRun() {
        UUID run = run();
        assertRefused(PortException.Code.INVALID_STATE, () -> commits().commit(run, "", "Empty"));
        assertRefused(PortException.Code.INVALID_STATE, () -> commits().commit(run, "not a diff", "Broken"));
        assertRefused(PortException.Code.NOT_FOUND,
                () -> commits().commit(UUID.randomUUID(), addFile("a.txt"), "Add a"));
    }
}
