package ai.synforge.common.port;

import static ai.synforge.common.port.PortAssertions.assertRefused;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Every {@link TaskMessages} must pass this. */
public abstract class TaskMessagesContractTest {

    protected abstract TaskMessages messages();

    protected abstract UUID task();

    /** An employee who takes part in the task. */
    protected abstract UUID employee(UUID taskId);

    /** Answers as the user. */
    protected abstract void reply(UUID taskId, UUID questionId, String answer);

    /** Adds unread guidance as the user. */
    protected abstract UUID addGuidance(UUID taskId);

    protected abstract boolean isConsumed(UUID messageId);

    @Test
    void returnsTheAnswerOnceGiven() {
        UUID task = task();
        UUID question = messages().ask(task, employee(task), "Which status code?");
        assertThat(messages().answer(task, question)).isEmpty();

        reply(task, question, "400");
        assertThat(messages().answer(task, question)).contains("400");
        assertRefused(PortException.Code.NOT_FOUND, () -> messages().answer(task(), question));
    }

    @Test
    void marksGuidanceAsRead() {
        UUID task = task();
        UUID read = addGuidance(task);
        UUID unread = addGuidance(task);

        messages().markConsumed(task, List.of(read));
        messages().markConsumed(task, List.of(read));

        assertThat(isConsumed(read)).isTrue();
        assertThat(isConsumed(unread)).isFalse();
    }

    @Test
    void marksNothingIfOneMessageBelongsToAnotherTask() {
        UUID task = task();
        UUID own = addGuidance(task);
        UUID foreign = addGuidance(task());

        assertRefused(PortException.Code.NOT_FOUND, () -> messages().markConsumed(task, List.of(own, foreign)));
        assertThat(isConsumed(own)).isFalse();
        assertThat(isConsumed(foreign)).isFalse();
    }
}
