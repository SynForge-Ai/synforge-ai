package ai.synforge.common.port;

import static ai.synforge.common.port.PortAssertions.assertRefused;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Contract tests for {@link ContractDrafter}. Both the fake and real implementation extend this class. */
public abstract class ContractDrafterContractTest {

    protected abstract ContractDrafter drafter();

    @Test
    void draftsContractOrQuestionsForCandidateEmployee() {
        ContractDrafter.DraftRequest request = new ContractDrafter.DraftRequest(
                UUID.randomUUID(),
                "Validate email addresses on registration",
                List.of(),
                null,
                new ContractDrafter.ProjectContext(
                        "a1b2c3d4",
                        "Spring Boot service",
                        "mvn package",
                        "mvn test",
                        List.of(),
                        List.of(),
                        List.of("pom.xml")),
                List.of(new ContractDrafter.CandidateEmployee(UUID.randomUUID(), "software_engineer")));

        ContractDrafter.DraftOutcome outcome = drafter().draft(request);
        assertThat(outcome).isInstanceOfAny(ContractDrafter.Drafted.class, ContractDrafter.NeedsClarification.class);
        if (outcome instanceof ContractDrafter.Drafted drafted) {
            assertThat(drafted.participants()).isNotEmpty();
            assertThat(drafted.contract().criteria()).isNotEmpty();
        }
    }

    @Test
    void rejectsEmptyCandidateList() {
        ContractDrafter.DraftRequest request = new ContractDrafter.DraftRequest(
                UUID.randomUUID(),
                "Validate email addresses on registration",
                List.of(),
                null,
                new ContractDrafter.ProjectContext(
                        "a1b2c3d4", null, null, null, List.of(), List.of(), List.of()),
                List.of());

        assertRefused(PortException.Code.INVALID_STATE, () -> drafter().draft(request));
    }
}
