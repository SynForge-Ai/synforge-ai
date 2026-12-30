package ai.synforge.common.port.fake.platform;

import ai.synforge.common.port.Capability;
import ai.synforge.common.port.RunContextReader.ApprovedContract;
import ai.synforge.common.port.RunContextReader.Criterion;
import ai.synforge.common.port.RunContextReader.Grant;
import ai.synforge.common.port.RunContextReader.Participant;
import ai.synforge.common.port.RunContextReader.Project;
import ai.synforge.common.port.RunContextReader.RunContext;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Run data for tests that use the platform fakes. */
public final class SampleRuns {

    private SampleRuns() {
    }

    /** A run of one Software Engineer who may write files and run commands. */
    public static RunContext create() {
        UUID runId = UUID.randomUUID();
        ApprovedContract contract = new ApprovedContract(
                UUID.randomUUID(), 1, "sha256:sample", UUID.randomUUID(), Instant.parse("2026-12-28T10:00:00Z"),
                "a".repeat(40), 1000, "Add email validation", List.of("Validate input"), List.of("Database schema"),
                List.of("src/db/**", "**/*.sql"),
                List.of(new Criterion(UUID.randomUUID(), 1, "Invalid email is rejected", "test"),
                        new Criterion(UUID.randomUUID(), 2, "Existing tests pass", "test")),
                List.of(), List.of(), 5);
        Participant engineer = new Participant(
                UUID.randomUUID(), "Engineer", "lead", "software_engineer", 1,
                List.of(grant(Capability.REPO_WRITE, Map.of()), grant(Capability.COMMAND_RUN, Map.of())));
        Project project = new Project(
                UUID.randomUUID(), "mvn package", "mvn test", "A small service", List.of(), List.of());
        return new RunContext(UUID.randomUUID(), runId, 1, "synforge/task-1", UUID.randomUUID(), 1,
                "Reject invalid email addresses", false, contract, List.of(engineer), project);
    }

    public static Grant grant(Capability capability, Map<String, Object> constraints) {
        return new Grant(UUID.randomUUID(), capability, constraints);
    }

    /** The same run with other grants for every participant. */
    public static RunContext withGrants(RunContext run, List<Grant> grants) {
        List<Participant> participants = run.participants().stream()
                .map(p -> new Participant(p.employeeId(), p.name(), p.duty(), p.roleKey(), p.roleVersion(), grants))
                .toList();
        return new RunContext(run.workspaceId(), run.runId(), run.attempt(), run.branch(), run.taskId(),
                run.taskVersion(), run.request(), run.demo(), run.contract(), participants, run.project());
    }
}
