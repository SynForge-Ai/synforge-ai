package ai.synforge.common.port;

/** A refused port call. Codes are a subset of the API error codes (Reference 14.4). */
public class PortException extends RuntimeException {

    public enum Code {
        NOT_FOUND, FORBIDDEN, INVALID_STATE, VERSION_CONFLICT, DUPLICATE, CONTRACT_NOT_APPROVED,
        REPO_NOT_GRANTED, GITHUB_UNAVAILABLE
    }

    private final Code code;

    public PortException(Code code, String message) {
        super(message);
        this.code = code;
    }

    public Code code() {
        return code;
    }
}
