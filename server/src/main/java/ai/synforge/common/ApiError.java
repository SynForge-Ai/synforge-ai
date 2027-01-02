package ai.synforge.common;

import java.util.List;
import java.util.Objects;
import org.springframework.http.HttpStatus;

/**
 * Standard API error payload matching Architecture section 14.4 and {@code contracts/openapi.yaml}.
 */
public record ApiError(Body error) {

    public ApiError {
        Objects.requireNonNull(error, "error");
    }

    public static ApiError of(Code code, String message, List<Detail> details, String requestId) {
        return new ApiError(new Body(code.name(), message, details == null ? List.of() : List.copyOf(details), requestId));
    }

    public static ApiException exception(Code code, String message) {
        return new ApiException(code, message, List.of());
    }

    public static ApiException exception(Code code, String message, List<Detail> details) {
        return new ApiException(code, message, details);
    }

    public record Body(String code, String message, List<Detail> details, String requestId) {
        public Body {
            Objects.requireNonNull(code, "code");
            Objects.requireNonNull(message, "message");
            details = details == null ? List.of() : List.copyOf(details);
            Objects.requireNonNull(requestId, "requestId");
        }
    }

    public record Detail(String field, String issue) {
        public Detail {
            Objects.requireNonNull(field, "field");
            Objects.requireNonNull(issue, "issue");
        }
    }

    public enum Code {
        VALIDATION_FAILED(HttpStatus.BAD_REQUEST),
        UNAUTHENTICATED(HttpStatus.UNAUTHORIZED),
        FORBIDDEN(HttpStatus.FORBIDDEN),
        CSRF_FAILED(HttpStatus.FORBIDDEN),
        NOT_FOUND(HttpStatus.NOT_FOUND),
        INVALID_STATE(HttpStatus.CONFLICT),
        VERSION_CONFLICT(HttpStatus.CONFLICT),
        STALE_APPROVAL(HttpStatus.CONFLICT),
        DUPLICATE(HttpStatus.CONFLICT),
        CONTRACT_NOT_APPROVED(HttpStatus.UNPROCESSABLE_ENTITY),
        BUDGET_EXCEEDED(HttpStatus.UNPROCESSABLE_ENTITY),
        REPO_NOT_GRANTED(HttpStatus.UNPROCESSABLE_ENTITY),
        RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS),
        GITHUB_UNAVAILABLE(HttpStatus.BAD_GATEWAY),
        LLM_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE),
        RUNNER_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE),
        INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR),
        BYOK_KEY_INVALID(HttpStatus.UNPROCESSABLE_ENTITY),
        BYOK_KEY_REQUIRED(HttpStatus.UNPROCESSABLE_ENTITY),
        BYOK_RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS),
        BYOK_PROVIDER_UNAVAILABLE(HttpStatus.BAD_GATEWAY),
        FREE_TRIAL_DISABLED(HttpStatus.FORBIDDEN),
        FREE_TRIAL_QUOTA_EXCEEDED(HttpStatus.UNPROCESSABLE_ENTITY),
        FREE_TRIAL_RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS),
        FREE_TRIAL_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE),
        NO_COMPATIBLE_PROVIDER(HttpStatus.SERVICE_UNAVAILABLE),
        CHECKPOINT_STALE(HttpStatus.CONFLICT);

        public final HttpStatus status;

        Code(HttpStatus status) {
            this.status = status;
        }
    }

    public static final class ApiException extends RuntimeException {
        private final Code code;
        private final List<Detail> details;

        public ApiException(Code code, String message, List<Detail> details) {
            super(message);
            this.code = Objects.requireNonNull(code, "code");
            this.details = details == null ? List.of() : List.copyOf(details);
        }

        public Code code() {
            return code;
        }

        public List<Detail> details() {
            return details;
        }
    }
}
