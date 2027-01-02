package ai.synforge.agentclient;

import ai.synforge.agentclient.InternalApiException.Code;
import ai.synforge.common.port.InternalIdempotency;
import ai.synforge.common.port.InternalIdempotency.Response;
import ai.synforge.common.port.InternalIdempotency.Scope;
import ai.synforge.common.port.PortException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonMappingException;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * What the agent service may ask the platform ({@code contracts/internal.yaml}). Tools, checkpoints and failover
 * are not here yet: they come with the Tool Gateway (P3-03) and execution memory (P3-07).
 */
@RestController
@RequestMapping("/internal")
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
class InternalController {

    private static final Logger log = LoggerFactory.getLogger(InternalController.class);
    private static final int MAX_BODY_BYTES = 1024 * 1024;
    private static final int MAX_KEY_LENGTH = 200;

    private final InternalService service;
    private final InternalIdempotency idempotency;

    // Lazy, so that the server starts while no real implementation of the platform ports exists.
    InternalController(InternalService service, @Lazy InternalIdempotency idempotency) {
        this.service = service;
        this.idempotency = idempotency;
    }

    @PostMapping("/budget/reserve")
    ResponseEntity<String> reserve(@AuthenticationPrincipal AgentToken token, HttpServletRequest request) {
        return once(token, request, InternalApi.ReserveRequest.class, body -> service.reserve(token, body));
    }

    @PostMapping("/budget/settle")
    ResponseEntity<String> settle(@AuthenticationPrincipal AgentToken token, HttpServletRequest request) {
        return once(token, request, InternalApi.SettleRequest.class, body -> service.settle(token, body));
    }

    @PostMapping("/events")
    ResponseEntity<String> event(@AuthenticationPrincipal AgentToken token, HttpServletRequest request) {
        if (!(token instanceof AgentToken.Run run)) {
            throw InternalApiException.unauthenticated();
        }
        return once(token, request, InternalApi.AgentEvent.class, event -> {
            service.report(run, event);
            return null;
        });
    }

    /** Runs the action once per idempotency key. An action that returns null answers 204. */
    private <T> ResponseEntity<String> once(
            AgentToken token, HttpServletRequest request, Class<T> type, Function<T, Object> action) {
        String key = key(token, request);
        byte[] raw = body(request);
        T body = parse(raw, type);
        // With the path, so that a key cannot be used again for another route.
        byte[] path = (request.getRequestURI() + "\n").getBytes(StandardCharsets.UTF_8);
        String hash = HexFormat.of().formatHex(Hashes.sha256(path, raw));

        Response response = idempotency.execute(scope(token), key, hash, () -> {
            Object result = action.apply(body);
            return result == null ? new Response(204, null) : new Response(200, json(result));
        });
        var builder = ResponseEntity.status(response.statusCode());
        return response.json() == null
                ? builder.build()
                : builder.contentType(MediaType.APPLICATION_JSON).body(response.json());
    }

    private static Scope scope(AgentToken token) {
        return switch (token) {
            case AgentToken.Run run -> Scope.run(run.runId());
            case AgentToken.Service call -> Scope.service(call.tokenId());
        };
    }

    private static String key(AgentToken token, HttpServletRequest request) {
        String key = request.getHeader("Idempotency-Key");
        if (key == null || key.isBlank() || key.length() > MAX_KEY_LENGTH) {
            throw InternalApiException.invalid("Idempotency-Key", "must have 1 to " + MAX_KEY_LENGTH + " characters");
        }
        if (token instanceof AgentToken.Run run && !key.startsWith(run.runId().toString())) {
            throw InternalApiException.invalid("Idempotency-Key", "must start with the run ID");
        }
        return key;
    }

    private static byte[] body(HttpServletRequest request) {
        try {
            byte[] body = request.getInputStream().readNBytes(MAX_BODY_BYTES + 1);
            if (body.length > MAX_BODY_BYTES) {
                throw InternalApiException.invalid("body", "is too large");
            }
            return body;
        } catch (IOException e) {
            throw InternalApiException.invalid("body", "could not be read");
        }
    }

    private static <T> T parse(byte[] body, Class<T> type) {
        try {
            T value = InternalJson.MAPPER.readValue(body, type);
            if (value == null) {
                throw InternalApiException.invalid("body", "must be an object");
            }
            return value;
        } catch (IOException e) {
            if (e.getCause() instanceof InternalApiException invalid) {
                throw invalid;
            }
            // Jackson's message quotes the input, so only the place is reported.
            throw InternalApiException.invalid(place(e), "is not valid");
        }
    }

    private static String place(IOException e) {
        if (!(e instanceof JsonMappingException mapping) || mapping.getPath().isEmpty()) {
            return "body";
        }
        var place = new StringBuilder();
        for (JsonMappingException.Reference step : mapping.getPath()) {
            place.append(place.isEmpty() ? "" : ".")
                    .append(step.getFieldName() == null ? step.getIndex() : step.getFieldName());
        }
        return place.toString();
    }

    private static String json(Object value) {
        try {
            return InternalJson.MAPPER.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    @ExceptionHandler
    ResponseEntity<InternalError> refused(InternalApiException e) {
        return InternalError.response(e);
    }

    @ExceptionHandler
    ResponseEntity<InternalError> refusedByPort(PortException e) {
        Code code = switch (e.code()) {
            case NOT_FOUND -> Code.NOT_FOUND;
            case DUPLICATE -> Code.DUPLICATE;
            default -> Code.INVALID_STATE;
        };
        return InternalError.response(new InternalApiException(code, e.getMessage()));
    }

    /** The contract has no code for this. Python treats every 5xx as temporary and tries again. */
    @ExceptionHandler
    ResponseEntity<Void> failed(Exception e) {
        log.error("An internal call failed", e);
        return ResponseEntity.internalServerError().build();
    }
}
