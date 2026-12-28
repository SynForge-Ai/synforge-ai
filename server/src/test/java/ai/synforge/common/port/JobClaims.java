package ai.synforge.common.port;

import ai.synforge.common.port.JobQueue.Job;

/** Jobs for the contract tests of ports that check the fence. */
public interface JobClaims {

    /** Queues a job and claims it. */
    Job claim();

    /** Lets the lease run out and has another worker claim the same job. */
    Job takeOver(Job job);

    void complete(Job job);
}
