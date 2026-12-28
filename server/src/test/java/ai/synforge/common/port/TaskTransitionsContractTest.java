package ai.synforge.common.port;

import static ai.synforge.common.port.PortAssertions.assertRefused;
import static ai.synforge.common.port.TaskState.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import ai.synforge.common.port.JobQueue.Job;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Every {@link TaskTransitions} must pass this. */
public abstract class TaskTransitionsContractTest {

    public record TaskRef(UUID id, int version) {
    }

    protected abstract TaskTransitions transitions();

    /** A new task in the given state. */
    protected abstract TaskRef task(TaskState state);

    protected abstract TaskState stateOf(UUID taskId);

    /** The state diagram of Reference section 8. */
    private static final Map<TaskState, Set<TaskState>> ALLOWED = new EnumMap<>(TaskState.class);

    static {
        allow(DRAFT, CONTRACT_PENDING);
        allow(CONTRACT_PENDING, APPROVED, DRAFT);
        allow(APPROVED, QUEUED);
        allow(QUEUED, RUNNING, PAUSED);
        allow(RUNNING, PAUSED, NEEDS_INPUT, READY_FOR_REVIEW, FAILED);
        allow(PAUSED, QUEUED);
        allow(NEEDS_INPUT, QUEUED);
        allow(READY_FOR_REVIEW, APPROVED_RESULT, CHANGES_REQUESTED, REJECTED);
        allow(CHANGES_REQUESTED, QUEUED, CONTRACT_PENDING);
        allow(APPROVED_RESULT, PR_CREATED, QUEUED);
        allow(PR_CREATED, REJECTED, MERGED);
        allow(FAILED, QUEUED);
        // cancelled is reachable from every non-terminal state
        ALLOWED.values().forEach(targets -> targets.add(CANCELLED));
        Set.of(MERGED, REJECTED, CANCELLED).forEach(end -> ALLOWED.put(end, EnumSet.noneOf(TaskState.class)));
    }

    private static void allow(TaskState from, TaskState... to) {
        EnumSet<TaskState> targets = EnumSet.noneOf(TaskState.class);
        targets.addAll(Arrays.asList(to));
        ALLOWED.put(from, targets);
    }

    @ParameterizedTest
    @EnumSource(TaskState.class)
    void allowsOnlyTheDocumentedMoves(TaskState from) {
        Actor user = user();
        for (TaskState to : TaskState.values()) {
            TaskRef task = task(from);
            if (ALLOWED.get(from).contains(to)) {
                assertThat(transitions().transition(task.id(), task.version(), to, user, null))
                        .isGreaterThan(task.version());
                assertThat(stateOf(task.id())).isEqualTo(to);
            } else {
                assertRefused(PortException.Code.INVALID_STATE,
                        () -> transitions().transition(task.id(), task.version(), to, user, null));
                assertThat(stateOf(task.id())).isEqualTo(from);
            }
        }
    }

    /** An existing user. */
    protected abstract Actor user();

    @Test
    void refusesAnOldVersion() {
        TaskRef task = task(QUEUED);
        int version = transitions().transition(task.id(), task.version(), RUNNING, Actor.SYSTEM, "claimed");

        assertRefused(PortException.Code.VERSION_CONFLICT,
                () -> transitions().transition(task.id(), task.version(), PAUSED, Actor.SYSTEM, null));
        assertThat(transitions().transition(task.id(), version, PAUSED, Actor.SYSTEM, null)).isGreaterThan(version);
    }

    protected abstract JobClaims jobs();

    @Test
    void aWorkerMovesATaskOnlyWhileItHoldsTheJob() {
        TaskRef task = task(QUEUED);
        Job stale = jobs().claim();
        Job current = jobs().takeOver(stale);

        assertThatExceptionOfType(StaleJobException.class).isThrownBy(() -> move(task, RUNNING, stale));
        assertThat(stateOf(task.id())).isEqualTo(QUEUED);

        assertThat(move(task, RUNNING, current)).isGreaterThan(task.version());
        assertThat(stateOf(task.id())).isEqualTo(RUNNING);

        jobs().complete(current);
        assertThatExceptionOfType(StaleJobException.class).isThrownBy(() -> move(task(QUEUED), RUNNING, current));
    }

    @Test
    void aWorkerFollowsTheSameRulesAsAUser() {
        TaskRef task = task(QUEUED);
        Job job = jobs().claim();

        assertRefused(PortException.Code.INVALID_STATE, () -> move(task, MERGED, job));
        assertRefused(PortException.Code.VERSION_CONFLICT,
                () -> move(new TaskRef(task.id(), task.version() + 1), RUNNING, job));
        assertRefused(PortException.Code.FORBIDDEN, () -> transitions().transition(task.id(), task.version(),
                RUNNING, Actor.employee(UUID.randomUUID()), null, job.id(), job.fence()));
        assertThat(stateOf(task.id())).isEqualTo(QUEUED);
    }

    private int move(TaskRef task, TaskState to, Job job) {
        return transitions().transition(task.id(), task.version(), to, Actor.SYSTEM, null, job.id(), job.fence());
    }

    @Test
    void refusesAnEmployee() {
        TaskRef task = task(READY_FOR_REVIEW);

        assertRefused(PortException.Code.FORBIDDEN, () -> transitions()
                .transition(task.id(), task.version(), APPROVED_RESULT, Actor.employee(UUID.randomUUID()), null));
        assertThat(stateOf(task.id())).isEqualTo(READY_FOR_REVIEW);
    }

    @Test
    void refusesAnUnknownTask() {
        assertRefused(PortException.Code.NOT_FOUND,
                () -> transitions().transition(UUID.randomUUID(), 0, QUEUED, Actor.SYSTEM, null));
    }
}
