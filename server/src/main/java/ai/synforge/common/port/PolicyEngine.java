package ai.synforge.common.port;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Applies {@code rules/policy.yaml}. Ask before every tool call and never reuse a decision. */
public interface PolicyEngine {

    Decision authorize(Actor actor, Action action, Resource resource);

    /**
     * @param name a tool name, or a human-only action: approve, merge, grant_permission, raise_limit
     * @param capability null if the action needs none
     */
    record Action(String name, Capability capability) {
        public Action {
            Objects.requireNonNull(name, "name");
        }
    }

    /**
     * @param paths repository paths the action touches, relative, with "/" separators, already normalised and
     *     with symlinks resolved
     * @param command the exact command line of {@code run_command}; null for every other action. If the grant has
     *     {@code allowedCommands}, the command must equal one of them: a prefix match would also allow
     *     {@code mvn test; other}
     * @param estimateMicro expected cost, 0 if none
     */
    record Resource(UUID runId, List<String> paths, String command, long estimateMicro) {
        public Resource {
            Objects.requireNonNull(runId, "runId");
            paths = List.copyOf(paths);
        }
    }

    sealed interface Decision {
    }

    record Allowed() implements Decision {
    }

    record Denied(String ruleId) implements Decision {
    }

    record NeedsApproval(String ruleId) implements Decision {
    }
}
