package ai.synforge.common.port.fake.execution;

import ai.synforge.common.port.ProjectAnalyzer;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

public class FakeProjectAnalyzer implements ProjectAnalyzer {

    private static final AnalysisResult DEFAULT_RESULT = new AnalysisResult(
            "Sample repository analysed by FakeProjectAnalyzer.",
            List.of(new KeyArea("pom.xml", "Build configuration")),
            CheckOutcome.PASSED,
            CheckOutcome.NOT_RUN,
            List.of("No tests configured in fake analysis"));

    private final AtomicReference<AnalysisResult> nextResult = new AtomicReference<>(DEFAULT_RESULT);

    public void setResult(AnalysisResult result) {
        nextResult.set(result);
    }

    @Override
    public AnalysisResult analyze(InputStream archive, String buildCommand, String testCommand) {
        if (archive == null) {
            throw new IllegalArgumentException("archive must not be null");
        }
        try {
            // Drain stream to mirror real archive consumption without holding credentials.
            archive.transferTo(java.io.OutputStream.nullOutputStream());
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
        return nextResult.get();
    }
}
