package ai.synforge.common.port;

import static ai.synforge.common.port.PortAssertions.assertRefused;
import static org.assertj.core.api.Assertions.assertThat;

import ai.synforge.common.port.BudgetService.Level;
import ai.synforge.common.port.BudgetService.LimitReached;
import ai.synforge.common.port.BudgetService.Reserved;
import ai.synforge.common.port.BudgetService.Scope;
import ai.synforge.common.port.BudgetService.Usage;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Every {@link BudgetService} must pass this. */
public abstract class BudgetServiceContractTest {

    protected abstract BudgetService budget();

    /** A new run scope with nothing spent and the given limits. */
    protected abstract Scope scope(long runLimit, long employeeLimit, long workspaceLimit);

    private final Usage usage = new Usage("fake", null, 100, 20, 0);

    private UUID reserve(Scope scope, long amount) {
        BudgetService.Decision decision = budget().reserve(scope, amount);
        assertThat(decision).isInstanceOf(Reserved.class);
        return ((Reserved) decision).reservationId();
    }

    @ParameterizedTest
    @EnumSource(Level.class)
    void enforcesEveryLimitAndNamesIt(Level level) {
        Scope scope = scope(
                level == Level.RUN ? 100 : 1000,
                level == Level.EMPLOYEE ? 100 : 1000,
                level == Level.WORKSPACE ? 100 : 1000);

        assertThat(budget().reserve(scope, 101)).isEqualTo(new LimitReached(level, 0, 100));
        assertThat(budget().reserve(scope, 100)).isInstanceOf(Reserved.class);
    }

    @Test
    void countsOpenReservations() {
        Scope scope = scope(100, 100, 100);
        reserve(scope, 60);

        assertThat(budget().reserve(scope, 41)).isInstanceOf(LimitReached.class);
        assertThat(budget().reserve(scope, 40)).isInstanceOf(Reserved.class);
    }

    @Test
    void settlingChargesTheActualCostOnce() {
        Scope scope = scope(100, 100, 100);
        UUID reservation = reserve(scope, 80);

        budget().settle(reservation, 30, usage);
        budget().settle(reservation, 30, usage);
        budget().release(reservation);

        assertThat(budget().reserve(scope, 71)).isEqualTo(new LimitReached(Level.RUN, 30, 100));
        assertThat(budget().reserve(scope, 70)).isInstanceOf(Reserved.class);
    }

    @Test
    void recordsACostAboveTheEstimate() {
        Scope scope = scope(100, 100, 100);
        UUID reservation = reserve(scope, 80);

        budget().settle(reservation, 120, usage);

        assertThat(budget().reserve(scope, 1)).isEqualTo(new LimitReached(Level.RUN, 120, 100));
    }

    @Test
    void releasingFreesTheReservation() {
        Scope scope = scope(100, 100, 100);
        UUID reservation = reserve(scope, 100);

        budget().release(reservation);
        budget().release(reservation);

        assertThat(budget().reserve(scope, 100)).isInstanceOf(Reserved.class);
    }

    @Test
    void acceptsAScopeWithoutEmployeeAndRun() {
        Scope draft = new Scope(scope(100, 100, 100).workspaceId(), null, null);

        assertThat(budget().reserve(draft, 101)).isEqualTo(new LimitReached(Level.WORKSPACE, 0, 100));
        assertThat(budget().reserve(draft, 100)).isInstanceOf(Reserved.class);
    }

    @Test
    void refusesAnUnknownReservation() {
        assertRefused(PortException.Code.NOT_FOUND, () -> budget().settle(UUID.randomUUID(), 1, usage));
        assertRefused(PortException.Code.NOT_FOUND, () -> budget().release(UUID.randomUUID()));
    }
}
