package ai.synforge.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ai.synforge.common.ApiError.ApiException;
import ai.synforge.common.ApiError.Code;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class RateLimiterTest {

    @Test
    void enforcesLimitPerWindowAndResetsOnNextBucket() {
        AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2027-01-02T12:00:00Z"));
        Clock clock = new Clock() {
            @Override
            public ZoneOffset getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(java.time.ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return now.get();
            }
        };

        RateLimiter limiter = new RateLimiter(null, clock);
        Duration window = Duration.ofMinutes(1);

        assertThat(limiter.allow("user:1", 2, window)).isTrue();
        assertThat(limiter.allow("user:1", 2, window)).isTrue();
        assertThat(limiter.allow("user:1", 2, window)).isFalse();

        assertThatThrownBy(() -> limiter.check("user:1", 2, window))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).code())
                .isEqualTo(Code.RATE_LIMITED);

        now.set(now.get().plusSeconds(60));
        assertThat(limiter.allow("user:1", 2, window)).isTrue();
    }
}
