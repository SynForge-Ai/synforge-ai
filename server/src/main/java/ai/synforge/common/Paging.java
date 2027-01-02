package ai.synforge.common;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

/** Cursor and limit helpers matching {@code contracts/openapi.yaml}. */
public final class Paging {

    public static final int DEFAULT_LIMIT = 50;
    public static final int MAX_LIMIT = 100;

    private Paging() {}

    public static int clampLimit(Integer limit) {
        if (limit == null) {
            return DEFAULT_LIMIT;
        }
        if (limit < 1 || limit > MAX_LIMIT) {
            throw ApiError.exception(
                    ApiError.Code.VALIDATION_FAILED,
                    "Invalid limit",
                    List.of(new ApiError.Detail("limit", "must be between 1 and " + MAX_LIMIT)));
        }
        return limit;
    }

    public static String encodeCursor(UUID id) {
        if (id == null) {
            return null;
        }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(id.toString().getBytes(StandardCharsets.UTF_8));
    }

    public static UUID decodeCursor(String cursor) {
        if (cursor == null || cursor.isBlank()) {
            return null;
        }
        try {
            byte[] decoded = Base64.getUrlDecoder().decode(cursor.strip());
            return UUID.fromString(new String(decoded, StandardCharsets.UTF_8));
        } catch (IllegalArgumentException ex) {
            throw ApiError.exception(
                    ApiError.Code.VALIDATION_FAILED,
                    "Invalid cursor",
                    List.of(new ApiError.Detail("cursor", "must be a valid cursor")));
        }
    }
}
