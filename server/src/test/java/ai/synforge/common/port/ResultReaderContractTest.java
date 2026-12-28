package ai.synforge.common.port;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Contract tests for {@link ResultReader}. Both the fake and real implementation extend this class. */
public abstract class ResultReaderContractTest {

    protected abstract ResultReader reader();

    protected abstract UUID taskWithResult(ResultReader.TaskResult result);

    @Test
    void returnsEmptyWhenTaskHasNoResult() {
        assertThat(reader().read(UUID.randomUUID())).isEmpty();
    }

    @Test
    void returnsStoredResultWithChecksAndDiff() {
        ResultReader.TaskResult expected = new ResultReader.TaskResult(
                "Added email validation",
                "head-sha-1",
                1,
                "diff --git a/A.java b/A.java",
                java.util.List.of(new ResultReader.ChangedFile("A.java", 5, 1)),
                java.util.List.of(
                        new ResultReader.CheckItem("test", "passed", null),
                        new ResultReader.CheckItem("dependency_audit", "not_run", "No feed")),
                java.util.List.of("1 item not verified"),
                null);
        UUID taskId = taskWithResult(expected);

        assertThat(reader().read(taskId)).contains(expected);
    }
}
