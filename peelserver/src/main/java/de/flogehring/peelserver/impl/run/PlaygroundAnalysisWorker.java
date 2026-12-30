package de.flogehring.peelserver.impl.run;

import de.flogehring.peel.analysis.AnalysisResult;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/** Analysis of untrusted playground source has its own hard process deadline. */
public final class PlaygroundAnalysisWorker {
    record Input(String script, List<ExpectedBinding> expectedBindings, long outputLimit) {}
    record Output(AnalysisResult result, String code, String message) {}

    public static void main(String[] args) throws IOException {
        try {
            var input = PeelScriptWorker.JSON.readValue(Path.of(args[0]).toFile(), Input.class);
            Output output;
            try {
                output = new Output(new AnalysisService().analyze(input.script(), input.expectedBindings()), null, null);
            } catch (IllegalArgumentException exception) {
                output = new Output(null, "bad_request", exception.getMessage());
            }
            ChildComputeProcess.writeBounded(Path.of(args[1]), output, input.outputLimit());
        } catch (OutOfMemoryError | StackOverflowError exception) {
            Runtime.getRuntime().halt(PeelScriptWorker.MEMORY_LIMIT_EXIT);
        }
    }
}
