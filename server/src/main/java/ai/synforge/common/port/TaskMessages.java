package ai.synforge.common.port;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

/** Messages between an employee and the user. */
public interface TaskMessages {

    /** Posts an {@code ask_user} question and returns its message ID. */
    UUID ask(UUID taskId, UUID employeeId, String question);

    /** Needed to resume a run with the user's answer (C10). Empty until the user answers. */
    Optional<String> answer(UUID taskId, UUID questionId);

    /**
     * Marks guidance as read once it is saved in the checkpoint. Repeating it changes nothing.
     *
     * @throws PortException NOT_FOUND if a message is not guidance of this task; then none is marked
     */
    void markConsumed(UUID taskId, Collection<UUID> messageIds);
}
