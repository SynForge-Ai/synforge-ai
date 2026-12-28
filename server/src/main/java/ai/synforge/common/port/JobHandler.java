package ai.synforge.common.port;

/**
 * Handles one job type. Must be idempotent: leases expire and jobs run again.
 * The worker extends the lease during {@link #handle}, then completes the job, or fails it on an exception.
 */
public interface JobHandler {

    JobType type();

    void handle(JobQueue.Job job) throws Exception;
}
