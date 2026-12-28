package ai.synforge.common.port;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Leased job queue. {@code heartbeat}, {@code complete} and {@code fail} carry the fence of the claim and
 * return false, changing nothing, when that claim no longer holds the job.
 */
public interface JobQueue {

    /** Returns the job ID. If a queued or running job has the same dedupe key, returns that job's ID. */
    UUID enqueue(Request request);

    /** Claims the due job with the highest priority. Jobs of stopped workspaces are never claimed. */
    Optional<Job> claim(String workerId);

    /** Extends the lease. */
    boolean heartbeat(UUID jobId, long fence);

    boolean complete(UUID jobId, long fence);

    /** Queues the job again, or gives up once {@link JobType#maxAttempts()} is reached. */
    boolean fail(UUID jobId, long fence, String error);

    /**
     * @param workspaceId null for jobs that belong to no workspace
     * @param runAfter null to run as soon as possible
     * @param dedupeKey null to allow duplicates
     */
    record Request(UUID workspaceId, JobPayloads.Payload payload, int priority, Instant runAfter, String dedupeKey) {
        public Request {
            Objects.requireNonNull(payload, "payload");
        }

        public static Request of(UUID workspaceId, JobPayloads.Payload payload, String dedupeKey) {
            return new Request(workspaceId, payload, 0, null, dedupeKey);
        }
    }

    /** @param attempt 1 for the first claim */
    record Job(UUID id, UUID workspaceId, JobPayloads.Payload payload, int attempt, long fence) {
        public JobType type() {
            return payload.type();
        }
    }
}
