package ai.synforge.common.port;

import static ai.synforge.common.port.PortAssertions.assertRefused;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import ai.synforge.common.port.InternalIdempotency.Response;
import ai.synforge.common.port.InternalIdempotency.Scope;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/** Every {@link InternalIdempotency} must pass this. */
public abstract class InternalIdempotencyContractTest {

    protected abstract InternalIdempotency idempotency();

    private final Scope scope = Scope.run(UUID.randomUUID());
    private final AtomicInteger calls = new AtomicInteger();

    private Response count() {
        return new Response(200, "{\"call\": " + calls.incrementAndGet() + "}");
    }

    private Response execute(Scope scope, String key, String hash) {
        return idempotency().execute(scope, key, hash, this::count);
    }

    @Test
    void runsOnceAndRepeatsTheResponse() {
        Response first = execute(scope, "k", "h");

        assertThat(first.statusCode()).isEqualTo(200);
        assertThat(execute(scope, "k", "h")).isEqualTo(first);
        assertThat(calls).hasValue(1);
    }

    @Test
    void repeatsAResponseWithoutABody() {
        Response noContent = new Response(204, null);

        assertThat(idempotency().execute(scope, "k", "h", () -> noContent)).isEqualTo(noContent);
        assertThat(execute(scope, "k", "h")).isEqualTo(noContent);
        assertThat(calls).hasValue(0);
    }

    @Test
    void refusesAKeyReusedForAnotherRequest() {
        execute(scope, "k", "h");

        assertRefused(PortException.Code.DUPLICATE, () -> execute(scope, "k", "other"));
        assertThat(calls).hasValue(1);
    }

    @Test
    void keepsKeysAndScopesApart() {
        UUID id = UUID.randomUUID();
        execute(Scope.run(id), "k", "h");
        execute(Scope.run(id), "k2", "h");
        execute(Scope.service(id), "k", "h");
        execute(Scope.run(UUID.randomUUID()), "k", "other");

        assertThat(calls).hasValue(4);
    }

    @Test
    void storesNothingWhenTheActionFails() {
        assertThatIllegalStateException().isThrownBy(() -> idempotency().execute(scope, "k", "h", () -> {
            throw new IllegalStateException("boom");
        }));

        assertThat(execute(scope, "k", "h").statusCode()).isEqualTo(200);
        assertThat(calls).hasValue(1);
    }

    @Test
    void runsOnceForParallelCalls() throws Exception {
        List<Future<Response>> results = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(8)) {
            for (int i = 0; i < 24; i++) {
                results.add(pool.submit(() -> execute(scope, "k", "h")));
            }
        }
        Response first = results.get(0).get();
        for (Future<Response> result : results) {
            assertThat(result.get()).isEqualTo(first);
        }
        assertThat(calls).hasValue(1);
    }
}
