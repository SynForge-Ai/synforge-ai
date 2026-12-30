package ai.synforge.agentclient;

import java.util.HashMap;
import java.util.Map;
import java.util.OptionalLong;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Prices per model. A model without a price is refused, because its cost could not be limited. The prices of real
 * models follow with the provider decision (D-06).
 *
 * @param prices by model name; a name with dots needs brackets, for example {@code "[model-1.5]"}
 */
@ConfigurationProperties("synforge.agents")
record AgentPrices(Map<String, Price> prices) {

    private static final long MILLION = 1_000_000;

    /** In micro-USD per million tokens. */
    record Price(long input, long output) {
        Price {
            if (input < 0 || output < 0) {
                throw new IllegalArgumentException("Prices cannot be negative");
            }
        }
    }

    AgentPrices {
        // The fake model has a price, so that budgets can be tried without a real one.
        var all = new HashMap<String, Price>(Map.of("fake", new Price(MILLION, 5 * MILLION)));
        if (prices != null) {
            all.putAll(prices);
        }
        prices = Map.copyOf(all);
    }

    /**
     * Rounded up. Empty if the model has no price.
     *
     * @throws ArithmeticException if the numbers are absurdly large
     */
    OptionalLong costMicro(String model, long inputTokens, long outputTokens) {
        Price price = prices.get(model);
        if (price == null) {
            return OptionalLong.empty();
        }
        long total = Math.addExact(
                Math.multiplyExact(price.input(), inputTokens), Math.multiplyExact(price.output(), outputTokens));
        return OptionalLong.of(Math.ceilDiv(total, MILLION));
    }
}
