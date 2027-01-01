package ai.synforge.sandbox;

/** The runner refused a call, failed or could not be reached. The message never holds its answer. */
public class RunnerException extends RuntimeException {

    public enum Code {
        /** The request is not valid, or the archive is damaged or too large. */
        INVALID,
        /** The sandbox is unknown or already gone. */
        NOT_FOUND,
        /** The sandbox is busy, already has its files, or has none to compare. */
        CONFLICT,
        /** The changes cannot be returned as a patch, for example because they are too large. */
        NO_PATCH,
        /** The runner is down or full, or the sandbox failed. A check must then be "not run", not failed. */
        UNAVAILABLE
    }

    private final Code code;

    RunnerException(Code code, String message) {
        super(message);
        this.code = code;
    }

    public Code code() {
        return code;
    }

    /** Whether the same work may succeed later, in a new sandbox. */
    public boolean temporary() {
        return code == Code.UNAVAILABLE;
    }
}
