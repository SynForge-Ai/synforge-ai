package ai.synforge.common.port;

import static ai.synforge.common.port.PortAssertions.assertRefused;
import static org.assertj.core.api.Assertions.assertThat;

import ai.synforge.common.port.RunContextReader.Criterion;
import ai.synforge.common.port.RunContextReader.RunContext;
import ai.synforge.common.port.RunContextReader.Signals;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Every {@link RunContextReader} must pass this. */
public abstract class RunContextReaderContractTest {

    protected abstract RunContextReader reader();

    /** A new run with an approved contract, at least one participant with a grant, and no signals. */
    protected abstract UUID run();

    /** Makes the run's contract no longer the approved one. */
    protected abstract void withdrawApproval(UUID runId);

    protected abstract void revokeGrants(UUID runId);

    protected abstract void cancel(UUID runId);

    protected abstract void pauseTask(UUID runId);

    protected abstract void stopWorkspace(UUID runId);

    protected abstract void pauseEmployee(UUID runId, UUID employeeId);

    /** Adds unread guidance and returns its message ID. */
    protected abstract UUID addGuidance(UUID runId, String body);

    @Test
    void readsTheApprovedContractAndParticipants() {
        UUID runId = run();

        RunContext run = reader().context(runId);

        assertThat(run.runId()).isEqualTo(runId);
        assertThat(run.workspaceId()).isNotNull();
        assertThat(run.taskId()).isNotNull();
        assertThat(run.project().id()).isNotNull();
        assertThat(run.contract().contentHash()).isNotBlank();
        assertThat(run.contract().baseCommitSha()).isNotBlank();
        assertThat(run.contract().approvedBy()).isNotNull();
        assertThat(run.contract().criteria()).isNotEmpty().extracting(Criterion::position).isSorted();
        assertThat(run.participants()).isNotEmpty().allSatisfy(p -> assertThat(p.employeeId()).isNotNull());
        assertThat(run.participants().get(0).grants()).isNotEmpty();
    }

    @Test
    void refusesARunWithoutAnApprovedContract() {
        UUID runId = run();
        withdrawApproval(runId);

        assertRefused(PortException.Code.CONTRACT_NOT_APPROVED, () -> reader().context(runId));
    }

    @Test
    void seesARevokedGrantAtOnce() {
        UUID runId = run();
        reader().context(runId);
        revokeGrants(runId);

        assertThat(reader().context(runId).participants()).allSatisfy(p -> assertThat(p.grants()).isEmpty());
    }

    @Test
    void reportsEverySignalSeparately() {
        UUID cancelled = run();
        cancel(cancelled);
        UUID paused = run();
        pauseTask(paused);
        UUID stopped = run();
        stopWorkspace(stopped);
        UUID withPausedEmployee = run();
        UUID employee = reader().context(withPausedEmployee).participants().get(0).employeeId();
        pauseEmployee(withPausedEmployee, employee);

        assertFlags(run(), false, false, false);
        assertFlags(cancelled, true, false, false);
        assertFlags(paused, false, true, false);
        assertThat(reader().signals(stopped).workspaceStopped()).isTrue();
        assertThat(reader().signals(withPausedEmployee).pausedEmployees()).containsExactly(employee);
    }

    private void assertFlags(UUID runId, boolean cancelled, boolean paused, boolean stopped) {
        Signals signals = reader().signals(runId);
        assertThat(signals.cancelled()).isEqualTo(cancelled);
        assertThat(signals.paused()).isEqualTo(paused);
        assertThat(signals.workspaceStopped()).isEqualTo(stopped);
        assertThat(signals.pausedEmployees()).isEmpty();
    }

    @Test
    void returnsUnreadGuidanceOldestFirst() {
        UUID runId = run();
        UUID first = addGuidance(runId, "Keep the API unchanged");
        UUID second = addGuidance(runId, "Add a test");

        assertThat(reader().signals(runId).guidance()).containsExactly(
                new RunContextReader.Guidance(first, "Keep the API unchanged"),
                new RunContextReader.Guidance(second, "Add a test"));
    }

    @Test
    void refusesAnUnknownRun() {
        assertRefused(PortException.Code.NOT_FOUND, () -> reader().context(UUID.randomUUID()));
        assertRefused(PortException.Code.NOT_FOUND, () -> reader().signals(UUID.randomUUID()));
    }
}
