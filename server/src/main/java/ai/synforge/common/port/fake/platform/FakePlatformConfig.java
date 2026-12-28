package ai.synforge.common.port.fake.platform;

import java.time.Clock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

/**
 * Replaces the platform ports with fakes when {@code synforge.fake.platform=true}.
 * Startup fails unless profile {@code local} or {@code ci} is active, because the fakes protect nothing.
 */
@Configuration
@ConditionalOnProperty(name = "synforge.fake.platform", havingValue = "true")
public class FakePlatformConfig {

    public FakePlatformConfig(Environment environment) {
        if (!environment.acceptsProfiles(Profiles.of("local", "ci"))) {
            throw new IllegalStateException("synforge.fake.platform is only allowed with profile local or ci");
        }
    }

    @Bean
    @Primary
    FakeJobQueue fakeJobQueue() {
        return new FakeJobQueue(Clock.systemUTC());
    }

    @Bean
    @Primary
    FakeRunContextReader fakeRunContextReader() {
        return new FakeRunContextReader();
    }

    @Bean
    @Primary
    FakeActivityLog fakeActivityLog(FakeRunContextReader runs, FakeJobQueue jobs) {
        return new FakeActivityLog(runs, jobs);
    }

    @Bean
    @Primary
    FakeEventPublisher fakeEventPublisher() {
        return new FakeEventPublisher();
    }

    @Bean
    @Primary
    FakeBudgetService fakeBudgetService() {
        return new FakeBudgetService();
    }

    @Bean
    @Primary
    FakeTaskTransitions fakeTaskTransitions(FakeJobQueue jobs) {
        return new FakeTaskTransitions(jobs);
    }

    @Bean
    @Primary
    FakePolicyEngine fakePolicyEngine(FakeRunContextReader runs, FakeBudgetService budget) {
        return new FakePolicyEngine(runs, budget);
    }

    @Bean
    @Primary
    FakeRepositorySource fakeRepositorySource() {
        return new FakeRepositorySource();
    }

    @Bean
    @Primary
    FakeCommitService fakeCommitService(FakeRunContextReader runs) {
        return new FakeCommitService(runs);
    }

    @Bean
    @Primary
    FakeCiLogReader fakeCiLogReader() {
        return new FakeCiLogReader();
    }

    @Bean
    @Primary
    FakeApprovalRequests fakeApprovalRequests(FakeRunContextReader runs) {
        return new FakeApprovalRequests(runs);
    }

    @Bean
    @Primary
    FakeTaskMessages fakeTaskMessages() {
        return new FakeTaskMessages();
    }

    @Bean
    @Primary
    FakeInternalIdempotency fakeInternalIdempotency() {
        return new FakeInternalIdempotency();
    }

    @Bean
    @Primary
    FakeAuditLog fakeAuditLog() {
        return new FakeAuditLog();
    }
}
