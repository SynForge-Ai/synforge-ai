package ai.synforge.common.port;

import static ai.synforge.common.port.PortAssertions.assertRefused;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Contract tests for {@link PassportService}. Both the fake and real implementation extend this class. */
public abstract class PassportServiceContractTest {

    protected abstract PassportService passports();

    protected abstract UUID seedIssuedPassport(UUID taskId, boolean includeUnverifiedItem);

    @Test
    void returnsEmptyWhenTaskHasNoPassport() {
        assertThat(passports().current(UUID.randomUUID())).isEmpty();
        assertThat(passports().unverifiedItems(UUID.randomUUID())).isEmpty();
    }

    @Test
    void listsUnverifiedItemsFromCurrentPassport() {
        UUID taskId = UUID.randomUUID();
        seedIssuedPassport(taskId, true);

        assertThat(passports().unverifiedItems(taskId))
                .isNotEmpty()
                .allMatch(i -> i.label() == PassportService.Label.NOT_VERIFIED && i.reason() != null);
    }

    @Test
    void sealsOnceAndIsIdempotentForSameApproval() {
        UUID taskId = UUID.randomUUID();
        seedIssuedPassport(taskId, true);
        UUID approvalId = UUID.randomUUID();

        PassportService.PassportSnapshot sealed = passports().seal(taskId, approvalId);
        assertThat(sealed.status()).isEqualTo(PassportService.Status.SEALED);
        assertThat(sealed.decisionApprovalId()).isEqualTo(approvalId);
        assertThat(sealed.sealedAt()).isNotNull();

        PassportService.PassportSnapshot repeated = passports().seal(taskId, approvalId);
        assertThat(repeated).isEqualTo(sealed);

        assertRefused(
                PortException.Code.INVALID_STATE,
                () -> passports().seal(taskId, UUID.randomUUID()));
    }

    @Test
    void refusesToSealMissingPassport() {
        assertRefused(
                PortException.Code.NOT_FOUND,
                () -> passports().seal(UUID.randomUUID(), UUID.randomUUID()));
    }
}
