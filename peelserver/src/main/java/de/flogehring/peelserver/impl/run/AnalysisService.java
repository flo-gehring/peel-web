package de.flogehring.peelserver.impl.run;

import de.flogehring.peel.analysis.AnalysisResult;
import de.flogehring.peel.analysis.DiagnosticSeverity;
import de.flogehring.peel.analysis.PeelAnalysis;
import de.flogehring.peel.analysis.ProvidedSymbol;
import de.flogehring.peel.analysis.SymbolKind;
import de.flogehring.peel.convenience.RuntimeFactory;
import de.flogehring.peel.core.lang.BlockCatalog;
import de.flogehring.peelserver.api.data.scripts.AnalyzeRequest;
import de.flogehring.peelserver.api.data.scripts.BlockDefinition;
import de.flogehring.peelserver.impl.monitoring.OperationMetrics;
import de.flogehring.peelserver.impl.worker.WorkerClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.concurrent.Semaphore;
import java.util.function.Supplier;

@Service
public class AnalysisService {
    private final Semaphore analysisSlots = new Semaphore(2);
    private final Semaphore publicSlots = new Semaphore(1);
    private WorkerClient remoteWorker;

    @Autowired(required = false)
    void useWorker(WorkerClient worker) {
        this.remoteWorker = worker;
    }

    public AnalysisResult analyze(AnalyzeRequest request) {
        return analyze(request.script(), request.expectedBindings());
    }

    public AnalysisResult analyze(String script, List<ExpectedBinding> bindings) {
        if (remoteWorker != null) {
            return remoteWorker.analyzeWithWorker(script, bindings);
        }
        return withLocalAnalysisSlot(() -> analyzeInCurrentThread(script, bindings));
    }

    public AnalysisResult analyzePlayground(String script, List<ExpectedBinding> bindings, ComputeMode mode) {
        if (!mode.isPlayground()) throw new IllegalArgumentException("Playground mode required");
        if (remoteWorker != null) return remoteWorker.analyzePlayground(script, bindings, mode);
        boolean publicAnalysis = mode == ComputeMode.PUBLIC_PLAYGROUND;
        if (publicAnalysis && !publicSlots.tryAcquire())
            throw new OperationMetrics.Unavailable(OperationMetrics.Failure.WORKER_BUSY, "Script analysis is busy. Try again shortly.");
        try {
            return withLocalAnalysisSlot(() -> {
                var output = ChildComputeProcess.run(new PlaygroundAnalysisWorker.Input(script, bindings, mode.outputLimit()),
                        PlaygroundAnalysisWorker.Output.class, PlaygroundAnalysisWorker.class, "--peel-analysis-worker",
                        mode.analysisDeadline(), mode.outputLimit(), "analysis");
                if (output.code() != null) throw new BindingInputException(output.code(), output.message(), output.details());
                return output.result();
            });
        } finally {
            if (publicAnalysis) publicSlots.release();
        }
    }

    public List<BlockDefinition> blocks(String script, List<ExpectedBinding> bindings) {
        if (remoteWorker != null) {
            return remoteWorker.findBlocksWithWorker(script, bindings);
        }
        return withLocalAnalysisSlot(() -> findBlocksInCurrentThread(script, bindings));
    }

    private List<BlockDefinition> findBlocksInCurrentThread(String script, List<ExpectedBinding> bindings) {
        if (!script.isBlank()) {
            var error = analyzeInCurrentThread(script, bindings).diagnostics().stream()
                    .filter(diagnostic -> diagnostic.severity() == DiagnosticSeverity.ERROR).findFirst();
            if (error.isPresent()) throw new IllegalArgumentException(error.get().message());
        }
        return BlockCatalog.analyze(PeelExecutionService.parseScript(script)).blocks().stream()
                .map(block -> new BlockDefinition(block.name(), block.parentName(), block.reachableBlocks())).toList();
    }

    private AnalysisResult analyzeInCurrentThread(String script, List<ExpectedBinding> bindings) {
        var limits = ComputeMode.PROJECT.inputLimits();
        limits.validate(script, bindings, field -> new IllegalArgumentException(switch (field) {
            case SOURCE -> "PEEL scripts can contain at most 65,536 characters";
            case EXPECTED_COUNT -> "Analysis can accept at most 256 expected bindings";
            case EXPECTED_TEXT -> "Expected binding names and descriptions can contain at most 65,536 characters in total";
        }));
        return PeelAnalysis.analyze(script, bindings.stream()
                .map(binding -> new ProvidedSymbol(binding.name(), SymbolKind.VARIABLE, binding.description(), -1)).toList(),
                RuntimeFactory.defaultSymbols());
    }

    private <T> T withLocalAnalysisSlot(Supplier<T> operation) {
        if (!analysisSlots.tryAcquire()) {
            throw new OperationMetrics.Unavailable(OperationMetrics.Failure.WORKER_BUSY,
                    "Script analysis is busy. Try again shortly.");
        }
        try {
            return operation.get();
        } catch (StackOverflowError error) {
            throw new BindingInputException("analysis_resource_limit", "PEEL script is too deeply nested to analyze.", Map.of());
        } finally {
            analysisSlots.release();
        }
    }
}
