package ai.synforge.runner;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.networknt.schema.InputFormat;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.yaml.snakeyaml.Yaml;

/** Checks messages against {@code contracts/runner.yaml}. */
final class RunnerContract {

    static final Map<String, Object> SPEC = load();
    private static final String URL = "https://contracts.test/runner.yaml";
    private static final SchemaRegistry REGISTRY = SchemaRegistry.withDefaultDialect(
            SpecificationVersion.DRAFT_2020_12, builder -> builder.schemas(Map.of(URL, json())));

    private RunnerContract() {
    }

    static void assertValid(String schema, String json) {
        assertThat(REGISTRY.getSchema(SchemaLocation.of(URL + "#/components/schemas/" + schema))
                .validate(json, InputFormat.JSON)).as(schema + ": " + json).isEmpty();
    }

    private static Map<String, Object> load() {
        try {
            return new Yaml().load(Files.readString(Path.of("..", "contracts", "runner.yaml")));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String json() {
        try {
            return new ObjectMapper().writeValueAsString(SPEC);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
