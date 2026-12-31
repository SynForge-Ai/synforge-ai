package ai.synforge.runner;

/** The sandbox works, but its changes cannot be returned as a patch. Trying again does not help. */
class DiffException extends RuntimeException {

    DiffException(String message) {
        super(message);
    }
}
