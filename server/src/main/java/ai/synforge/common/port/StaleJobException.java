package ai.synforge.common.port;

import java.util.UUID;

/**
 * The caller no longer holds its job, because the job ended or another worker claimed it. Nothing was written.
 * The worker must stop: the other worker continues from the checkpoint.
 */
public class StaleJobException extends PortException {

    public StaleJobException(UUID jobId) {
        super(Code.INVALID_STATE, "Job " + jobId + " is no longer held by this worker");
    }
}
