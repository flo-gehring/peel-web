package de.flogehring.peelserver.impl.run;

import de.flogehring.peel.analysis.AnalysisResult;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/** Analysis of untrusted playground source has its own hard process deadline. */
public final class PlaygroundAnalysisWorker {
    record Input(String script, List<ExpectedBinding> expectedBindings, long outputLimit) {}
    record Output(AnalysisResult result, String code, String message, Map<String, Object> details) {}

    public static void main(String[] args) throws IOException {
        try {
            var input = ChildComputeProcess.JSON.readValue(Path.of(args[0]).toFile(), Input.class);
            Output output;
            try {
                output = new Output(new AnalysisService().analyze(input.script(), input.expectedBindings()), null, null, Map.of());
            } catch (BindingInputException exception) {
                output = new Output(null, exception.code(), exception.getMessage(), exception.details());
            } catch (IllegalArgumentException exception) {
                output = new Output(null, "bad_request", exception.getMessage(), Map.of());
            }
            ChildComputeProcess.writeBounded(Path.of(args[1]), output, input.outputLimit());
        } catch (OutOfMemoryError | StackOverflowError | ChildComputeProcess.OutputLimitException exception) {
            Runtime.getRuntime().halt(ChildComputeProcess.RESOURCE_LIMIT_EXIT);
        }
    }
}
