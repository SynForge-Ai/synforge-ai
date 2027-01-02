package ai.synforge.runner;

import ai.synforge.runner.ExecService.ExecResult;
import ai.synforge.runner.ExecService.Stack;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.time.Duration;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** The runner API, {@code contracts/runner.yaml}. */
@RestController
@RequestMapping("/sandboxes")
class SandboxController {

    record CreateRequest(Stack stack) {
    }

    record Created(UUID id) {
    }

    record ExecRequest(String command, int timeoutSeconds) {
    }

    record ExecResponse(
            Integer exitCode, boolean timedOut, boolean sandboxLost, String output, boolean truncated,
            long totalBytes, long durationMs) {
    }

    record Error(String message) {
    }

    private static final Logger log = LoggerFactory.getLogger(SandboxController.class);

    private final ExecService service;

    SandboxController(ExecService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Created create(@RequestBody CreateRequest request) {
        if (request.stack() == null) {
            throw new IllegalArgumentException("stack is required");
        }
        return new Created(service.create(request.stack()));
    }

    @PutMapping("/{id}/files")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void upload(@PathVariable UUID id, HttpServletRequest request) throws IOException {
        service.upload(id, request.getInputStream());
    }

    @PostMapping("/{id}/exec")
    ExecResponse exec(@PathVariable UUID id, @RequestBody ExecRequest request) {
        ExecResult result = service.exec(id, request.command(), Duration.ofSeconds(request.timeoutSeconds()));
        return new ExecResponse(
                result.exitCode(), result.timedOut(), result.sandboxLost(), result.output().text(),
                result.output().truncated(), result.output().totalBytes(), result.durationMs());
    }

    @GetMapping("/{id}/diff")
    ResponseEntity<byte[]> diff(@PathVariable UUID id) {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_OCTET_STREAM).body(service.diff(id));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void destroy(@PathVariable UUID id) {
        service.destroy(id);
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    ResponseEntity<Error> unreadable(Exception e) {
        return error(HttpStatus.BAD_REQUEST, "The request is not valid");
    }

    @ExceptionHandler
    ResponseEntity<Error> invalid(IllegalArgumentException e) {
        return error(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    @ExceptionHandler
    ResponseEntity<Error> unknown(UnknownSandboxException e) {
        return error(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler
    ResponseEntity<Error> conflict(IllegalStateException e) {
        return error(HttpStatus.CONFLICT, e.getMessage());
    }

    @ExceptionHandler
    ResponseEntity<Error> noPatch(DiffException e) {
        return error(HttpStatus.UNPROCESSABLE_ENTITY, e.getMessage());
    }

    @ExceptionHandler
    ResponseEntity<Error> unavailable(SandboxException e) {
        log.error("A sandbox failed", e);
        return error(HttpStatus.SERVICE_UNAVAILABLE, "The sandbox is not available");
    }

    private static ResponseEntity<Error> error(HttpStatus status, String message) {
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON).body(new Error(message));
    }
}
