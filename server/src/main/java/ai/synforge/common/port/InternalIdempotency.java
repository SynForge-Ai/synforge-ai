package ai.synforge.common.port;

import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Makes calls from the agent service to {@code /internal/*} safe to repeat. Tool calls do not use it: their keys
 * are stored with the tool call.
 */
public interface InternalIdempotency {

    /**
     * Runs the action once per scope and key, and returns its response to every repeated call.
     *
     * <p>The action and its stored response share one transaction. If the action throws, nothing is stored and the
     * call can be repeated. A call that arrives while the first is still running waits for its response. The action
     * must therefore only change the database; an outside effect could not be rolled back.
     *
     * @param requestHash hash of the request body
     * @throws PortException DUPLICATE if the key was already used with another request hash
     */
    Response execute(Scope scope, String key, String requestHash, Supplier<Response> action);

    /** The caller, taken from its verified token and never from the request. */
    record Scope(String value) {
        public Scope {
            Objects.requireNonNull(value, "value");
        }

        public static Scope run(UUID runId) {
            return new Scope("run:" + runId);
        }

        /** A contract draft or briefing, which has no run (D-18). */
        public static Scope service(UUID tokenId) {
            return new Scope("svc:" + tokenId);
        }
    }

    /** @param json null if the response has no body */
    record Response(int statusCode, String json) {
    }
}
