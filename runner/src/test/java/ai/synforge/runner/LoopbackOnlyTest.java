package ai.synforge.runner;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import java.net.InetAddress;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.web.ServerProperties;
import org.springframework.mock.env.MockEnvironment;

class LoopbackOnlyTest {

    @Test
    void refusesOtherAddressesOutsideLocalAndCi() throws Exception {
        for (String address : new String[] {null, "0.0.0.0", "10.0.0.5", "::"}) {
            assertThatIllegalStateException().as(address).isThrownBy(() -> start(address, "production"));
            assertThatIllegalStateException().as(address).isThrownBy(() -> start(address));
            assertThatCode(() -> start(address, "local")).doesNotThrowAnyException();
            assertThatCode(() -> start(address, "ci")).doesNotThrowAnyException();
        }
    }

    @Test
    void acceptsLoopbackEverywhere() {
        for (String address : new String[] {"127.0.0.1", "::1"}) {
            assertThatCode(() -> start(address, "production")).doesNotThrowAnyException();
        }
    }

    private static void start(String address, String... profiles) throws Exception {
        var server = new ServerProperties();
        server.setAddress(address == null ? null : InetAddress.getByName(address));
        var environment = new MockEnvironment();
        environment.setActiveProfiles(profiles);
        new LoopbackOnly(server, environment);
    }
}
