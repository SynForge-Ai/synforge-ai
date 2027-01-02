package ai.synforge.runner;

import java.net.InetAddress;
import org.springframework.boot.autoconfigure.web.ServerProperties;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/**
 * Callers are not authenticated until mutual TLS exists (D-15). Until then, startup fails if other machines could
 * connect, except with profile {@code local} or {@code ci}.
 */
@Component
class LoopbackOnly {

    LoopbackOnly(ServerProperties server, Environment environment) {
        // No address means all network interfaces.
        InetAddress address = server.getAddress();
        boolean loopback = address != null && address.isLoopbackAddress();
        if (!loopback && !environment.acceptsProfiles(Profiles.of("local", "ci"))) {
            throw new IllegalStateException(
                    "server.address must be a loopback address, because the runner does not authenticate its callers");
        }
    }
}
