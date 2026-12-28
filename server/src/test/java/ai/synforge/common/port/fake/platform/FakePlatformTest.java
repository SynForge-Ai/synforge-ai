package ai.synforge.common.port.fake.platform;

import static org.assertj.core.api.Assertions.assertThat;

import ai.synforge.common.port.*;
import ai.synforge.common.port.RunContextReader.Guidance;
import ai.synforge.common.port.RunContextReader.RunContext;
import ai.synforge.common.port.RunContextReader.Signals;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.zip.GZIPOutputStream;
import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream;
import org.junit.jupiter.api.Nested;

/** Runs the contract test of every platform port against its fake. */
class FakePlatformTest {

    private final FakeRunContextReader runs = new FakeRunContextReader();

    private final FakeJobClaims claims = new FakeJobClaims();

    private RunContext newRun() {
        RunContext run = SampleRuns.create();
        runs.put(run);
        return run;
    }

    @Nested
    class JobQueueFake extends JobQueueContractTest {
        private final MutableClock clock = new MutableClock();
        private final FakeJobQueue queue = new FakeJobQueue(clock);

        @Override
        protected JobQueue queue() {
            return queue;
        }

        @Override
        protected UUID workspace() {
            return UUID.randomUUID();
        }

        @Override
        protected Instant now() {
            return clock.instant();
        }

        @Override
        protected void expireLeases() {
            clock.now = clock.now.plusSeconds(61);
        }

        @Override
        protected void skipBackoff() {
        }

        @Override
        protected void stop(UUID workspaceId) {
            queue.stopWorkspace(workspaceId);
        }

        @Override
        protected void resume(UUID workspaceId) {
            queue.resumeWorkspace(workspaceId);
        }
    }

    @Nested
    class ActivityLogFake extends ActivityLogContractTest {
        private final FakeActivityLog log = new FakeActivityLog(runs, claims.queue);

        @Override
        protected JobClaims jobs() {
            return claims;
        }

        @Override
        protected ActivityLog log() {
            return log;
        }

        @Override
        protected UUID run() {
            return newRun().runId();
        }
    }

    @Nested
    class EventPublisherFake extends EventPublisherContractTest {
        private final FakeEventPublisher publisher = new FakeEventPublisher();

        @Override
        protected EventPublisher publisher() {
            return publisher;
        }

        @Override
        protected UUID workspace() {
            return UUID.randomUUID();
        }

        @Override
        protected List<Map<String, Object>> published(UUID workspaceId, ActivityType type) {
            return publisher.events().stream()
                    .filter(event -> event.workspaceId().equals(workspaceId) && event.type() == type)
                    .map(FakeEventPublisher.Event::payload)
                    .toList();
        }
    }

    @Nested
    class BudgetServiceFake extends BudgetServiceContractTest {
        private final FakeBudgetService budget = new FakeBudgetService();

        @Override
        protected BudgetService budget() {
            return budget;
        }

        @Override
        protected BudgetService.Scope scope(long runLimit, long employeeLimit, long workspaceLimit) {
            var scope = new BudgetService.Scope(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
            budget.setLimit(BudgetService.Level.RUN, scope.runId(), runLimit);
            budget.setLimit(BudgetService.Level.EMPLOYEE, scope.employeeId(), employeeLimit);
            budget.setLimit(BudgetService.Level.WORKSPACE, scope.workspaceId(), workspaceLimit);
            return scope;
        }
    }

    @Nested
    class TaskTransitionsFake extends TaskTransitionsContractTest {
        private final FakeTaskTransitions transitions = new FakeTaskTransitions(claims.queue);

        @Override
        protected JobClaims jobs() {
            return claims;
        }

        @Override
        protected TaskTransitions transitions() {
            return transitions;
        }

        @Override
        protected TaskRef task(TaskState state) {
            UUID id = UUID.randomUUID();
            transitions.add(id, state, 3);
            return new TaskRef(id, 3);
        }

        @Override
        protected TaskState stateOf(UUID taskId) {
            return transitions.state(taskId);
        }

        @Override
        protected Actor user() {
            return Actor.user(UUID.randomUUID());
        }
    }

