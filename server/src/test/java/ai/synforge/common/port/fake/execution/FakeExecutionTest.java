package ai.synforge.common.port.fake.execution;

import ai.synforge.common.port.ArtifactStore;
import ai.synforge.common.port.ArtifactStoreContractTest;
import ai.synforge.common.port.CollaborationService;
import ai.synforge.common.port.CollaborationServiceContractTest;
import ai.synforge.common.port.ContractDrafter;
import ai.synforge.common.port.ContractDrafterContractTest;
import ai.synforge.common.port.HealthProbe;
import ai.synforge.common.port.HealthProbeContractTest;
import ai.synforge.common.port.PassportService;
import ai.synforge.common.port.PassportServiceContractTest;
import ai.synforge.common.port.ProjectAnalyzer;
import ai.synforge.common.port.ProjectAnalyzerContractTest;
import ai.synforge.common.port.ResultReader;
import ai.synforge.common.port.ResultReaderContractTest;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Nested;

class FakeExecutionTest {

    @Nested
    class ContractDrafterTests extends ContractDrafterContractTest {
        @Override
        protected ContractDrafter drafter() {
            return new FakeContractDrafter();
        }
    }

    @Nested
    class ProjectAnalyzerTests extends ProjectAnalyzerContractTest {
        @Override
        protected ProjectAnalyzer analyzer() {
            return new FakeProjectAnalyzer();
        }
    }

    @Nested
    class ResultReaderTests extends ResultReaderContractTest {
        private final FakeResultReader fake = new FakeResultReader();

        @Override
        protected ResultReader reader() {
            return fake;
        }

        @Override
        protected UUID taskWithResult(ResultReader.TaskResult result) {
            UUID taskId = UUID.randomUUID();
            fake.put(taskId, result);
            return taskId;
        }
    }

    @Nested
    class CollaborationServiceTests extends CollaborationServiceContractTest {
        private final FakeCollaborationService fake = new FakeCollaborationService();

        @Override
        protected CollaborationService collaboration() {
            return fake;
        }

        @Override
        protected UUID seedOpenFinding(UUID taskId, UUID runId) {
            UUID findingId = UUID.randomUUID();
            fake.putFindings(taskId, List.of(new CollaborationService.Finding(
                    findingId,
                    runId,
                    UUID.randomUUID(),
                    null,
                    "high",
                    "Missing validation",
                    "UserService.java:42",
                    CollaborationService.FindingStatus.OPEN)));
            return findingId;
        }

        @Override
        protected void seedActiveStep(UUID workspaceId, CollaborationService.ActiveStep step) {
            fake.putActiveSteps(workspaceId, List.of(step));
        }
    }

    @Nested
    class PassportServiceTests extends PassportServiceContractTest {
        private final FakePassportService fake = new FakePassportService();

        @Override
        protected PassportService passports() {
            return fake;
        }

        @Override
        protected UUID seedIssuedPassport(UUID taskId, boolean includeUnverifiedItem) {
            UUID passportId = UUID.randomUUID();
            List<PassportService.PassportItem> items = includeUnverifiedItem
                    ? List.of(
                            new PassportService.PassportItem(
                                    UUID.randomUUID(), null, "Tests pass",
                                    PassportService.Label.PROVEN, null, false, List.of(UUID.randomUUID())),
                            new PassportService.PassportItem(
                                    UUID.randomUUID(), null, "Copy wording",
                                    PassportService.Label.NOT_VERIFIED, "Needs human judgement", true, List.of()))
                    : List.of(
                            new PassportService.PassportItem(
                                    UUID.randomUUID(), null, "Tests pass",
                                    PassportService.Label.PROVEN, null, false, List.of(UUID.randomUUID())));
            fake.put(new PassportService.PassportSnapshot(
                    passportId,
                    taskId,
                    UUID.randomUUID(),
                    1,
                    PassportService.Status.ISSUED,
                    "head-sha-1",
                    "sha256:0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
                    null,
                    "ed25519:sig",
                    "local-1",
                    UUID.randomUUID(),
                    null,
                    Instant.now(),
                    null,
                    items));
            return passportId;
        }
    }

    @Nested
    class ArtifactStoreTests extends ArtifactStoreContractTest {
        private final FakeArtifactStore fake = new FakeArtifactStore();

        @Override
        protected ArtifactStore store() {
            return fake;
        }
    }

    @Nested
    class HealthProbeTests extends HealthProbeContractTest {
        @Override
        protected HealthProbe probe() {
            return new FakeHealthProbe();
        }
    }
}
