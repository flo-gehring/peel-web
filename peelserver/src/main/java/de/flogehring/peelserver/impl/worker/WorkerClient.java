package de.flogehring.peelserver.impl.worker;

import de.flogehring.peel.analysis.AnalysisResult;
import de.flogehring.peelserver.api.data.scripts.BlockDefinition;
import de.flogehring.peelserver.api.data.template.DocumentPreviewResponse;
import de.flogehring.peelserver.impl.documenttemplates.Document;
import de.flogehring.peelserver.impl.monitoring.OperationMetrics;
import de.flogehring.peelserver.impl.monitoring.OperationMetrics.Failure;
import de.flogehring.peelserver.impl.monitoring.OperationMetrics.Unavailable;
import de.flogehring.peelserver.impl.run.BindingInputException;
import de.flogehring.peelserver.impl.run.ExpectedBinding;
import de.flogehring.peelserver.impl.run.ComputeMode;
import de.flogehring.peelserver.impl.run.PeelExecutionService;
import jakarta.annotation.PreDestroy;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.channels.SocketChannel;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static de.flogehring.peelserver.impl.worker.WorkerProtocol.*;

@Component
@Profile("prod")
public class WorkerClient {
    private final UnixDomainSocketAddress address;
    private final OperationMetrics metrics;
    private final Semaphore slots = new Semaphore(MAX_CALLS);
    private final ScheduledThreadPoolExecutor deadlines = new ScheduledThreadPoolExecutor(
            1, Thread.ofPlatform().daemon().name("peel-worker-socket-timeout").factory());

    public WorkerClient(@Value("${peel.worker.socket}") String socketPath, OperationMetrics metrics) {
        if (socketPath.isBlank()) throw new IllegalArgumentException("The worker socket path is required");
        this.address = UnixDomainSocketAddress.of(socketPath);
        this.metrics = metrics;
        deadlines.setRemoveOnCancelPolicy(true);
    }

    public PeelExecutionService.Result executeWithWorker(String source, Map<String, Object> bindings) {
        return call(Operation.SCRIPT, new Script(source, bindings), PeelExecutionService.Result.class);
    }

    public AnalysisResult analyzeWithWorker(String script, List<ExpectedBinding> bindings) {
        return call(Operation.ANALYSIS, new Source(script, bindings), AnalysisResult.class);
    }

    public PeelExecutionService.Result executePlayground(String script, Map<String, Object> bindings, ComputeMode mode) {
        return call(Operation.PLAYGROUND_SCRIPT, new PlaygroundScript(script, bindings, mode), PeelExecutionService.Result.class);
    }

    public AnalysisResult analyzePlayground(String script, List<ExpectedBinding> bindings, ComputeMode mode) {
        return call(Operation.PLAYGROUND_ANALYSIS, new PlaygroundSource(script, bindings, mode), AnalysisResult.class);
    }

    public List<BlockDefinition> findBlocksWithWorker(String script, List<ExpectedBinding> bindings) {
        return call(Operation.BLOCKS, new Source(script, bindings), Blocks.class).blocks();
    }

    public DocumentPreviewResponse pdf(Document document, Map<String, Object> bindings) {
        return call(Operation.PDF, new Pdf(document, bindings), DocumentPreviewResponse.class);
    }

    private <T> T call(Operation operation, Object input, Class<T> type) {
        if (!slots.tryAcquire()) {
            throw report(operation, Failure.WORKER_BUSY, "Execution worker is busy. Try again shortly.");
        }
        var timedOut = new AtomicBoolean();
        try (var socket = SocketChannel.open(StandardProtocolFamily.UNIX)) {
            var timeout = deadlines.schedule(() -> {
                timedOut.set(true);
                close(socket);
            }, SOCKET_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
            try {
                socket.connect(address);
                write(socket, new Request(operation, JSON.valueToTree(input), MDC.get("requestId"), MDC.get("jobId")));
                var response = read(socket, Response.class);
                if (response.error() != null) throw failure(operation, response.error());
                return JSON.treeToValue(response.result(), type);
            } finally {
                timeout.cancel(false);
            }
        } catch (IOException exception) {
            var failure = timedOut.get() ? Failure.WORKER_TIMEOUT : Failure.WORKER_UNAVAILABLE;
            throw report(operation, failure, "Execution worker is unavailable. Try again shortly.");
        } finally {
            slots.release();
        }
    }

    private RuntimeException failure(Operation operation, WorkerProtocol.Failure failure) {
        if (failure.status() == 400) {
            if ("render_failed".equals(failure.code())) return new OperationMetrics.RenderFailure(failure.message(), null);
            if (failure.details() == null) return new IllegalArgumentException(failure.message());
            return new BindingInputException(failure.code(), failure.message(), failure.details());
        }
        if (failure.status() == 503) {
            if ("worker_busy".equals(failure.code())) return report(operation, Failure.WORKER_BUSY, failure.message());
            return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, failure.message());
        }
        if (operation == Operation.PDF) return new OperationMetrics.RenderExecutionFailure();
        return new IllegalStateException("Execution worker could not complete the request");
    }

    private Unavailable report(Operation operation, Failure failure, String message) {
        if (failure != Failure.WORKER_BUSY) metrics.infrastructureFailure(failure);
        metrics.failure("worker_" + operation.name().toLowerCase(Locale.ROOT), failure);
        return new Unavailable(failure, message);
    }

    @PreDestroy
    void stop() {
        deadlines.shutdownNow();
    }
}
