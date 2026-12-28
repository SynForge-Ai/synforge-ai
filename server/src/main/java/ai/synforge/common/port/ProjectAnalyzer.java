package ai.synforge.common.port;

import com.fasterxml.jackson.annotation.JsonValue;
import java.io.InputStream;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Analyses a repository archive inside a credential-free sandbox and produces a briefing.
 * Implemented by execution; consumed by {@code project/}.
 */
public interface ProjectAnalyzer {

    /**
     * @param archive gzipped tar of the target commit; caller closes the stream
     * @param buildCommand optional build command override (null to auto-detect)
     * @param testCommand optional test command override (null to auto-detect)
     */
    AnalysisResult analyze(InputStream archive, String buildCommand, String testCommand);

    enum CheckOutcome {
        PASSED, FAILED, NOT_RUN;

        @JsonValue
        public String value() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    record KeyArea(String path, String purpose) {
        public KeyArea {
            Objects.requireNonNull(path, "path");
            Objects.requireNonNull(purpose, "purpose");
        }
    }

    record AnalysisResult(
            String summary,
            List<KeyArea> keyAreas,
            CheckOutcome buildResult,
            CheckOutcome testResult,
            List<String> limitations) {
        public AnalysisResult {
            Objects.requireNonNull(summary, "summary");
            keyAreas = List.copyOf(keyAreas);
            Objects.requireNonNull(buildResult, "buildResult");
            Objects.requireNonNull(testResult, "testResult");
            limitations = List.copyOf(limitations);
        }
    }
}
