package ai.synforge.common.port;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Checks Kush's 6 platform job payloads and execution port enums against contracts/openapi.yaml (C1). */
class ExecutionPortTypesTest {

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void platformJobPayloadsSurviveJson() throws Exception {
        for (JobPayloads.Payload payload : List.of(
                new JobPayloads.ProjectAnalysis(UUID.randomUUID(), UUID.randomUUID()),
                new JobPayloads.ContractGenerate(UUID.randomUUID(), null),
                new JobPayloads.ContractGenerate(UUID.randomUUID(), UUID.randomUUID()),
                new JobPayloads.PrCreate(UUID.randomUUID(), UUID.randomUUID()),
                new JobPayloads.WebhookProcess("delivery-123"),
                new JobPayloads.Notify(42L),
                new JobPayloads.Cleanup())) {
            String text = json.writeValueAsString(payload);
            assertThat(text).doesNotContain("type");
            assertThat(json.readValue(text, payload.getClass())).isEqualTo(payload);
        }
    }

    @Test
    void executionPortEnumsMatchOpenApi() throws Exception {
        String yaml = java.nio.file.Files.readString(new File("../contracts/openapi.yaml").toPath());
        ObjectMapper yamlMapper = new ObjectMapper(new com.fasterxml.jackson.dataformat.yaml.YAMLFactory());
        JsonNode spec = yamlMapper.readTree(yaml);

        assertSame(PassportService.Status.values(), spec.at("/components/schemas/PassportStatus/enum"));
        assertSame(PassportService.Label.values(), spec.at("/components/schemas/EvidenceLabel/enum"));
        assertSame(CollaborationService.FindingStatus.values(), spec.at("/components/schemas/FindingStatus/enum"));
        assertSame(ProjectAnalyzer.CheckOutcome.values(), spec.at("/components/schemas/AnalysisCheckResult/enum"));
        assertSame(HealthProbe.CircuitState.values(),
                spec.at("/components/schemas/ControlRoomHealth/properties/llmCircuitState/enum"));

        // Verify ArtifactStore.Kind matches V4 check constraint values
        List<String> kinds = Arrays.stream(ArtifactStore.Kind.values())
                .map(k -> json.convertValue(k, String.class))
                .toList();
        assertThat(kinds).containsExactlyInAnyOrder(
                "diff", "log", "test_report", "scan_report", "doc", "passport_json");
    }

    private void assertSame(Object[] values, JsonNode expected) {
        List<String> names = new ArrayList<>();
        expected.forEach(node -> names.add(node.asText()));
        List<String> actual = Arrays.stream(values).map(v -> json.convertValue(v, String.class)).toList();
        assertThat(actual).isNotEmpty().containsExactlyInAnyOrderElementsOf(names);
    }
}
