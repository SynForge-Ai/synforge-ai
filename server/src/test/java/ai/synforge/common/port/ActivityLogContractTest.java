package ai.synforge.common.port;

import static ai.synforge.common.port.PortAssertions.assertRefused;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import ai.synforge.common.port.JobQueue.Job;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.LongStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Every {@link ActivityLog} must pass this. */
public abstract class ActivityLogContractTest {

    protected abstract ActivityLog log();

    /** A new run without events. */
    protected abstract UUID run();

    protected abstract JobClaims jobs();

    private Job job;

    @BeforeEach
    void claimJob() {
        job = jobs().claim();
    }

    private long append(UUID runId) {
        return append(runId, job.id(), job.fence());
    }

    private long append(UUID runId, UUID jobId, long fence) {
        return log().append(
                runId, null, ActivityType.STAGE_CHANGED, Stage.CODE, Map.of("status", "active"), jobId, fence);
    }

    @Test
    void refusesAStaleWorkerWithoutUsingANumber() {
        UUID run = run();
        append(run);
        Job current = jobs().takeOver(job);

        assertThatExceptionOfType(StaleJobException.class).isThrownBy(() -> append(run));
        assertThat(append(run, current.id(), current.fence())).isEqualTo(2);
    }

    @Test
    void refusesACompletedOrUnknownJob() {
        UUID run = run();
        jobs().complete(job);

        assertThatExceptionOfType(StaleJobException.class).isThrownBy(() -> append(run));
        assertThatExceptionOfType(StaleJobException.class).isThrownBy(() -> append(run, UUID.randomUUID(), 1));
    }

    @Test
    void numbersTheEventsOfEachRunFromOne() {
        UUID first = run();
        UUID second = run();

        assertThat(append(first)).isEqualTo(1);
        assertThat(append(first)).isEqualTo(2);
        assertThat(append(second)).isEqualTo(1);
    }

    @Test
    void neverRepeatsOrSkipsANumberUnderConcurrentWrites() throws Exception {
        UUID run = run();
        List<Future<Long>> results = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(8)) {
            for (int i = 0; i < 40; i++) {
                results.add(pool.submit(() -> append(run)));
            }
        }
        List<Long> seqs = new ArrayList<>();
        for (Future<Long> result : results) {
            seqs.add(result.get());
        }
        assertThat(seqs).containsExactlyInAnyOrderElementsOf(LongStream.rangeClosed(1, 40).boxed().toList());
    }

    @Test
    void refusesAnUnknownRun() {
        assertRefused(PortException.Code.NOT_FOUND, () -> append(UUID.randomUUID()));
    }
}
