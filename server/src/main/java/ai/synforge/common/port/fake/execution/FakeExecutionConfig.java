package ai.synforge.common.port.fake.execution;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

/**
 * Replaces the execution ports with in-memory fakes when {@code synforge.fake.execution=true}.
 * Startup fails unless profile {@code local} or {@code ci} is active.
 */
@Configuration
@ConditionalOnProperty(name = "synforge.fake.execution", havingValue = "true")
public class FakeExecutionConfig {

    public FakeExecutionConfig(Environment environment) {
        if (!environment.acceptsProfiles(Profiles.of("local", "ci"))) {
            throw new IllegalStateException("synforge.fake.execution is only allowed with profile local or ci");
        }
    }

    @Bean
    @Primary
    FakeContractDrafter fakeContractDrafter() {
        return new FakeContractDrafter();
    }

    @Bean
    @Primary
    FakeProjectAnalyzer fakeProjectAnalyzer() {
        return new FakeProjectAnalyzer();
    }

    @Bean
    @Primary
    FakeResultReader fakeResultReader() {
        return new FakeResultReader();
    }

    @Bean
    @Primary
    FakeCollaborationService fakeCollaborationService() {
        return new FakeCollaborationService();
    }

    @Bean
    @Primary
    FakePassportService fakePassportService() {
        return new FakePassportService();
    }

    @Bean
    @Primary
    FakeArtifactStore fakeArtifactStore() {
        return new FakeArtifactStore();
    }

    @Bean
    @Primary
    FakeHealthProbe fakeHealthProbe() {
        return new FakeHealthProbe();
    }
}
