package ai.synforge.common.port;

import com.fasterxml.jackson.annotation.JsonValue;

/** Values of {@code permission_grants.capability}. */
public enum Capability {
    REPO_READ("repo.read"),
    REPO_WRITE("repo.write"),
    COMMAND_RUN("command.run"),
    NETWORK_PACKAGES("network.packages"),
    PR_CREATE("pr.create"),
    CI_READ("ci.read");

    private final String value;

    Capability(String value) {
        this.value = value;
    }

    @JsonValue
    public String value() {
        return value;
    }
}
