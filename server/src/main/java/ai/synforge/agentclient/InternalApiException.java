package ai.synforge.agentclient;

import java.util.List;
import org.springframework.http.HttpStatus;

/** An error response of {@code contracts/internal.yaml}. */
class InternalApiException extends RuntimeException {

    enum Code {
        VALIDATION_FAILED(HttpStatus.BAD_REQUEST),
        UNAUTHENTICATED(HttpStatus.UNAUTHORIZED),
        NOT_FOUND(HttpStatus.NOT_FOUND),
        INVALID_STATE(HttpStatus.CONFLICT),
        DUPLICATE(HttpStatus.CONFLICT),
        BUDGET_EXCEEDED(HttpStatus.UNPROCESSABLE_ENTITY);

        final HttpStatus status;

        Code(HttpStatus status) {
            this.status = status;
        }
    }

    record Detail(String field, String issue) {
    }

    private final Code code;
    private final List<Detail> details;

    InternalApiException(Code code, String message) {
        this(code, message, List.of());
    }

    private InternalApiException(Code code, String message, List<Detail> details) {
        super(message);
        this.code = code;
        this.details = details;
    }

    static InternalApiException invalid(String field, String issue) {
        return new InternalApiException(
                Code.VALIDATION_FAILED, "The request is not valid.", List.of(new Detail(field, issue)));
    }

    static InternalApiException unauthenticated() {
        return new InternalApiException(
                Code.UNAUTHENTICATED, "The token is missing, expired or not valid for this call.");
    }

    Code code() {
        return code;
    }

    List<Detail> details() {
        return details;
    }
}
