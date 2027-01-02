package ai.synforge.common;

import ai.synforge.common.ApiError.ApiException;
import ai.synforge.common.ApiError.Code;
import ai.synforge.common.ApiError.Detail;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Global exception handler for public/platform REST endpoints, producing {@link ApiError} payloads (§14.4).
 * Scoped away from {@code ai.synforge.agentclient} so {@code /internal/**} keeps its own contract.
 */
@RestControllerAdvice(basePackages = {
    "ai.synforge.common",
    "ai.synforge.security",
    "ai.synforge.identity",
    "ai.synforge.github",
    "ai.synforge.project",
    "ai.synforge.employee",
    "ai.synforge.task",
    "ai.synforge.contract",
    "ai.synforge.review",
    "ai.synforge.controlroom",
    "ai.synforge.notification",
    "ai.synforge.usage",
    "ai.synforge.events",
    "ai.synforge.byok",
    "ai.synforge.freetrial"
})
public class ErrorHandler {

    private static final Logger log = LoggerFactory.getLogger(ErrorHandler.class);
    public static final String REQUEST_ID_ATTR = "synforge.requestId";

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiError> handleApiException(ApiException ex, HttpServletRequest request) {
        return build(ex.code(), ex.getMessage(), ex.details(), request);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException ex, HttpServletRequest request) {
        List<Detail> details = ex.getBindingResult().getFieldErrors().stream()
                .map(err -> new Detail(
                        err.getField(),
                        err.getDefaultMessage() == null ? "invalid value" : err.getDefaultMessage()))
                .toList();
        return build(Code.VALIDATION_FAILED, "Request validation failed.", details, request);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiError> handleConstraintViolation(
            ConstraintViolationException ex, HttpServletRequest request) {
        List<Detail> details = ex.getConstraintViolations().stream()
                .map(v -> new Detail(v.getPropertyPath().toString(), v.getMessage()))
                .toList();
        return build(Code.VALIDATION_FAILED, "Request validation failed.", details, request);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> handleUnreadableBody(
            HttpMessageNotReadableException ex, HttpServletRequest request) {
        return build(
                Code.VALIDATION_FAILED,
                "Malformed request body.",
                List.of(new Detail("body", "must be valid JSON")),
                request);
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    public ResponseEntity<ApiError> handleMissingHeader(
            MissingRequestHeaderException ex, HttpServletRequest request) {
        return build(
                Code.VALIDATION_FAILED,
                "Missing required header.",
                List.of(new Detail(ex.getHeaderName(), "header is required")),
                request);
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiError> handleMissingParam(
            MissingServletRequestParameterException ex, HttpServletRequest request) {
        return build(
                Code.VALIDATION_FAILED,
                "Missing required query parameter.",
                List.of(new Detail(ex.getParameterName(), "parameter is required")),
                request);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiError> handleTypeMismatch(
            MethodArgumentTypeMismatchException ex, HttpServletRequest request) {
        return build(
                Code.VALIDATION_FAILED,
                "Invalid parameter value.",
                List.of(new Detail(ex.getName(), "invalid format")),
                request);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiError> handleNotFound(NoResourceFoundException ex, HttpServletRequest request) {
        return build(Code.NOT_FOUND, "Resource not found.", List.of(), request);
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiError> handleUnauthenticated(AuthenticationException ex, HttpServletRequest request) {
        return build(Code.UNAUTHENTICATED, "Authentication required.", List.of(), request);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiError> handleForbidden(AccessDeniedException ex, HttpServletRequest request) {
        return build(Code.FORBIDDEN, "You do not have permission to perform this action.", List.of(), request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleUnexpected(Exception ex, HttpServletRequest request) {
        String requestId = resolveRequestId(request);
        log.error("Unhandled exception for requestId={}", requestId, ex);
        return ResponseEntity.status(Code.INTERNAL_ERROR.status)
                .body(ApiError.of(Code.INTERNAL_ERROR, "An unexpected internal error occurred.", List.of(), requestId));
    }

    public static String resolveRequestId(HttpServletRequest request) {
        if (request != null) {
            Object attr = request.getAttribute(REQUEST_ID_ATTR);
            if (attr instanceof String s && !s.isBlank()) {
                return s;
            }
        }
        return Ids.newId().toString();
    }

    private static ResponseEntity<ApiError> build(
            Code code, String message, List<Detail> details, HttpServletRequest request) {
        return ResponseEntity.status(code.status)
                .body(ApiError.of(code, message, details, resolveRequestId(request)));
    }
}
