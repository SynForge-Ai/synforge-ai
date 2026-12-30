package ai.synforge.common.port;

import static ai.synforge.common.port.PortAssertions.assertRefused;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Contract tests for {@link CollaborationService}. Both the fake and real implementation extend this class. */
public abstract class CollaborationServiceContractTest {

    protected abstract CollaborationService collaboration();

    protected abstract UUID seedOpenFinding(UUID taskId, UUID runId);

    protected abstract void seedActiveStep(UUID workspaceId, CollaborationService.ActiveStep step);

    @Test
    void emptyTaskHasNoParticipantsOrHandoffs() {
        CollaborationService.Collaboration c = collaboration().read(UUID.randomUUID());
        assertThat(c.participants()).isEmpty();
        assertThat(c.handoffs()).isEmpty();
    }

    @Test
    void returnsActiveStepsScopedToWorkspace() {
        UUID wsA = UUID.randomUUID();
        UUID wsB = UUID.randomUUID();
        CollaborationService.ActiveStep step = new CollaborationService.ActiveStep(
                UUID.randomUUID(), UUID.randomUUID(), 1, Stage.CODE, "Editing file", Instant.now());
        seedActiveStep(wsA, step);

        assertThat(collaboration().activeSteps(wsA)).containsExactly(step);
        assertThat(collaboration().activeSteps(wsB)).isEmpty();
    }

    @Test
    void onlyUserMayResolveFindingAndOnlyOnce() {
        UUID taskId = UUID.randomUUID();
        UUID runId = UUID.randomUUID();
        UUID findingId = seedOpenFinding(taskId, runId);

        assertRefused(
                PortException.Code.FORBIDDEN,
                () -> collaboration().resolveFinding(
                        findingId,
                        CollaborationService.Resolution.ACCEPTED_RISK,
                        Actor.employee(UUID.randomUUID()),
                        "trying to accept own risk"));

        CollaborationService.Finding resolved = collaboration().resolveFinding(
                findingId,
                CollaborationService.Resolution.ACCEPTED_RISK,
                Actor.user(UUID.randomUUID()),
                "Reviewed and accepted");
        assertThat(resolved.status()).isEqualTo(CollaborationService.FindingStatus.ACCEPTED_RISK);

        assertRefused(
                PortException.Code.INVALID_STATE,
                () -> collaboration().resolveFinding(
                        findingId,
                        CollaborationService.Resolution.RETRY,
                        Actor.user(UUID.randomUUID()),
                        "already resolved"));
    }

    @Test
    void rejectsUnknownFinding() {
        assertRefused(
                PortException.Code.NOT_FOUND,
                () -> collaboration().resolveFinding(
                        UUID.randomUUID(),
                        CollaborationService.Resolution.RETRY,
                        Actor.user(UUID.randomUUID()),
                        "missing"));
    }
}
