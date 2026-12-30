package ai.synforge.agentclient;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.networknt.schema.InputFormat;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import org.yaml.snakeyaml.Yaml;

/** Checks messages against the schemas of {@code contracts/internal.yaml}. */
final class ContractSchemas {

    private static final Path CONTRACTS = Path.of("..", "contracts");
    private static final String BASE = "https://contracts.test/";
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final SchemaRegistry REGISTRY = SchemaRegistry.withDefaultDialect(
            SpecificationVersion.DRAFT_2020_12, builder -> builder.schemas(load()));

    private ContractSchemas() {
    }

    static void assertValid(String schema, String json) {
        assertThat(REGISTRY.getSchema(SchemaLocation.of(BASE + "internal.yaml#/components/schemas/" + schema))
                .validate(json, InputFormat.JSON)).as(schema + ": " + json).isEmpty();
    }

    static String fixture(String name) throws IOException {
        return Files.readString(CONTRACTS.resolve("fixtures/runs/" + name + ".sample.json"));
    }

    private static Map<String, String> load() {
        var schemas = new HashMap<String, String>();
        try (var files = Files.list(CONTRACTS.resolve("llm"))) {
            Object spec = new Yaml().load(Files.readString(CONTRACTS.resolve("internal.yaml")));
            schemas.put(BASE + "internal.yaml", JSON.writeValueAsString(spec));
            for (Path file : files.filter(f -> f.toString().endsWith(".json")).toList()) {
                // Resolved by file location, as internal.yaml refers to them.
                ObjectNode schema = (ObjectNode) JSON.readTree(file.toFile());
                schema.remove("$id");
                schemas.put(BASE + "llm/" + file.getFileName(), schema.toString());
            }
            return schemas;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
