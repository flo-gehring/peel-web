package de.flogehring.peelserver.impl.worker;

import de.flogehring.peel.run.exceptions.PeelException;
import de.flogehring.peelserver.impl.documenttemplates.DocumentTemplateRenderService;
import de.flogehring.peelserver.impl.monitoring.OperationMetrics;
import de.flogehring.peelserver.impl.run.AnalysisService;
import de.flogehring.peelserver.impl.run.BindingInputException;
import de.flogehring.peelserver.impl.run.PeelExecutionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

import static de.flogehring.peelserver.impl.worker.WorkerProtocol.*;

public final class WorkerServer {
    private static final Logger LOG = LoggerFactory.getLogger(WorkerServer.class);

    private final PeelExecutionService execution;
    private final AnalysisService analysis;
    private final DocumentTemplateRenderService renderer;

    private WorkerServer(PeelExecutionService execution, AnalysisService analysis, DocumentTemplateRenderService renderer) {
        this.execution = execution;
        this.analysis = analysis;
        this.renderer = renderer;
    }

    public static void run(Path socketPath) throws IOException {
        // Register only compute services. No web server, storage clients or database configuration are started.
        try (var context = new SpringApplicationBuilder(
                PeelExecutionService.class, AnalysisService.class, DocumentTemplateRenderService.class)
                .web(WebApplicationType.NONE).logStartupInfo(false).run()) {
            new WorkerServer(context.getBean(PeelExecutionService.class), context.getBean(AnalysisService.class),
                    context.getBean(DocumentTemplateRenderService.class)).listen(socketPath);
        }
    }

    private void listen(Path socketPath) throws IOException {
        try (var server = ServerSocketChannel.open(StandardProtocolFamily.UNIX);
             var requests = Executors.newVirtualThreadPerTaskExecutor();
             var deadlines = new ScheduledThreadPoolExecutor(1)) {
            deadlines.setRemoveOnCancelPolicy(true);
            Files.deleteIfExists(socketPath);
            server.bind(UnixDomainSocketAddress.of(socketPath));
            Files.setPosixFilePermissions(socketPath, PosixFilePermissions.fromString("rw-rw----"));
            LOG.info("Execution worker listening");
            var slots = new Semaphore(MAX_CALLS);
            while (!Thread.currentThread().isInterrupted()) {
                var socket = server.accept();
                if (!slots.tryAcquire()) {
                    close(socket);
                    continue;
                }
                requests.submit(() -> {
                    try {
                        handle(socket, deadlines);
                    } finally {
                        slots.release();
                    }
                });
            }
        } finally {
            Files.deleteIfExists(socketPath);
        }
    }

    private void handle(SocketChannel socket, ScheduledThreadPoolExecutor deadlines) {
        try (socket) {
            var ioDeadline = deadlines.schedule(() -> close(socket), SOCKET_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
            try {
                var request = read(socket, Request.class);
                var executionDeadline = deadlines.schedule(() -> {
                    LOG.error("worker_timeout operation={} requestId={} jobId={}",
                            request.operation(), request.requestId(), request.jobId());
                    // This runs only in the worker container. Restarting it also stops stuck computation.
                    Runtime.getRuntime().halt(1);
                }, TASK_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
                try {
                    write(socket, response(request));
                } finally {
                    executionDeadline.cancel(false);
                }
            } finally {
                ioDeadline.cancel(false);
            }
        } catch (IOException | RuntimeException exception) {
            LOG.debug("Worker connection ended ({})", exception.getClass().getSimpleName());
        }
    }

    private Response response(Request request) {
        try {
            Object result = switch (request.operation()) {
                case SCRIPT -> {
                    var input = JSON.treeToValue(request.input(), Script.class);
                    yield execution.execute(input.source(), input.bindings());
                }
                case ANALYSIS -> {
                    var input = JSON.treeToValue(request.input(), Source.class);
                    yield analysis.analyze(input.script(), input.bindings());
                }
                case PLAYGROUND_SCRIPT -> {
                    var input = JSON.treeToValue(request.input(), PlaygroundScript.class);
                    if (!input.mode().isPlayground()) throw new IllegalArgumentException("Playground mode required");
                    yield execution.execute(input.source(), input.bindings(), input.mode());
                }
                case PLAYGROUND_ANALYSIS -> {
                    var input = JSON.treeToValue(request.input(), PlaygroundSource.class);
                    yield analysis.analyzePlayground(input.script(), input.bindings(), input.mode());
                }
                case BLOCKS -> {
                    var input = JSON.treeToValue(request.input(), Source.class);
                    yield new Blocks(analysis.blocks(input.script(), input.bindings()));
                }
                case PDF -> {
                    var input = JSON.treeToValue(request.input(), Pdf.class);
                    yield renderer.preview(input.document(), input.bindings());
                }
            };
            return new Response(JSON.valueToTree(result), null);
        } catch (BindingInputException exception) {
            return failed(400, exception.code(), exception.getMessage(), exception.details());
        } catch (PeelException exception) {
            return failed(400, "peel_error", exception.getMessage(), Map.of("category", exception.getClass().getSimpleName()));
        } catch (OperationMetrics.RenderFailure exception) {
            return failed(400, "render_failed", exception.getMessage(), null);
        } catch (IllegalArgumentException exception) {
            return failed(400, "bad_request", exception.getMessage(), null);
        } catch (OperationMetrics.Unavailable exception) {
            return failed(exception.getStatusCode().value(), exception.failure.code(), exception.getReason(), Map.of());
        } catch (ResponseStatusException exception) {
            return failed(exception.getStatusCode().value(), "project_error", exception.getReason(), Map.of());
        } catch (RuntimeException exception) {
            LOG.warn("worker_operation_failed operation={} requestId={} jobId={} exception={}",
                    request.operation(), request.requestId(), request.jobId(), exception.getClass().getSimpleName());
            return failed(500, "internal_error", "Execution worker could not complete the request", Map.of());
        }
    }

    private Response failed(int status, String code, String message, Map<String, Object> details) {
        return new Response(null, new Failure(status, code, message, details));
    }
}
