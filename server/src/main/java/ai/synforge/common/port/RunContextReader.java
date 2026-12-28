package ai.synforge.common.port;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** What the platform knows about a run. Every call reads current data; callers must not cache grants or signals. */
public interface RunContextReader {

    /** @throws PortException NOT_FOUND, or CONTRACT_NOT_APPROVED if the run's contract is not the approved one */
    RunContext context(UUID runId);

    /** Read before every step. */
    Signals signals(UUID runId);

    /** @param participants in working order */
    record RunContext(
            UUID workspaceId, UUID runId, int attempt, String branch, UUID taskId, int taskVersion, String request,
            boolean demo, ApprovedContract contract, List<Participant> participants, Project project) {
    }

    /**
     * @param exclusions what will not change, in words
     * @param excludedPaths path globs that {@link PolicyEngine} denies
     */
    record ApprovedContract(
            UUID id, int version, String contentHash, UUID approvedBy, Instant approvedAt, String baseCommitSha,
            long budgetCapMicro, String summary, List<String> steps, List<String> exclusions,
            List<String> excludedPaths, List<Criterion> criteria, List<String> assumptions, List<String> risks, int estimatedSteps) {
    }

    /** @param method test, build, scan, review or manual */
    record Criterion(UUID id, int position, String statement, String method) {
    }

    /**
     * @param duty lead, bug_hunter, qa, security, devops or docs
     * @param grants active grants on the run's project
     */
    record Participant(
            UUID employeeId, String name, String duty, String roleKey, int roleVersion, List<Grant> grants) {
    }

    /** @param constraints for example {@code runId}, which limits the grant to one run (D-11) */
    record Grant(UUID id, Capability capability, Map<String, Object> constraints) {
    }

    /**
     * @param buildCommand null if unknown
     * @param testCommand null if unknown
     * @param briefing null if the project has none; untrusted
     */
    record Project(
            UUID id, String buildCommand, String testCommand, String briefing, List<String> limitations,
            List<Rule> rules) {
    }

    /** An active project rule approved by the user. */
    record Rule(String title, String body) {
    }

    /** @param guidance unread user guidance, oldest first */
    record Signals(
            boolean cancelled, boolean paused, boolean workspaceStopped, Set<UUID> pausedEmployees,
            List<Guidance> guidance) {
    }

    record Guidance(UUID messageId, String body) {
    }
}
