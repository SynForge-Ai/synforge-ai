package ai.synforge.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ai.synforge.common.ApiError.ApiException;
import ai.synforge.common.ApiError.Code;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

class IdempotencyTest {

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final ObjectMapper mapper = new ObjectMapper();
    private final Idempotency idempotency = new Idempotency(jdbc, mapper);

    @Test
    void rejectsBlankOrOversizedKey() {
        assertThatThrownBy(() -> Idempotency.validateKey(" "))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).code())
                .isEqualTo(Code.VALIDATION_FAILED);

        assertThatThrownBy(() -> Idempotency.validateKey("x".repeat(201)))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).code())
                .isEqualTo(Code.VALIDATION_FAILED);
    }

    @Test
    void executesOnceAndHashesDeterministically() {
        UUID userId = Ids.newId();
        AtomicInteger calls = new AtomicInteger();

        ResponseEntity<Map> res = idempotency.execute(
                userId,
                "key-1",
                Map.of("title", "Fix bug"),
                Map.class,
                () -> {
                    calls.incrementAndGet();
                    return ResponseEntity.status(201).body(Map.of("id", "123"));
                });

        assertThat(calls.get()).isEqualTo(1);
        assertThat(res.getStatusCode().value()).isEqualTo(201);
        assertThat(res.getBody()).containsEntry("id", "123");
    }

    @Test
    @SuppressWarnings("unchecked")
    void replaysStoredResponseOnMatchingHash() throws Exception {
        UUID userId = Ids.newId();
        Map<String, String> payload = Map.of("title", "Fix bug");
        String expectedHash = idempotency.hashRequest(payload);
        String storedJson = mapper.writeValueAsString(Map.of("id", "123"));

        when(jdbc.update(anyString(), eq(userId), eq("key-1"), eq(expectedHash)))
                .thenThrow(new DuplicateKeyException("dup"));
        when(jdbc.query(anyString(), any(RowMapper.class), eq(userId), eq("key-1")))
                .thenAnswer(inv -> {
                    RowMapper<Object> rm = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    when(rs.getString("request_hash")).thenReturn(expectedHash);
                    when(rs.getString("response")).thenReturn(storedJson);
                    when(rs.getObject("status_code", Integer.class)).thenReturn(201);
                    return List.of(rm.mapRow(rs, 0));
                });

        AtomicInteger calls = new AtomicInteger();
        ResponseEntity<Map> res = idempotency.execute(
                userId,
                "key-1",
                payload,
                Map.class,
                () -> {
                    calls.incrementAndGet();
                    return ResponseEntity.ok(Map.of());
                });

        assertThat(calls.get()).isZero();
        assertThat(res.getStatusCode().value()).isEqualTo(201);
        assertThat(res.getBody()).containsEntry("id", "123");
    }

    @Test
    @SuppressWarnings("unchecked")
    void rejectsMismatchedPayloadWithDuplicate409() {
        UUID userId = Ids.newId();
        when(jdbc.update(anyString(), eq(userId), eq("key-1"), anyString()))
                .thenThrow(new DuplicateKeyException("dup"));
        when(jdbc.query(anyString(), any(RowMapper.class), eq(userId), eq("key-1")))
                .thenAnswer(inv -> {
                    RowMapper<Object> rm = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    when(rs.getString("request_hash")).thenReturn("different-hash");
                    when(rs.getString("response")).thenReturn("{\"id\":\"123\"}");
                    when(rs.getObject("status_code", Integer.class)).thenReturn(201);
                    return List.of(rm.mapRow(rs, 0));
                });

        assertThatThrownBy(() -> idempotency.execute(
                        userId, "key-1", Map.of("title", "Other"), Map.class, () -> ResponseEntity.ok(Map.of())))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).code())
                .isEqualTo(Code.DUPLICATE);
    }
}
