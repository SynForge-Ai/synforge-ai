package ai.synforge.common.port.fake.platform;

import ai.synforge.common.port.PortException;
import ai.synforge.common.port.TaskMessages;
import com.github.f4b6a3.uuid.UuidCreator;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** In-memory {@link TaskMessages}. {@link #reply} and {@link #addGuidance} play the user. */
public class FakeTaskMessages implements TaskMessages {

    public record Question(UUID taskId, UUID employeeId, String text) {
    }

    private final Map<UUID, Question> questions = new HashMap<>();
    private final Map<UUID, String> answers = new HashMap<>();
    private final Map<UUID, UUID> guidanceTasks = new HashMap<>();
    private final Set<UUID> consumed = new HashSet<>();

    @Override
    public synchronized UUID ask(UUID taskId, UUID employeeId, String question) {
        UUID id = UuidCreator.getTimeOrderedEpoch();
        questions.put(id, new Question(taskId, employeeId, question));
        return id;
    }

    @Override
    public synchronized Optional<String> answer(UUID taskId, UUID questionId) {
        Question question = questions.get(questionId);
        if (question == null || !question.taskId().equals(taskId)) {
            throw new PortException(PortException.Code.NOT_FOUND, "Unknown question");
        }
        return Optional.ofNullable(answers.get(questionId));
    }

    @Override
    public synchronized void markConsumed(UUID taskId, Collection<UUID> messageIds) {
        if (!messageIds.stream().allMatch(id -> taskId.equals(guidanceTasks.get(id)))) {
            throw new PortException(PortException.Code.NOT_FOUND, "Unknown guidance");
        }
        consumed.addAll(messageIds);
    }

    public synchronized void reply(UUID questionId, String answer) {
        answers.put(questionId, answer);
    }

    /** Also pass the guidance to {@link FakeRunContextReader#setSignals} for a run to see it. */
    public synchronized UUID addGuidance(UUID taskId) {
        UUID id = UuidCreator.getTimeOrderedEpoch();
        guidanceTasks.put(id, taskId);
        return id;
    }

    public synchronized boolean isConsumed(UUID messageId) {
        return consumed.contains(messageId);
    }
}
