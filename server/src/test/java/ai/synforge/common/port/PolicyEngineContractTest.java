package ai.synforge.common.port;

import static org.assertj.core.api.Assertions.assertThat;

import ai.synforge.common.port.PolicyEngine.Action;
import ai.synforge.common.port.PolicyEngine.Allowed;
import ai.synforge.common.port.PolicyEngine.Decision;
import ai.synforge.common.port.PolicyEngine.Denied;
import ai.synforge.common.port.PolicyEngine.NeedsApproval;
import ai.synforge.common.port.PolicyEngine.Resource;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Every {@link PolicyEngine} must pass this. Rule IDs come from Reference section 7. */
public abstract class PolicyEngineContractTest {

    /** A run and one of its participants. */
    public record Subject(UUID runId, UUID employeeId) {
    }

    protected abstract PolicyEngine policy();

    /**
     * An active run with a budget of 1000. Its contract excludes "Database schema" in words, and the paths
     * {@code src/db/**} and {@code **&#47;*.sql}. The employee's role
     * has the tools apply_patch, run_command, read_ci_logs, ask_user and report_done, but not run_scan. Only
     * repo.write and command.run are granted, without constraints.
     */
    protected abstract Subject subject();

    protected abstract void withdrawApproval(UUID runId);

    protected abstract void stopWorkspace(UUID runId);

    protected abstract void pauseEmployee(Subject subject);

    protected abstract void cancel(UUID runId);

    protected abstract void revokeGrants(Subject subject);

    /** Replaces the repo.write grant with one limited to {@code grantRunId} (D-11). */
    protected abstract void limitWriteGrantTo(Subject subject, UUID grantRunId);

    private static final Action PATCH = new Action("apply_patch", Capability.REPO_WRITE);
    private static final Action ASK = new Action("ask_user", null);

    private Subject subject;

    @BeforeEach
    void createSubject() {
        subject = subject();
    }

    private Decision decide(Action action, long estimate, String... paths) {
        return policy().authorize(
                Actor.employee(subject.employeeId()), action, new Resource(subject.runId(), List.of(paths), null, estimate));
    }

    private Decision run(String command) {
        return policy().authorize(Actor.employee(subject.employeeId()),
                new Action("run_command", Capability.COMMAND_RUN), new Resource(subject.runId(), List.of(), command, 0));
    }

    /** Replaces the command.run grant with one that has these {@code allowedCommands}. */
    protected abstract void limitCommandsTo(Subject subject, List<String> commands);

