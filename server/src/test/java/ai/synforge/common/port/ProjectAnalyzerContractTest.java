package ai.synforge.common.port;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/** Contract tests for {@link ProjectAnalyzer}. Both the fake and real implementation extend this class. */
public abstract class ProjectAnalyzerContractTest {

    protected abstract ProjectAnalyzer analyzer();

    @Test
    void returnsNonNullBriefingAndBuildTestOutcomes() throws Exception {
        try (InputStream archive = new ByteArrayInputStream("tar-stub".getBytes(StandardCharsets.UTF_8))) {
            ProjectAnalyzer.AnalysisResult result = analyzer().analyze(archive, "mvn package", "mvn test");
            assertThat(result.summary()).isNotBlank();
            assertThat(result.buildResult()).isNotNull();
            assertThat(result.testResult()).isNotNull();
            assertThat(result.keyAreas()).isNotNull();
            assertThat(result.limitations()).isNotNull();
        }
    }
}