    @Nested
    class RunContextReaderFake extends RunContextReaderContractTest {
        @Override
        protected RunContextReader reader() {
            return runs;
        }

        @Override
        protected UUID run() {
            return newRun().runId();
        }

        @Override
        protected void withdrawApproval(UUID runId) {
            runs.withdrawApproval(runId);
        }

        @Override
        protected void revokeGrants(UUID runId) {
            runs.put(SampleRuns.withGrants(runs.context(runId), List.of()));
        }

        @Override
        protected void cancel(UUID runId) {
            runs.setSignals(runId, new Signals(true, false, false, Set.of(), List.of()));
        }

        @Override
        protected void pauseTask(UUID runId) {
            runs.setSignals(runId, new Signals(false, true, false, Set.of(), List.of()));
        }

        @Override
        protected void stopWorkspace(UUID runId) {
            runs.setSignals(runId, new Signals(false, false, true, Set.of(), List.of()));
        }

        @Override
        protected void pauseEmployee(UUID runId, UUID employeeId) {
            runs.setSignals(runId, new Signals(false, false, false, Set.of(employeeId), List.of()));
        }

        @Override
        protected UUID addGuidance(UUID runId, String body) {
            List<Guidance> guidance = new ArrayList<>(runs.signals(runId).guidance());
            guidance.add(new Guidance(UUID.randomUUID(), body));
            runs.setSignals(runId, new Signals(false, false, false, Set.of(), guidance));
            return guidance.get(guidance.size() - 1).messageId();
        }
    }

    @Nested
    class PolicyEngineFake extends PolicyEngineContractTest {
        private final FakeBudgetService budget = new FakeBudgetService();
        private final FakePolicyEngine policy = new FakePolicyEngine(runs, budget);

        @Override
        protected PolicyEngine policy() {
            return policy;
        }

        @Override
        protected Subject subject() {
            RunContext run = newRun();
            policy.setRoleTools("software_engineer", 
                    Set.of("apply_patch", "run_command", "read_ci_logs", "ask_user", "report_done"));
            budget.setLimit(BudgetService.Level.RUN, run.runId(), run.contract().budgetCapMicro());
            return new Subject(run.runId(), run.participants().get(0).employeeId());
        }

        @Override
        protected void withdrawApproval(UUID runId) {
            runs.withdrawApproval(runId);
        }

        @Override
        protected void stopWorkspace(UUID runId) {
            runs.setSignals(runId, new Signals(false, false, true, Set.of(), List.of()));
        }

        @Override
        protected void pauseEmployee(Subject subject) {
            runs.setSignals(subject.runId(),
                    new Signals(false, false, false, Set.of(subject.employeeId()), List.of()));
        }

        @Override
        protected void cancel(UUID runId) {
            runs.setSignals(runId, new Signals(true, false, false, Set.of(), List.of()));
        }

        @Override
        protected void revokeGrants(Subject subject) {
            runs.put(SampleRuns.withGrants(runs.context(subject.runId()), List.of()));
        }

        @Override
        protected void limitCommandsTo(Subject subject, List<String> commands) {
            var grant = SampleRuns.grant(Capability.COMMAND_RUN, Map.of("allowedCommands", commands));
            runs.put(SampleRuns.withGrants(runs.context(subject.runId()), List.of(grant)));
        }

        @Override
        protected void limitWriteGrantTo(Subject subject, UUID grantRunId) {
            var grant = SampleRuns.grant(Capability.REPO_WRITE, Map.of("runId", grantRunId.toString()));
            runs.put(SampleRuns.withGrants(runs.context(subject.runId()), List.of(grant)));
        }
    }

    @Nested
    class RepositorySourceFake extends RepositorySourceContractTest {
        private final FakeRepositorySource source = new FakeRepositorySource();

        @Override
        protected RepositorySource source() {
            return source;
        }

