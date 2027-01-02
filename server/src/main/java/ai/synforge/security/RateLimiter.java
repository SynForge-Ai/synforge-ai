package ai.synforge.security;

import ai.synforge.common.ApiError;
import ai.synforge.common.ApiError.Code;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/**
 * Fixed-window rate limiter backed by Redis when available, with an in-memory fallback for slice tests
 * (Architecture §18.3).
 */
@Service
public class RateLimiter {

    public static final int GENERAL_API_LIMIT_PER_MINUTE = 120;
    public static final Duration ONE_MINUTE = Duration.ofMinutes(1);

    private final StringRedisTemplate redis;
    private final Clock clock;
    private final Map<String, WindowCounter> localCounters = new ConcurrentHashMap<>();

    @Autowired
    public RateLimiter(ObjectProvider<StringRedisTemplate> redisProvider) {
        this(redisProvider.getIfAvailable(), Clock.systemUTC());
    }

    public RateLimiter(StringRedisTemplate redis, Clock clock) {
        this.redis = redis;
        this.clock = clock;
    }

    public boolean allow(String key, int maxRequests, Duration window) {
        if (maxRequests <= 0) {
            return false;
        }
        long windowSeconds = Math.max(1, window.toSeconds());
        long bucket = clock.instant().getEpochSecond() / windowSeconds;
        String bucketKey = "rl:" + key + ":" + bucket;

        if (redis != null) {
            Long count = redis.opsForValue().increment(bucketKey);
            if (count != null && count == 1L) {
                redis.expire(bucketKey, window);
            }
            return count != null && count <= maxRequests;
        }

        WindowCounter counter = localCounters.compute(bucketKey, (k, existing) -> {
            if (existing == null) {
                return new WindowCounter(1);
            }
            return new WindowCounter(existing.count + 1);
        });
        if (localCounters.size() > 10_000) {
            localCounters.clear();
        }
        return counter.count <= maxRequests;
    }

    public void check(String key, int maxRequests, Duration window) {
        if (!allow(key, maxRequests, window)) {
            throw ApiError.exception(Code.RATE_LIMITED, "Rate limit exceeded. Please try again later.");
        }
    }

    private record WindowCounter(long count) {}
}
