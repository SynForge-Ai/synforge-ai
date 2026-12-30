package ai.synforge.agentclient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import ai.synforge.agentclient.AgentPrices.Price;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AgentPricesTest {

    private final AgentPrices prices = new AgentPrices(Map.of("m", new Price(300, 1_500_000)));

    @Test
    void roundsUp() {
        assertThat(prices.costMicro("m", 0, 0)).hasValue(0);
        assertThat(prices.costMicro("m", 1, 0)).hasValue(1);
        assertThat(prices.costMicro("m", 1_000_000, 2)).hasValue(303);
        assertThat(prices.costMicro("fake", 10, 2)).hasValue(20);
    }

    @Test
    void hasNoPriceForUnknownModels() {
        assertThat(prices.costMicro("other", 1, 1)).isEmpty();
        assertThat(new AgentPrices(null).costMicro("m", 1, 1)).isEmpty();
    }

    @Test
    void doesNotOverflow() {
        assertThatExceptionOfType(ArithmeticException.class)
                .isThrownBy(() -> prices.costMicro("m", Long.MAX_VALUE, 1));
    }
}
