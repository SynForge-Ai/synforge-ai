package ai.synforge.common.port.fake.platform;

import ai.synforge.common.port.BudgetService;
import ai.synforge.common.port.PortException;
import com.github.f4b6a3.uuid.UuidCreator;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** In-memory {@link BudgetService}. A scope without a limit is not capped. */
public class FakeBudgetService implements BudgetService {

    private static final class Account {
        private Long limit;
        private long spent;
        private long reserved;
    }

    private static final class Reservation {
        private final Scope scope;
        private final List<Account> accounts;
        private final long amount;
        private boolean open = true;

        private Reservation(Scope scope, List<Account> accounts, long amount) {
            this.scope = scope;
            this.accounts = accounts;
            this.amount = amount;
        }
    }

    private final Map<Level, Map<UUID, Account>> accounts = new HashMap<>();
    private final Map<UUID, Reservation> reservations = new HashMap<>();
    private final List<Usage> usage = new ArrayList<>();

    @Override
    public synchronized Decision reserve(Scope scope, long estimateMicro) {
        requireNotNegative(estimateMicro);
        Optional<LimitReached> limit = limitReached(scope, estimateMicro);
        if (limit.isPresent()) {
            return limit.get();
        }
        List<Account> charged = new ArrayList<>();
        for (Level level : Level.values()) {
            UUID id = idOf(scope, level);
            if (id != null) {
                charged.add(account(level, id));
            }
        }
        charged.forEach(account -> account.reserved += estimateMicro);
        UUID id = UuidCreator.getTimeOrderedEpoch();
        reservations.put(id, new Reservation(scope, charged, estimateMicro));
        return new Reserved(id, estimateMicro);
    }

    @Override
    public synchronized void settle(Scope scope, UUID reservationId, long actualMicro, Usage used) {
        requireNotNegative(actualMicro);
        if (close(scope, reservationId, actualMicro)) {
            usage.add(used);
        }
    }

    @Override
    public synchronized void release(Scope scope, UUID reservationId) {
        close(scope, reservationId, 0);
    }

    /** @param id the run, employee or workspace ID */
    public synchronized void setLimit(Level level, UUID id, long limitMicro) {
        account(level, id).limit = limitMicro;
    }

    public synchronized long spent(Level level, UUID id) {
        return account(level, id).spent;
    }

    public synchronized List<Usage> usage() {
        return List.copyOf(usage);
    }

    synchronized Optional<LimitReached> limitReached(Scope scope, long estimateMicro) {
        for (Level level : Level.values()) {
            UUID id = idOf(scope, level);
            Account account = id == null ? null : account(level, id);
            if (account != null && account.limit != null
                    && account.spent + account.reserved + estimateMicro > account.limit) {
                return Optional.of(new LimitReached(level, account.spent, account.limit));
            }
        }
        return Optional.empty();
    }

    private boolean close(Scope scope, UUID reservationId, long actualMicro) {
        Reservation reservation = reservations.get(reservationId);
        if (reservation == null || !reservation.scope.workspaceId().equals(scope.workspaceId())
                || !Objects.equals(reservation.scope.runId(), scope.runId())) {
            throw new PortException(PortException.Code.NOT_FOUND, "Unknown reservation");
        }
        if (!reservation.open) {
            return false;
        }
        reservation.open = false;
        for (Account account : reservation.accounts) {
            account.reserved -= reservation.amount;
            account.spent += actualMicro;
        }
        return true;
    }

    private Account account(Level level, UUID id) {
        return accounts.computeIfAbsent(level, key -> new HashMap<>()).computeIfAbsent(id, key -> new Account());
    }

    private static UUID idOf(Scope scope, Level level) {
        return switch (level) {
            case RUN -> scope.runId();
            case EMPLOYEE -> scope.employeeId();
            case WORKSPACE -> scope.workspaceId();
        };
    }

    private static void requireNotNegative(long micro) {
        if (micro < 0) {
            throw new IllegalArgumentException("Amounts cannot be negative");
        }
    }
}
