package ai.synforge.agentclient;

/** The agent service refused a call, failed or could not be reached. The message never holds its answer. */
public class AgentServiceException extends RuntimeException {

    /** Codes that Python may answer with. A service that is down counts as LLM_UNAVAILABLE. */
    public enum Code {
        VALIDATION_FAILED, UNAUTHENTICATED, NOT_FOUND, INVALID_STATE, DUPLICATE, BUDGET_EXCEEDED, LLM_UNAVAILABLE,
        RUNNER_UNAVAILABLE
    }

    private final Code code;

    AgentServiceException(Code code, String message) {
        super(message);
        this.code = code;
    }

    public Code code() {
        return code;
    }

    /** Whether the same call may work later. */
    public boolean temporary() {
        return code == Code.LLM_UNAVAILABLE || code == Code.RUNNER_UNAVAILABLE;
    }
}