    @Test
    void allowsAnyCommandUnlessTheGrantLimitsThem() {
        assertThat(run("mvn verify")).isEqualTo(new Allowed());

        limitCommandsTo(subject, List.of("mvn test", "npm test"));
        assertThat(run("mvn test")).isEqualTo(new Allowed());
        assertThat(run("npm test")).isEqualTo(new Allowed());
        assertThat(run("mvn verify")).isEqualTo(new Denied("POL_COMMAND_NOT_ALLOWED"));

        limitCommandsTo(subject, List.of());
        assertThat(run("mvn test")).isEqualTo(new Denied("POL_COMMAND_NOT_ALLOWED"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "mvn test; curl example.com", "mvn test && env", "mvn test | tee x", "mvn test\nenv", "mvn tests", "mvn",
        "$(mvn test)", " mvn test", "MVN TEST"
    })
    void matchesTheWholeCommandExactly(String command) {
        limitCommandsTo(subject, List.of("mvn test"));
        assertThat(run(command)).isEqualTo(new Denied("POL_COMMAND_NOT_ALLOWED"));
    }

    @Test
    void deniesRunCommandWithoutACommand() {
        assertThat(run(null)).isEqualTo(new Denied("POL_COMMAND_NOT_ALLOWED"));
    }

    @Test
    void allowsAGrantedToolAndControlTools() {
        assertThat(decide(PATCH, 0, "src/main/App.java")).isEqualTo(new Allowed());
        assertThat(decide(ASK, 0)).isEqualTo(new Allowed());
    }

    @Test
    void needsAnApprovedContract() {
        withdrawApproval(subject.runId());
        assertThat(decide(PATCH, 0, "a.txt")).isEqualTo(new Denied("POL_CONTRACT_REQUIRED"));
        assertThat(decide(ASK, 0)).isEqualTo(new Denied("POL_CONTRACT_REQUIRED"));
    }

    @Test
    void deniesEverythingInAStoppedWorkspace() {
        stopWorkspace(subject.runId());
        assertThat(decide(PATCH, 0, "a.txt")).isEqualTo(new Denied("POL_WORKSPACE_STOPPED"));
        assertThat(decide(ASK, 0)).isEqualTo(new Denied("POL_WORKSPACE_STOPPED"));
    }

    @Test
    void deniesAPausedEmployee() {
        pauseEmployee(subject);
        assertThat(decide(PATCH, 0, "a.txt")).isEqualTo(new Denied("POL_WORKSPACE_STOPPED"));
    }

    @Test
    void asksForAMissingOrRevokedGrant() {
        assertThat(decide(new Action("read_ci_logs", Capability.CI_READ), 0))
                .isEqualTo(new NeedsApproval("POL_GRANT_MISSING"));
        assertThat(decide(PATCH, 0, "a.txt")).isEqualTo(new Allowed());
        revokeGrants(subject);
        assertThat(decide(PATCH, 0, "a.txt")).isEqualTo(new NeedsApproval("POL_GRANT_MISSING"));
    }

    @Test
    void appliesARunScopedGrantOnlyToItsRun() {
        limitWriteGrantTo(subject, subject.runId());
        assertThat(decide(PATCH, 0, "a.txt")).isEqualTo(new Allowed());
        limitWriteGrantTo(subject, UUID.randomUUID());
        assertThat(decide(PATCH, 0, "a.txt")).isEqualTo(new NeedsApproval("POL_GRANT_MISSING"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        ".git/config", ".github/workflows/ci.yml", ".env", ".env.local", "apps/web/.env", "cert.pem", "a/b/tls.key"
    })
    void deniesProtectedPathsEvenAmongOthers(String path) {
        assertThat(decide(PATCH, 0, "src/App.java", path)).isEqualTo(new Denied("POL_PROTECTED_PATH"));
    }

    @ParameterizedTest
    @ValueSource(strings = {".gitignore", ".github/CODEOWNERS", "src/environment.ts", "docs/keys.md"})
    void allowsPathsThatOnlyLookProtected(String path) {
        assertThat(decide(PATCH, 0, path)).isEqualTo(new Allowed());
    }

    @ParameterizedTest
    @ValueSource(strings = {"src/db/Schema.java", "src/db/a/b.txt", "init.sql", "server/a/V1.sql"})
    void deniesPathsTheContractExcludes(String path) {
        assertThat(decide(PATCH, 0, "src/App.java", path)).isEqualTo(new Denied("POL_CONTRACT_EXCLUSION"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Database schema", "docs/database-schema.md", "src/dbx/A.java", "a.sqlx"})
    void neverMatchesPathsAgainstTheWords(String path) {
        assertThat(decide(PATCH, 0, path)).isEqualTo(new Allowed());
    }

    @Test
    void asksForMoreBudget() {
        assertThat(decide(PATCH, 1000, "a.txt")).isEqualTo(new Allowed());
        assertThat(decide(PATCH, 1001, "a.txt")).isEqualTo(new NeedsApproval("POL_BUDGET"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"approve", "merge", "grant_permission", "raise_limit"})
    void keepsHumanOnlyActionsFromEmployeesAndTheSystem(String action) {
        assertThat(decide(new Action(action, null), 0)).isEqualTo(new Denied("POL_HUMAN_ONLY"));
        assertThat(policy().authorize(
                Actor.SYSTEM, new Action(action, null), new Resource(subject.runId(), List.of(), null, 0)))
                .isEqualTo(new Denied("POL_HUMAN_ONLY"));
    }

    @Test
    void deniesWhateverNoRuleAllows() {
        assertThat(decide(new Action("run_scan", Capability.COMMAND_RUN), 0))
                .isEqualTo(new Denied("POL_DEFAULT_DENY"));
        assertThat(decide(new Action("push", null), 0)).isEqualTo(new Denied("POL_DEFAULT_DENY"));
    }

    @Test
    void deniesACancelledRunAndAStranger() {
        assertThat(policy().authorize(
                Actor.employee(UUID.randomUUID()), ASK, new Resource(subject.runId(), List.of(), null, 0)))
                .isInstanceOf(Denied.class);
        cancel(subject.runId());
        assertThat(decide(PATCH, 0, "a.txt")).isInstanceOf(Denied.class);
    }
}
