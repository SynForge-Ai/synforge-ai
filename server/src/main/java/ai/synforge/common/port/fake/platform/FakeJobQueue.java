package ai.synforge.common.port.fake.platform;

import ai.synforge.common.port.JobQueue;
import ai.synforge.common.port.StaleJobException;
import com.github.f4b6a3.uuid.UuidCreator;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** In-memory {@link JobQueue}. Failed jobs are due again at once. */
public class FakeJobQueue implements JobQueue {

    private static final Duration LEASE = Duration.ofSeconds(60);

    private enum Status { QUEUED, RUNNING, DONE, DEAD }

    private static final class Entry {
        private final UUID id;
        private final Request request;
        private final Instant runAfter;
        private Status status = Status.QUEUED;
        private int attempts;
        private long fence;
        private Instant leaseExpiresAt;

        private Entry(UUID id, Request request, Instant runAfter) {
            this.id = id;
            this.request = request;
            this.runAfter = runAfter;
        }
    }

    private final Clock clock;
    private final Map<UUID, Entry> jobs = new LinkedHashMap<>();
    private final Set<UUID> stoppedWorkspaces = new HashSet<>();

    public FakeJobQueue(Clock clock) {
        this.clock = clock;
    }

    @Override
    public synchronized UUID enqueue(Request request) {
        if (request.dedupeKey() != null) {
            for (Entry job : jobs.values()) {
                if (request.dedupeKey().equals(job.request.dedupeKey())
                        && (job.status == Status.QUEUED || job.status == Status.RUNNING)) {
                    return job.id;
                }
            }
        }
        UUID id = UuidCreator.getTimeOrderedEpoch();
        jobs.put(id, new Entry(id, request, request.runAfter() == null ? clock.instant() : request.runAfter()));
        return id;
    }

    @Override
    public synchronized Optional<Job> claim(String workerId) {
        Instant now = clock.instant();
        jobs.values().stream()
                .filter(job -> job.status == Status.RUNNING && !job.leaseExpiresAt.isAfter(now))
                .forEach(FakeJobQueue::requeueOrGiveUp);
        return jobs.values().stream()
                .filter(job -> job.status == Status.QUEUED && !job.runAfter.isAfter(now))
                .filter(job -> !stoppedWorkspaces.contains(job.request.workspaceId()))
                .min(Comparator.<Entry>comparingInt(job -> -job.request.priority()).thenComparing(job -> job.runAfter))
                .map(job -> {
                    job.status = Status.RUNNING;
                    job.attempts++;
                    job.fence++;
                    job.leaseExpiresAt = now.plus(LEASE);
                    return new Job(job.id, job.request.workspaceId(), job.request.payload(), job.attempts, job.fence);
                });
    }

    @Override
    public synchronized boolean heartbeat(UUID jobId, long fence) {
        Entry job = held(jobId, fence);
        if (job == null) {
            return false;
        }
        job.leaseExpiresAt = clock.instant().plus(LEASE);
        return true;
    }

    @Override
    public synchronized boolean complete(UUID jobId, long fence) {
        Entry job = held(jobId, fence);
        if (job == null) {
            return false;
        }
        job.status = Status.DONE;
        return true;
    }

    @Override
    public synchronized boolean fail(UUID jobId, long fence, String error) {
        Entry job = held(jobId, fence);
        if (job == null) {
            return false;
        }
        requeueOrGiveUp(job);
        return true;
    }

    public synchronized void stopWorkspace(UUID workspaceId) {
        stoppedWorkspaces.add(workspaceId);
    }

    public synchronized void resumeWorkspace(UUID workspaceId) {
        stoppedWorkspaces.remove(workspaceId);
    }

    synchronized void requireHeld(UUID jobId, long fence) {
        if (held(jobId, fence) == null) {
            throw new StaleJobException(jobId);
        }
    }

    private Entry held(UUID jobId, long fence) {
        Entry job = jobs.get(jobId);
        boolean held = job != null && job.status == Status.RUNNING && job.fence == fence
                && job.leaseExpiresAt.isAfter(clock.instant());
        return held ? job : null;
    }

    private static void requeueOrGiveUp(Entry job) {
        job.status = job.attempts < job.request.payload().type().maxAttempts() ? Status.QUEUED : Status.DEAD;
    }
}
