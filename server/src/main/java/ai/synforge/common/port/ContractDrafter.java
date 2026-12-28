package ai.synforge.common.port;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Drafts a Work Contract (or returns clarifying questions) for a task.
 * Implemented by execution ({@code agentclient/}); consumed by {@code contract/}.
 */
public interface ContractDrafter {

    /** @throws PortException INVALID_STATE if candidates are empty */
    DraftOutcome draft(DraftRequest request);

    record DraftRequest(
            UUID taskId,
            String request,
            List<Message> messages,
            String feedback,
            ProjectContext project,
            List<CandidateEmployee> employees) {
        public DraftRequest {
            Objects.requireNonNull(taskId, "taskId");
            Objects.requireNonNull(request, "request");
            messages = List.copyOf(messages);
            Objects.requireNonNull(project, "project");
            employees = List.copyOf(employees);
        }
    }

    record Message(String kind, String body) {
        public Message {
            Objects.requireNonNull(kind, "kind");
            Objects.requireNonNull(body, "body");
        }
    }

    record ProjectContext(
            String baseCommitSha,
            String briefing,
            String buildCommand,
            String testCommand,
            List<Rule> rules,
            List<String> limitations,
            List<String> files) {
        public ProjectContext {
            Objects.requireNonNull(baseCommitSha, "baseCommitSha");
            rules = List.copyOf(rules);
            limitations = List.copyOf(limitations);
            files = List.copyOf(files);
        }
    }

    record Rule(String title, String body) {
        public Rule {
            Objects.requireNonNull(title, "title");
            Objects.requireNonNull(body, "body");
        }
    }

    record CandidateEmployee(UUID employeeId, String roleKey) {
        public CandidateEmployee {
            Objects.requireNonNull(employeeId, "employeeId");
            Objects.requireNonNull(roleKey, "roleKey");
        }
    }

    sealed interface DraftOutcome {
    }

    record Drafted(ContractDraft contract, List<Participant> participants) implements DraftOutcome {
        public Drafted {
            Objects.requireNonNull(contract, "contract");
            participants = List.copyOf(participants);
            if (participants.isEmpty()) {
                throw new IllegalArgumentException("participants must not be empty");
            }
        }
    }

    record NeedsClarification(List<String> questions) implements DraftOutcome {
        public NeedsClarification {
            questions = List.copyOf(questions);
            if (questions.isEmpty()) {
                throw new IllegalArgumentException("questions must not be empty");
            }
        }
    }

    record ContractDraft(
            String summary,
            List<String> steps,
            List<String> exclusions,
            List<String> excludedPaths,
            List<Criterion> criteria,
            List<String> assumptions,
            List<String> risks,
            int estimatedSteps) {
        public ContractDraft {
            Objects.requireNonNull(summary, "summary");
            steps = List.copyOf(steps);
            exclusions = List.copyOf(exclusions);
            excludedPaths = List.copyOf(excludedPaths);
            criteria = List.copyOf(criteria);
            assumptions = List.copyOf(assumptions);
            risks = List.copyOf(risks);
            if (estimatedSteps < 0) {
                throw new IllegalArgumentException("estimatedSteps must be >= 0");
            }
        }
    }

    record Criterion(String statement, String method) {
        public Criterion {
            Objects.requireNonNull(statement, "statement");
            Objects.requireNonNull(method, "method");
        }
    }

    /** Ordered participant proposal (D-09). */
    record Participant(UUID employeeId, String duty) {
        public Participant {
            Objects.requireNonNull(employeeId, "employeeId");
            Objects.requireNonNull(duty, "duty");
        }
    }
}
