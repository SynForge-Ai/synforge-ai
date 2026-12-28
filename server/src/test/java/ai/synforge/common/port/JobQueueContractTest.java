package ai.synforge.common.port;

import static org.assertj.core.api.Assertions.assertThat;

import ai.synforge.common.port.JobPayloads.ChecksRun;
import ai.synforge.common.port.JobPayloads.TaskRun;
import ai.synforge.common.port.JobQueue.Job;
import ai.synforge.common.port.JobQueue.Request;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Every {@link JobQueue} must pass this. The queue starts empty. */
public abstract class JobQueueContractTest {

    protected abstract JobQueue queue();

    /** An existing workspace. */
    protected abstract UUID workspace();

    protected abstract Instant now();

    /** Lets the lease of every running job run out. */
    protected abstract void expireLeases();

    /** Makes a failed job due, if the implementation waits between attempts. */
    protected abstract void skipBackoff();

    protected abstract void stop(UUID workspaceId);

    protected abstract void resume(UUID workspaceId);

    private final TaskRun payload = new TaskRun(UUID.randomUUID());

    @Test
    void claimsAJobOnce() {
        UUID workspace = workspace();
        UUID id = queue().enqueue(Request.of(workspace, payload, null));

        Job job = queue().claim("a").orElseThrow();

        assertThat(job.id()).isEqualTo(id);
        assertThat(job.workspaceId()).isEqualTo(workspace);
        assertThat(job.payload()).isEqualTo(payload);
        assertThat(job.attempt()).isEqualTo(1);
        assertThat(queue().claim("b")).isEmpty();
    }

    @Test
    void claimsTheHighestPriorityFirst() {
        queue().enqueue(new Request(workspace(), payload, 0, null, null));
        UUID urgent = queue().enqueue(new Request(workspace(), payload, 5, null, null));

        assertThat(queue().claim("a").orElseThrow().id()).isEqualTo(urgent);
    }

    @Test
    void waitsUntilAJobIsDue() {
        queue().enqueue(new Request(workspace(), payload, 0, now().plusSeconds(3600), null));

        assertThat(queue().claim("a")).isEmpty();
    }

    @Test
    void dedupesOnlyWhileTheJobIsOpen() {
        Request request = Request.of(workspace(), payload, "run-1");
        UUID id = queue().enqueue(request);
        assertThat(queue().enqueue(request)).isEqualTo(id);

        Job job = queue().claim("a").orElseThrow();
        assertThat(queue().enqueue(request)).isEqualTo(id);

        queue().complete(job.id(), job.fence());
        assertThat(queue().enqueue(request)).isNotEqualTo(id);
    }

    @Test
    void aStaleWorkerCannotChangeAJobClaimedByAnother() {
        queue().enqueue(Request.of(workspace(), payload, null));
        Job stale = queue().claim("a").orElseThrow();
        expireLeases();
        Job current = queue().claim("b").orElseThrow();

        assertThat(current.id()).isEqualTo(stale.id());
        assertThat(current.fence()).isGreaterThan(stale.fence());
        assertThat(queue().heartbeat(stale.id(), stale.fence())).isFalse();
        assertThat(queue().complete(stale.id(), stale.fence())).isFalse();
        assertThat(queue().fail(stale.id(), stale.fence(), "late")).isFalse();
        assertThat(queue().heartbeat(current.id(), current.fence())).isTrue();
        assertThat(queue().complete(current.id(), current.fence())).isTrue();
    }

    @Test
    void retriesAFailedJobUntilItsAttemptsRunOut() {
        queue().enqueue(Request.of(workspace(), new ChecksRun(UUID.randomUUID(), "abc"), null));

        for (int attempt = 1; attempt <= JobType.CHECKS_RUN.maxAttempts(); attempt++) {
            Job job = queue().claim("a").orElseThrow();
            assertThat(job.attempt()).isEqualTo(attempt);
            assertThat(queue().fail(job.id(), job.fence(), "boom")).isTrue();
            skipBackoff();
        }
        assertThat(queue().claim("a")).isEmpty();
    }

    @Test
    void doesNotClaimJobsOfAStoppedWorkspace() {
        UUID workspace = workspace();
        UUID id = queue().enqueue(Request.of(workspace, payload, null));
        stop(workspace);
        assertThat(queue().claim("a")).isEmpty();

        resume(workspace);
        assertThat(queue().claim("a").orElseThrow().id()).isEqualTo(id);
    }
}
