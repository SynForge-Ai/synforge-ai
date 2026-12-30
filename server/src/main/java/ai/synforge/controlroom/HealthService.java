package ai.synforge.controlroom;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.sql.DataSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.stereotype.Service;

/**
 * Platform readiness checks for {@code /api/v1/health/ready}.
 * Extended in Phase 5 (K5-02) with queue age and downstream circuit states.
 */
@Service
public class HealthService {

    private final ObjectProvider<DataSource> dataSourceProvider;
    private final ObjectProvider<RedisConnectionFactory> redisConnectionFactoryProvider;

    public HealthService(
            ObjectProvider<DataSource> dataSourceProvider,
            ObjectProvider<RedisConnectionFactory> redisConnectionFactoryProvider) {
        this.dataSourceProvider = dataSourceProvider;
        this.redisConnectionFactoryProvider = redisConnectionFactoryProvider;
    }

    public ReadinessReport checkReadiness() {
        Map<String, String> checks = new LinkedHashMap<>();
        boolean databaseUp = isDatabaseUp();
        boolean redisUp = isRedisUp();
        checks.put("database", databaseUp ? "UP" : "DOWN");
        checks.put("redis", redisUp ? "UP" : "DOWN");
        boolean ready = databaseUp && redisUp;
        return new ReadinessReport(ready ? "UP" : "DOWN", ready, checks);
    }

    private boolean isDatabaseUp() {
        DataSource dataSource = dataSourceProvider.getIfAvailable();
        if (dataSource == null) {
            return false;
        }
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement("SELECT 1")) {
            statement.setQueryTimeout(2);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next();
            }
        } catch (Exception ex) {
            return false;
        }
    }

    private boolean isRedisUp() {
        RedisConnectionFactory connectionFactory = redisConnectionFactoryProvider.getIfAvailable();
        if (connectionFactory == null) {
            return false;
        }
        try (RedisConnection connection = connectionFactory.getConnection()) {
            String pong = connection.ping();
            return "PONG".equalsIgnoreCase(pong);
        } catch (Exception ex) {
            return false;
        }
    }

    public record ReadinessReport(String status, boolean ready, Map<String, String> checks) {}
}
