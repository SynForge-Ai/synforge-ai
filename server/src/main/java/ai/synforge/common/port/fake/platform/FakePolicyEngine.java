package ai.synforge.common.port.fake.platform;

import ai.synforge.common.port.Actor;
import ai.synforge.common.port.BudgetService;
import ai.synforge.common.port.PolicyEngine;
import ai.synforge.common.port.PortException;
import ai.synforge.common.port.RunContextReader;
import ai.synforge.common.port.RunContextReader.Grant;
import ai.synforge.common.port.RunContextReader.Participant;
import ai.synforge.common.port.RunContextReader.RunContext;
import ai.synforge.common.port.RunContextReader.Signals;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * {@link PolicyEngine} with the rules of Reference section 7, in the same order, over the other fakes.
 * It covers actions inside a run.
 */
public class FakePolicyEngine implements PolicyEngine {

    /** Used when no rule allows the action (C6-02). */
    public static final String DEFAULT_DENY = "POL_DEFAULT_DENY";

    /** Proposed ID: the decision to check commands (PR 15) did not name the rule or its effect. */
    public static final String COMMAND_NOT_ALLOWED = "POL_COMMAND_NOT_ALLOWED";

    private static final Set<String> CONTROL_TOOLS = Set.of("ask_user", "report_done");
    private static final Set<String> HUMAN_ONLY = Set.of("approve", "merge", "grant_permission", "raise_limit");
    private static final List<String> PROTECTED_PATHS =
            List.of(".git/**", ".github/workflows/**", "**/.env*", "**/*.pem", "**/*.key");

    private final FakeRunContextReader runs;
    private final FakeBudgetService budget;
    private final Map<String, Set<String>> toolsByRole = new ConcurrentHashMap<>();

    public FakePolicyEngine(FakeRunContextReader runs, FakeBudgetService budget) {
        this.runs = runs;
        this.budget = budget;
    }

    /** Sets the tools of a role definition. A role without tools can do nothing. */
    public void setRoleTools(String roleKey, Set<String> tools) {
        toolsByRole.put(roleKey, Set.copyOf(tools));
    }

    @Override
    public Decision authorize(Actor actor, Action action, Resource resource) {
        RunContext run;
        try {
            run = runs.context(resource.runId());
        } catch (PortException e) {
            if (e.code() == PortException.Code.CONTRACT_NOT_APPROVED) {
                return new Denied("POL_CONTRACT_REQUIRED");
            }
            throw e;
        }
        Signals signals = runs.signals(resource.runId());
        boolean employeePaused = actor.id() != null && signals.pausedEmployees().contains(actor.id());
        if (signals.workspaceStopped() || employeePaused) {
            return new Denied("POL_WORKSPACE_STOPPED");
        }
        Participant participant = run.participants().stream()
                .filter(p -> p.employeeId().equals(actor.id()))
                .findFirst()
                .orElse(null);
        List<Grant> grants = participant == null ? List.of() : participant.grants().stream()
                .filter(grant -> grant.capability() == action.capability()
                        && appliesTo(grant.constraints().get("runId"), run.runId()))
                .toList();
        boolean granted = !grants.isEmpty();
        if (action.capability() != null && !granted) {
            return new NeedsApproval("POL_GRANT_MISSING");
        }
        if (matchesAny(PROTECTED_PATHS, resource.paths())) {
            return new Denied("POL_PROTECTED_PATH");
        }
        if (action.name().equals("run_command")
                && grants.stream().noneMatch(grant -> allowsCommand(grant, resource.command()))) {
            return new Denied(COMMAND_NOT_ALLOWED);
        }
        if (matchesAny(run.contract().excludedPaths(), resource.paths())) {
            return new Denied("POL_CONTRACT_EXCLUSION");
        }
        UUID employeeId = participant == null ? null : participant.employeeId();
        if (budget.limitReached(new BudgetService.Scope(run.workspaceId(), employeeId, run.runId()),
                resource.estimateMicro()).isPresent()) {
            return new NeedsApproval("POL_BUDGET");
        }
        if (HUMAN_ONLY.contains(action.name()) && actor.type() != Actor.Type.USER) {
            return new Denied("POL_HUMAN_ONLY");
        }
        boolean roleHasTool = participant != null
                && toolsByRole.getOrDefault(participant.roleKey(), Set.of()).contains(action.name());
        boolean allowed = !signals.cancelled() && roleHasTool && (granted || CONTROL_TOOLS.contains(action.name()));
        return allowed ? new Allowed() : new Denied(DEFAULT_DENY);
    }

    private static boolean allowsCommand(Grant grant, String command) {
        Object allowed = grant.constraints().get("allowedCommands");
        return command != null && (allowed == null || ((List<?>) allowed).contains(command));
    }

    private static boolean appliesTo(Object grantRunId, UUID runId) {
        return grantRunId == null || grantRunId.toString().equals(runId.toString());
    }

    private static boolean matchesAny(List<String> globs, List<String> paths) {
        return globs.stream().map(FakePolicyEngine::toPattern)
                .anyMatch(pattern -> paths.stream().anyMatch(path -> pattern.matcher(path).matches()));
    }

    /** Translates a glob by hand, because {@code PathMatcher} does not match "**&#47;.env" to a root file. */
    private static Pattern toPattern(String glob) {
        StringBuilder regex = new StringBuilder();
        for (int i = 0; i < glob.length(); i++) {
            if (glob.startsWith("**/", i)) {
                regex.append("(?:.*/)?");
                i += 2;
            } else if (glob.startsWith("**", i)) {
                regex.append(".*");
                i++;
            } else if (glob.charAt(i) == '*') {
                regex.append("[^/]*");
            } else {
                regex.append(Pattern.quote(String.valueOf(glob.charAt(i))));
            }
        }
        return Pattern.compile(regex.toString());
    }
}
