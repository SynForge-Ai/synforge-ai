package ai.synforge.controlroom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ai.synforge.controlroom.HealthService.ReadinessReport;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisConnectionFactory;

class HealthServiceTest {

    @Test
    void returnsUpWhenDatabaseAndRedisRespond() throws Exception {
        DataSource dataSource = healthyDataSource();
        RedisConnectionFactory redisFactory = healthyRedisFactory();

        HealthService service = new HealthService(providerOf(dataSource), providerOf(redisFactory));
        ReadinessReport report = service.checkReadiness();

        assertThat(report.ready()).isTrue();
        assertThat(report.status()).isEqualTo("UP");
        assertThat(report.checks()).containsEntry("database", "UP").containsEntry("redis", "UP");
    }

    @Test
    void returnsDownWhenDatabaseFails() throws Exception {
        DataSource dataSource = mock(DataSource.class);
        when(dataSource.getConnection()).thenThrow(new SQLException("connection refused"));
        RedisConnectionFactory redisFactory = healthyRedisFactory();

        HealthService service = new HealthService(providerOf(dataSource), providerOf(redisFactory));
        ReadinessReport report = service.checkReadiness();

        assertThat(report.ready()).isFalse();
        assertThat(report.status()).isEqualTo("DOWN");
        assertThat(report.checks()).containsEntry("database", "DOWN").containsEntry("redis", "UP");
    }

    @Test
    void returnsDownWhenRedisFails() throws Exception {
        DataSource dataSource = healthyDataSource();
        RedisConnectionFactory redisFactory = mock(RedisConnectionFactory.class);
        when(redisFactory.getConnection()).thenThrow(new RedisConnectionFailureException("redis down"));

        HealthService service = new HealthService(providerOf(dataSource), providerOf(redisFactory));
        ReadinessReport report = service.checkReadiness();

        assertThat(report.ready()).isFalse();
        assertThat(report.status()).isEqualTo("DOWN");
        assertThat(report.checks()).containsEntry("database", "UP").containsEntry("redis", "DOWN");
    }

    private static DataSource healthyDataSource() throws Exception {
        DataSource dataSource = mock(DataSource.class);
        Connection dbConn = mock(Connection.class);
        PreparedStatement ps = mock(PreparedStatement.class);
        ResultSet rs = mock(ResultSet.class);
        when(dataSource.getConnection()).thenReturn(dbConn);
        when(dbConn.prepareStatement("SELECT 1")).thenReturn(ps);
        when(ps.executeQuery()).thenReturn(rs);
        when(rs.next()).thenReturn(true);
        return dataSource;
    }

    private static RedisConnectionFactory healthyRedisFactory() {
        RedisConnectionFactory redisFactory = mock(RedisConnectionFactory.class);
        RedisConnection redisConn = mock(RedisConnection.class);
        when(redisFactory.getConnection()).thenReturn(redisConn);
        when(redisConn.ping()).thenReturn("PONG");
        return redisFactory;
    }

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> providerOf(T instance) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(instance);
        return provider;
    }
}
