package ai.synforge.common.port.fake.platform;

import ai.synforge.common.port.InternalIdempotency;
import ai.synforge.common.port.PortException;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/** In-memory {@link InternalIdempotency}. It runs one action at a time and cannot roll an action back. */
public class FakeInternalIdempotency implements InternalIdempotency {

    private record Id(Scope scope, String key) {
    }

    private record Stored(String requestHash, Response response) {
    }

    private final Map<Id, Stored> responses = new HashMap<>();

    @Override
    public synchronized Response execute(Scope scope, String key, String requestHash, Supplier<Response> action) {
        Id id = new Id(scope, key);
        Stored stored = responses.get(id);
        if (stored == null) {
            stored = new Stored(requestHash, action.get());
            responses.put(id, stored);
        } else if (!stored.requestHash().equals(requestHash)) {
            throw new PortException(PortException.Code.DUPLICATE, "The key was used with another request");
        }
        return stored.response();
    }
}
