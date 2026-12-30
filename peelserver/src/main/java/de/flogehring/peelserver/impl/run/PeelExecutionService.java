package de.flogehring.peelserver.impl.run;

import de.flogehring.peelserver.impl.monitoring.OperationMetrics;
import de.flogehring.peel.core.lang.Program;
import de.flogehring.peel.parse.PeelGrammar;
import de.flogehring.peelserver.impl.worker.WorkerClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Semaphore;

@Service
public class PeelExecutionService {
    private static final int MAX_SCRIPT_LENGTH = 64 * 1024;
    private final long timeoutMs;
    private final PeelScriptWorker.Limits limits;
    private final Semaphore childProcessSlots;
    private final Semaphore publicSlots;
    private WorkerClient remoteWorker;

    public PeelExecutionService(
            @Value("${peel.execution.timeout:5s}") Duration timeout,
            @Value("${peel.execution.max-workers:2}") int maxWorkers,
            @Value("${peel.execution.max-steps:100000}") long maxSteps,
            @Value("${peel.execution.max-depth:64}") int maxDepth,
            @Value("${peel.execution.max-trace-units:500000}") long maxTraceUnits,
            @Value("${peel.execution.max-value-size:65536}") int maxValueSize
    ) {
        this.timeoutMs = timeout.toMillis();
        if (timeoutMs < 1 || maxWorkers < 1) {
            throw new IllegalArgumentException("Script timeout and worker count must be positive");
        }
        // Leave part of the hard deadline for worker startup, parsing and serialization.
        this.limits = new PeelScriptWorker.Limits(timeoutMs - timeoutMs / 5,
                maxSteps, maxDepth, maxTraceUnits, maxValueSize);
        this.limits.toExecutionLimits();
        this.childProcessSlots = new Semaphore(maxWorkers);
        this.publicSlots = new Semaphore(Math.min(1, maxWorkers - 1));
    }

    public record Result(Map<String, Object> trace, Map<String, Object> value, List<String> blockNames) {
    }

    @Autowired(required = false)
    void useWorker(WorkerClient worker) {
        this.remoteWorker = worker;
    }

    public Result execute(String script, Map<String, Object> bindings) {
        return execute(script, bindings, ComputeMode.PROJECT);
    }

    public Result execute(String script, Map<String, Object> bindings, ComputeMode mode) {
        requireScriptSize(script);
        if (remoteWorker != null) {
            return mode == ComputeMode.PROJECT ? remoteWorker.executeWithWorker(script, bindings)
                    : remoteWorker.executePlayground(script, bindings, mode);
        }
        boolean publicRun = mode == ComputeMode.PUBLIC_PLAYGROUND;
        if (publicRun && !publicSlots.tryAcquire()) throw busy();
        try {
            if (!childProcessSlots.tryAcquire()) throw busy();
            try {
                long deadline = mode.isPlayground() ? Math.min(timeoutMs, 5000) : timeoutMs;
                var selectedLimits = publicRun
                        ? new PeelScriptWorker.Limits(Math.min(limits.timeoutMs(), 4000), Math.min(limits.maxSteps(), 25000),
                            Math.min(limits.maxDepth(), 32), Math.min(limits.maxTraceUnits(), 100000), limits.maxValueSize())
                        : limits;
                var result = ChildComputeProcess.run(new PeelScriptWorker.Input(script, bindings, selectedLimits, mode.outputLimit()),
                        PeelScriptWorker.Output.class, PeelScriptWorker.class, "--peel-script-worker",
                        deadline, mode.outputLimit(), "script");
                if (result.errorCode() != null)
                    throw new BindingInputException(result.errorCode(), result.message(), result.details());
                return result.result();
            } finally {
                childProcessSlots.release();
            }
        } finally {
            if (publicRun) publicSlots.release();
        }
    }

    private static OperationMetrics.Unavailable busy() {
        return new OperationMetrics.Unavailable(OperationMetrics.Failure.WORKER_BUSY,
                "Script workers are busy. Try again shortly.");
    }

    public static Program parseScript(String script) {
        requireScriptSize(script);
        return PeelGrammar.parse(script);
    }

    static void requireScriptSize(String script) {
        if (script.length() > MAX_SCRIPT_LENGTH) {
            throw new IllegalArgumentException("PEEL scripts can contain at most 65,536 characters");
        }
    }
}