        @Override
        protected Commit commit() throws Exception {
            byte[] content = "class App {}".getBytes(StandardCharsets.UTF_8);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (TarArchiveOutputStream tar = new TarArchiveOutputStream(new GZIPOutputStream(bytes))) {
                TarArchiveEntry entry = new TarArchiveEntry("src/App.java");
                entry.setSize(content.length);
                tar.putArchiveEntry(entry);
                tar.write(content);
                tar.closeArchiveEntry();
            }
            Commit commit = new Commit(UUID.randomUUID(), UUID.randomUUID(), "b".repeat(40));
            source.put(commit.workspaceId(), commit.projectId(), commit.sha(), bytes.toByteArray());
            return commit;
        }
    }

    @Nested
    class CommitServiceFake extends CommitServiceContractTest {
        private final FakeCommitService commits = new FakeCommitService(runs);

        @Override
        protected CommitService commits() {
            return commits;
        }

        @Override
        protected UUID run() {
            return newRun().runId();
        }
    }

    @Nested
    class CiLogReaderFake extends CiLogReaderContractTest {
        private final FakeCiLogReader reader = new FakeCiLogReader();

        @Override
        protected CiLogReader reader() {
            return reader;
        }

        @Override
        protected UUID runWithLog(String log) {
            UUID run = UUID.randomUUID();
            reader.put(run, log);
            return run;
        }

        @Override
        protected UUID runWithoutLog() {
            return UUID.randomUUID();
        }
    }

    @Nested
    class ApprovalRequestsFake extends ApprovalRequestsContractTest {
        private final FakeApprovalRequests approvals = new FakeApprovalRequests(runs);

        @Override
        protected ApprovalRequests approvals() {
            return approvals;
        }

        @Override
        protected Subject subject() {
            RunContext run = newRun();
            return new Subject(run.runId(), run.participants().get(0).employeeId());
        }

        @Override
        protected void decide(UUID approvalId, ApprovalRequests.Status status) {
            approvals.decide(approvalId, status);
        }
    }

    @Nested
    class TaskMessagesFake extends TaskMessagesContractTest {
        private final FakeTaskMessages messages = new FakeTaskMessages();

        @Override
        protected TaskMessages messages() {
            return messages;
        }

        @Override
        protected UUID task() {
            return UUID.randomUUID();
        }

        @Override
        protected UUID employee(UUID taskId) {
            return UUID.randomUUID();
        }

        @Override
        protected void reply(UUID taskId, UUID questionId, String answer) {
            messages.reply(questionId, answer);
        }

        @Override
        protected UUID addGuidance(UUID taskId) {
            return messages.addGuidance(taskId);
        }

        @Override
        protected boolean isConsumed(UUID messageId) {
            return messages.isConsumed(messageId);
        }
    }

    @Nested
    class InternalIdempotencyFake extends InternalIdempotencyContractTest {
        private final FakeInternalIdempotency idempotency = new FakeInternalIdempotency();

        @Override
        protected InternalIdempotency idempotency() {
            return idempotency;
        }
    }

    @Nested
    class AuditLogFake extends AuditLogContractTest {
        private final FakeAuditLog audit = new FakeAuditLog();

        @Override
        protected AuditLog audit() {
            return audit;
        }

        @Override
        protected UUID workspace() {
            return UUID.randomUUID();
        }

        @Override
        protected List<AuditLog.Entry> entries(UUID workspaceId) {
            return audit.entries().stream().filter(entry -> workspaceId.equals(entry.workspaceId())).toList();
        }
    }

    private static final class FakeJobClaims implements JobClaims {
        private final MutableClock clock = new MutableClock();
        private final FakeJobQueue queue = new FakeJobQueue(clock);

        @Override
        public JobQueue.Job claim() {
            queue.enqueue(JobQueue.Request.of(UUID.randomUUID(), new JobPayloads.TaskRun(UUID.randomUUID()), null));
            return queue.claim("a").orElseThrow();
        }

        @Override
        public JobQueue.Job takeOver(JobQueue.Job job) {
            clock.now = clock.now.plusSeconds(61);
            JobQueue.Job next = queue.claim("b").orElseThrow();
            assertThat(next.id()).isEqualTo(job.id());
            return next;
        }

        @Override
        public void complete(JobQueue.Job job) {
            assertThat(queue.complete(job.id(), job.fence())).isTrue();
        }
    }

    private static final class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-12-28T10:00:00Z");

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }
}
