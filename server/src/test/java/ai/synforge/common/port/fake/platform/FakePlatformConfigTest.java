package ai.synforge.common.port.fake.platform;

import static org.assertj.core.api.Assertions.assertThat;

import ai.synforge.common.port.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class FakePlatformConfigTest {

    private final ApplicationContextRunner app =
            new ApplicationContextRunner().withUserConfiguration(FakePlatformConfig.class);

    @Test
    void isOffByDefault() {
        app.run(context -> assertThat(context).hasNotFailed().doesNotHaveBean(FakePlatformConfig.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"local", "ci"})
    void providesEveryPlatformPort(String profile) {
        app.withPropertyValues("synforge.fake.platform=true", "spring.profiles.active=" + profile).run(context -> {
            assertThat(context).hasNotFailed();
            for (Class<?> port : List.of(JobQueue.class, ActivityLog.class, BudgetService.class,
                    TaskTransitions.class, RunContextReader.class, PolicyEngine.class, RepositorySource.class,
                    CommitService.class, CiLogReader.class, EventPublisher.class, ApprovalRequests.class,
                    TaskMessages.class, AuditLog.class,
                    InternalIdempotency.class)) {
                assertThat(context).hasSingleBean(port);
            }
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "api", "worker", "production"})
    void stopsStartupElsewhere(String profile) {
        app.withPropertyValues("synforge.fake.platform=true", "spring.profiles.active=" + profile)
                .run(context -> assertThat(context).hasFailed());
    }
}
