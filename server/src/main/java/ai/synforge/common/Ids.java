package ai.synforge.common;

import com.github.f4b6a3.uuid.UuidCreator;
import java.util.UUID;

/** UUIDv7 generation and identifier parsing helpers (AGENTS.md rule 13). */
public final class Ids {

    private Ids() {}

    public static UUID newId() {
        return UuidCreator.getTimeOrderedEpoch();
    }

    public static UUID parseUuid(String raw, String field) {
        if (raw == null || raw.isBlank()) {
            throw ApiError.exception(
                    ApiError.Code.VALIDATION_FAILED,
                    "Invalid identifier",
                    java.util.List.of(new ApiError.Detail(field, "must not be blank")));
        }
        try {
            return UUID.fromString(raw.strip());
        } catch (IllegalArgumentException ex) {
            throw ApiError.exception(
                    ApiError.Code.VALIDATION_FAILED,
                    "Invalid identifier",
                    java.util.List.of(new ApiError.Detail(field, "must be a valid UUID")));
        }
    }
}
