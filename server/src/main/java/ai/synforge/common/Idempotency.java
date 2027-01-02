package ai.synforge.common;

import ai.synforge.common.ApiError.Code;
import ai.synforge.common.ApiError.Detail;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * User-scoped HTTP idempotency backed by {@code idempotency_keys} (Architecture §6.5, §11.1).
 */
@Service
public class Idempotency {

    public static final int MAX_KEY_LENGTH = 200;

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public Idempotency(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public <T> ResponseEntity<T> execute(
            UUID userId, String key, Object requestBody, Class<T> responseType, Supplier<ResponseEntity<T>> action) {
        Objects.requireNonNull(userId, "userId");
        validateKey(key);
        String requestHash = hashRequest(requestBody);

        try {
            jdbc.update(
                    "INSERT INTO idempotency_keys (user_id, key, request_hash) VALUES (?, ?, ?)",
                    userId,
                    key,
                    requestHash);
        } catch (DuplicateKeyException dup) {
            return replayExisting(userId, key, requestHash, responseType);
        }

        ResponseEntity<T> result = action.get();
        String json = serialize(result.getBody());
        jdbc.update(
                "UPDATE idempotency_keys SET response = CAST(? AS jsonb), status_code = ? WHERE user_id = ? AND key = ?",
                json,
                result.getStatusCode().value(),
                userId,
                key);
        return result;
    }

    private <T> ResponseEntity<T> replayExisting(UUID userId, String key, String requestHash, Class<T> responseType) {
        record Stored(String requestHash, String response, Integer statusCode) {}
        List<Stored> rows = jdbc.query(
                "SELECT request_hash, response::text AS response, status_code FROM idempotency_keys WHERE user_id = ? AND key = ?",
                (rs, rowNum) -> new Stored(
                        rs.getString("request_hash"),
                        rs.getString("response"),
                        rs.getObject("status_code", Integer.class)),
                userId,
                key);
        if (rows.isEmpty()) {
            throw ApiError.exception(Code.DUPLICATE, "Duplicate idempotency key.");
        }
        Stored existing = rows.getFirst();
        if (!existing.requestHash().equals(requestHash)) {
            throw ApiError.exception(
                    Code.DUPLICATE,
                    "Idempotency-Key was already used with a different request payload.",
                    List.of(new Detail("Idempotency-Key", "payload mismatch")));
        }
        if (existing.statusCode() == null) {
            throw ApiError.exception(Code.DUPLICATE, "Request with this Idempotency-Key is already in progress.");
        }
        T body = deserialize(existing.response(), responseType);
        return ResponseEntity.status(existing.statusCode()).body(body);
    }

    public static void validateKey(String key) {
        if (key == null || key.isBlank() || key.length() > MAX_KEY_LENGTH) {
            throw ApiError.exception(
                    Code.VALIDATION_FAILED,
                    "Invalid Idempotency-Key header.",
                    List.of(new Detail("Idempotency-Key", "must be 1-" + MAX_KEY_LENGTH + " characters")));
        }
    }

    String hashRequest(Object requestBody) {
        String json = requestBody == null ? "" : serialize(requestBody);
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(json.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private String serialize(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize idempotency payload", ex);
        }
    }

    private <T> T deserialize(String json, Class<T> type) {
        if (json == null || type == Void.class) {
            return null;
        }
        try {
            return objectMapper.readValue(json, type);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to deserialize idempotency response", ex);
        }
    }
}
