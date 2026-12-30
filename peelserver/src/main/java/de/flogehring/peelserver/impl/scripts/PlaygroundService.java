package de.flogehring.peelserver.impl.scripts;

import de.flogehring.peel.analysis.AnalysisResult;
import de.flogehring.peelserver.api.data.scripts.PlaygroundAnalyzeRequest;
import de.flogehring.peelserver.api.data.scripts.PlaygroundRunRequest;
import de.flogehring.peelserver.api.data.scripts.RunResponse;
import de.flogehring.peelserver.impl.monitoring.OperationMetrics;
import de.flogehring.peelserver.impl.run.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.function.Supplier;

/** Orchestrates the two playground compute use cases independently of HTTP and authentication. */
@Service
@RequiredArgsConstructor
class PlaygroundService {
    private final RunService runs;
    private final AnalysisService analysis;
    private final PlaygroundAdmission admission;
    private final OperationMetrics metrics;

    AnalysisResult analyze(PlaygroundAnalyzeRequest body, ComputeMode mode, String client) {
        return admitted(mode, PlaygroundAdmission.Operation.ANALYSIS, client, () -> {
            PlaygroundLimits.source(body.script(), body.expectedBindings(), mode);
            return analysis.analyzePlayground(body.script(), body.expectedBindings(), mode);
        });
    }

    RunResponse run(PlaygroundRunRequest body, ComputeMode mode, String client) {
        return admitted(mode, PlaygroundAdmission.Operation.RUN, client, () -> {
            PlaygroundLimits.source(body.script(), body.expectedBindings(), mode);
            PlaygroundLimits.bindings(body.bindings(), mode);
            return runs.run(body.script(), body.expectedBindings(), body.bindings(), mode);
        });
    }

    private <T> T admitted(ComputeMode mode, PlaygroundAdmission.Operation operation, String client, Supplier<T> action) {
        String metric = (mode == ComputeMode.PUBLIC_PLAYGROUND ? "public_playground_" : "personal_playground_")
                + operation.name().toLowerCase(java.util.Locale.ROOT);
        return metrics.measure(metric, () -> admission.execute(mode, operation, client, action));
    }
}
