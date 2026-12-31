package ai.synforge.runner;

/** The sandbox itself failed. This says nothing about the command, which must not count as run. */
class SandboxException extends RuntimeException {

    SandboxException(String message) {
        super(message);
    }

    SandboxException(String message, Throwable cause) {
        super(message, cause);
    }
}
