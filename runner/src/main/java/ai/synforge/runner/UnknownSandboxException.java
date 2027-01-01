package ai.synforge.runner;

/** The sandbox never existed or is gone. */
class UnknownSandboxException extends SandboxException {

    UnknownSandboxException() {
        super("Unknown sandbox");
    }
}
