package ai.synforge.common.port.fake.execution;

import ai.synforge.common.port.ContractDrafter;
import ai.synforge.common.port.PortException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class FakeContractDrafter implements ContractDrafter {

    private final Map<UUID, DraftOutcome> scriptedByTask = new ConcurrentHashMap<>();

    public void script(UUID taskId, DraftOutcome outcome) {
        scriptedByTask.put(taskId, outcome);
    }

    @Override
    public DraftOutcome draft(DraftRequest request) {
        if (request.employees().isEmpty()) {
            throw new PortException(PortException.Code.INVALID_STATE, "No candidate employees provided");
        }
        DraftOutcome scripted = scriptedByTask.get(request.taskId());
        if (scripted != null) {
            return scripted;
        }
        CandidateEmployee lead = request.employees().getFirst();
        ContractDraft draft = new ContractDraft(
                "Complete task: " + request.request(),
                List.of("Inspect repository", "Implement change", "Run checks"),
                List.of("Database schema", "Authentication flow"),
                List.of("**/db/migration/**", "**/*.sql"),
                List.of(new Criterion("Existing checks pass", "test")),
                List.of("Repository builds cleanly"),
                List.of("Review wording before merging"),
                3);
        return new Drafted(draft, List.of(new Participant(lead.employeeId(), "lead")));
    }
}
