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

/** Keeps the Java enums equal to the event schema (C2) and the job payloads readable. */
class PortTypesTest {

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void enumsMatchTheEventSchema() throws Exception {
        JsonNode schema = json.readTree(new File("../contracts/events/activity.schema.json"));

        assertSame(ActivityType.values(), schema.at("/properties/type/enum"));
        assertSame(Stage.values(), schema.at("/properties/stage/enum"));
        assertSame(Capability.values(), payload(schema, "permission.requested").at("/capability/enum"));
        assertSame(TaskState.values(), payload(schema, "task.state_changed").at("/toState/enum"));
        assertSame(BudgetService.Level.values(), payload(schema, "budget.warning").at("/scope/enum"));
    }

    @Test
    void payloadsSurviveJson() throws Exception {
        for (JobPayloads.Payload payload : List.of(
                new JobPayloads.TaskRun(UUID.randomUUID()),
                new JobPayloads.ChecksRun(UUID.randomUUID(), "abc"),
                new JobPayloads.PassportBuild(UUID.randomUUID()))) {
            String text = json.writeValueAsString(payload);
            assertThat(text).doesNotContain("type");
            assertThat(json.readValue(text, payload.getClass())).isEqualTo(payload);
        }
    }

    private static JsonNode payload(JsonNode schema, String type) {
        for (JsonNode branch : schema.get("oneOf")) {
            if (branch.at("/properties/type/const").asText().equals(type)) {
                return branch.at("/properties/payload/properties");
            }
        }
        throw new AssertionError("No event " + type);
    }

    private void assertSame(Object[] values, JsonNode expected) {
        List<String> names = new ArrayList<>();
        expected.forEach(node -> names.add(node.asText()));
        List<String> actual = Arrays.stream(values).map(v -> json.convertValue(v, String.class)).toList();
        assertThat(actual).isNotEmpty().containsExactlyInAnyOrderElementsOf(names);
    }
}
