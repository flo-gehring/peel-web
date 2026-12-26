package de.flogehring.peelserver.impl.monitoring;

import de.flogehring.peel.run.exceptions.PeelException;
import de.flogehring.peelserver.api.error.ResourceNotFoundException;
import de.flogehring.peelserver.impl.run.BindingInputException;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

@Component
public class OperationMetrics {
    private static final Logger LOG = LoggerFactory.getLogger(OperationMetrics.class);

    public enum Failure {
        INVALID_INPUT("invalid", false),
        SCRIPT_TIMEOUT("invalid", false),
        WORKER_BUSY("busy", false),
        WORKER_UNAVAILABLE("failed", true),
        WORKER_TIMEOUT("failed", true),
        RENDER_FAILED("failed", false),
        STORAGE_READ_FAILED("failed", true),
        STORAGE_WRITE_FAILED("failed", true),
        SMTP_FAILED("failed", true),
        PRINT_STATE_WRITE_FAILED("failed", true),
        INTERNAL_ERROR("failed", false);

        public final String outcome;
        private final boolean infrastructure;

        Failure(String outcome, boolean infrastructure) {
            this.outcome = outcome;
            this.infrastructure = infrastructure;
        }

        public String code() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public static final class Unavailable extends ResponseStatusException {
        public final Failure failure;

        public Unavailable(Failure failure, String message) {
            super(HttpStatus.SERVICE_UNAVAILABLE, message);
            this.failure = failure;
        }
    }

    public static final class StorageFailure extends IllegalStateException {
        private final Failure failure;

        public StorageFailure(Failure failure, Throwable cause) {
            super("Object storage operation failed", cause);
            this.failure = failure;
        }
    }

    public static final class RenderFailure extends IllegalArgumentException {
        public RenderFailure(String message, Throwable cause) {
            super(message, cause);
        }
    }

    public static final class RenderExecutionFailure extends IllegalStateException {
        public RenderExecutionFailure() {
            super("Execution worker could not complete the request");
        }
    }

    private final MeterRegistry meters;
    private final AtomicInteger mongoReady = new AtomicInteger(-1);
    private final AtomicLong lastMongoCheck = new AtomicLong(Instant.now().getEpochSecond());
    private final AtomicLong startupInterrupted = new AtomicLong();

    public OperationMetrics(MeterRegistry meters) {
        this.meters = meters;
        Gauge.builder("peel.mongo.ready", mongoReady, AtomicInteger::get).register(meters);
        Gauge.builder("peel.mongo.last.check.seconds", lastMongoCheck, AtomicLong::get).register(meters);
        Gauge.builder("peel.print.startup.interrupted", startupInterrupted, AtomicLong::get).register(meters);
        for (var failure : Failure.values()) {
            if (failure.infrastructure) meters.counter("peel.infrastructure.errors", "cause", failure.code());
        }
        // Publish zeroes before the first event so a sparse beta workload has a baseline for increase().
        for (String outcome : List.of("success", "invalid", "busy", "failed")) {
            timer("peel.operation.duration", "script_run", outcome);
            timer("peel.operation.duration", "pdf_preview", outcome);
            timer("peel.print.duration", "print_job", outcome);
            meters.counter("peel.print.finished", "outcome", outcome);
        }
        meters.counter("peel.print.finished", "outcome", "interrupted");
        for (String outcome : List.of("accepted", "busy", "failed", "invalid")) {
            meters.counter("peel.print.start", "outcome", outcome);
        }
        for (String operation : List.of("smtp_login", "smtp_invitation", "storage_read", "storage_write", "storage_delete")) {
            meters.counter("peel.dependency.requests", "operation", operation, "outcome", "success");
            meters.counter("peel.dependency.requests", "operation", operation, "outcome", "failed");
        }
    }

    public void mongoReady(boolean ready) {
        int previous = mongoReady.getAndSet(ready ? 1 : 0);
        lastMongoCheck.set(Instant.now().getEpochSecond());
        if (!ready && previous != 0) LOG.warn("mongo_readiness_failed");
        if (ready && previous == 0) LOG.info("mongo_readiness_restored");
    }

    public <T> T measure(String operation, Supplier<T> action) {
        long start = System.nanoTime();
        String outcome = "success";
        try {
            return action.get();
        } catch (RuntimeException exception) {
            var failure = classify(exception);
            outcome = failure.outcome;
            failure(operation, failure);
            throw exception;
        } finally {
            duration("peel.operation.duration", operation, outcome, start);
        }
    }

    public static Failure classify(RuntimeException exception) {
        if (exception instanceof Unavailable unavailable) return unavailable.failure;
        if (exception instanceof StorageFailure storage) return storage.failure;
        if (exception instanceof RenderFailure || exception instanceof RenderExecutionFailure) return Failure.RENDER_FAILED;
        if (exception instanceof BindingInputException binding && "script_timeout".equals(binding.code())) {
            return Failure.SCRIPT_TIMEOUT;
        }
        if (exception instanceof IllegalArgumentException || exception instanceof PeelException
                || exception instanceof ResourceNotFoundException
                || exception instanceof ResponseStatusException status && status.getStatusCode().is4xxClientError()) {
            return Failure.INVALID_INPUT;
        }
        return Failure.INTERNAL_ERROR;
    }

    public void failure(String operation, Failure failure) {
        meters.counter("peel.operation.failures", "operation", operation, "cause", failure.code()).increment();
        if (failure.outcome.equals("failed")) {
            LOG.atWarn().addKeyValue("operation", operation).addKeyValue("cause", failure.code())
                    .log("operation_failed");
        }
    }

    public void infrastructureFailure(Failure failure) {
        meters.counter("peel.infrastructure.errors", "cause", failure.code()).increment();
    }

    public void dependency(String operation, Failure failure) {
        meters.counter("peel.dependency.requests", "operation", operation,
                "outcome", failure == null ? "success" : "failed").increment();
        if (failure != null) {
            infrastructureFailure(failure);
            failure(operation, failure);
        }
    }

    public void printStart(String outcome) {
        meters.counter("peel.print.start", "outcome", outcome).increment();
    }

    public void printFinished(String outcome, long start) {
        meters.counter("peel.print.finished", "outcome", outcome).increment();
        duration("peel.print.duration", "print_job", outcome, start);
    }

    public void printInterrupted(long count) {
        startupInterrupted.set(count);
        if (count > 0) {
            meters.counter("peel.print.finished", "outcome", "interrupted").increment(count);
            LOG.atWarn().addKeyValue("count", count).log("print_jobs_interrupted");
        }
    }

    private void duration(String metric, String operation, String outcome, long start) {
        timer(metric, operation, outcome).record(System.nanoTime() - start, TimeUnit.NANOSECONDS);
    }

    private Timer timer(String metric, String operation, String outcome) {
        return Timer.builder(metric).tags("operation", operation, "outcome", outcome)
                .serviceLevelObjectives(Duration.ofMillis(100), Duration.ofMillis(250), Duration.ofMillis(500),
                        Duration.ofSeconds(1), Duration.ofSeconds(2), Duration.ofSeconds(5), Duration.ofSeconds(10),
                        Duration.ofSeconds(30), Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(15))
                .register(meters);
    }
}
