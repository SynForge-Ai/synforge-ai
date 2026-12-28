package ai.synforge.runner;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/**
 * The container runtime for sandboxes. Startup fails without gVisor ({@code runsc}), except with profile
 * {@code local}, which may also use {@code runc} (Reference section 5).
 */
@Component
public class SandboxRuntime {

    private final String name;

    public SandboxRuntime(@Value("${synforge.sandbox-runtime}") String name, Environment environment) {
        boolean local = environment.acceptsProfiles(Profiles.of("local"));
        if (!name.equals("runsc") && !(local && name.equals("runc"))) {
            throw new IllegalStateException(
                    "SANDBOX_RUNTIME must be runsc (runc is allowed only with profile local), but is '" + name + "'");
        }
        this.name = name;
    }

    public String name() {
        return name;
    }
}
