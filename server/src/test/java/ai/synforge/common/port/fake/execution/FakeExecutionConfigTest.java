package ai.synforge.common.port.fake.execution;

import static org.assertj.core.api.Assertions.assertThat;

import ai.synforge.common.port.ArtifactStore;
import ai.synforge.common.port.CollaborationService;
import ai.synforge.common.port.ContractDrafter;
import ai.synforge.common.port.HealthProbe;
import ai.synforge.common.port.PassportService;
import ai.synforge.common.port.ProjectAnalyzer;
import ai.synforge.common.port.ResultReader;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class FakeExecutionConfigTest {

    private final ApplicationContextRunner app =
            new ApplicationContextRunner().withUserConfiguration(FakeExecutionConfig.class);

    @Test
    void isOffByDefault() {
        app.run(context -> assertThat(context).hasNotFailed().doesNotHaveBean(FakeExecutionConfig.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"local", "ci"})
    void providesEveryExecutionPort(String profile) {
        app.withPropertyValues("synforge.fake.execution=true", "spring.profiles.active=" + profile).run(context -> {
            assertThat(context).hasNotFailed();
            for (Class<?> port : List.of(
                    ContractDrafter.class,
                    ProjectAnalyzer.class,
                    ResultReader.class,
                    CollaborationService.class,
                    PassportService.class,
                    ArtifactStore.class,
                    HealthProbe.class)) {
                assertThat(context).hasSingleBean(port);
            }
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "api", "worker", "production"})
    void stopsStartupElsewhere(String profile) {
        app.withPropertyValues("synforge.fake.execution=true", "spring.profiles.active=" + profile)
                .run(context -> assertThat(context).hasFailed());
    }
}
