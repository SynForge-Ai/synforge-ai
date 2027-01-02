package ai.synforge.agentclient;

import com.github.f4b6a3.uuid.UuidCreator;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/** The error body shared by both directions of the internal API (Reference section 14.4). */
record InternalError(Body error) {

    record Body(String code, String message, List<InternalApiException.Detail> details, String requestId) {
    }

    static InternalError of(InternalApiException e) {
        return new InternalError(new Body(
                e.code().name(), e.getMessage(), e.details(), UuidCreator.getTimeOrderedEpoch().toString()));
    }

    static ResponseEntity<InternalError> response(InternalApiException e) {
        return ResponseEntity.status(e.code().status).contentType(MediaType.APPLICATION_JSON).body(of(e));
    }
}
