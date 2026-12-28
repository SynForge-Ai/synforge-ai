package ai.synforge.common.port;

import com.fasterxml.jackson.annotation.JsonValue;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/** Who performs an action. {@code id} is null only for {@link Type#SYSTEM}. */
public record Actor(Type type, UUID id) {

    public static final Actor SYSTEM = new Actor(Type.SYSTEM, null);

    public Actor {
        Objects.requireNonNull(type, "type");
        if ((type == Type.SYSTEM) != (id == null)) {
            throw new IllegalArgumentException("Only the system actor has no id");
        }
    }

    public static Actor user(UUID userId) {
        return new Actor(Type.USER, userId);
    }

    public static Actor employee(UUID employeeId) {
        return new Actor(Type.EMPLOYEE, employeeId);
    }

    public enum Type {
        USER, EMPLOYEE, SYSTEM;

        @JsonValue
        public String value() {
            return name().toLowerCase(Locale.ROOT);
        }
    }
}
