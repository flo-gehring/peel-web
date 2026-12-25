package de.flogehring.peelserver.impl.monitoring;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import static de.flogehring.peelserver.impl.monitoring.OperationMetrics.Failure.RENDER_FAILED;
import static de.flogehring.peelserver.impl.monitoring.OperationMetrics.Failure.STORAGE_WRITE_FAILED;
import static de.flogehring.peelserver.impl.monitoring.OperationMetrics.Failure.WORKER_BUSY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OperationMetricsTest {
    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();
    private final OperationMetrics metrics = new OperationMetrics(meters);

    @Test
    void distinguishesInvalidInputCapacityAndTechnicalErrors() {
        assertThat(metrics.measure("pdf_preview", () -> "PDF")).isEqualTo("PDF");
        var invalid = new IllegalArgumentException("input");
        var busy = new OperationMetrics.Unavailable(WORKER_BUSY, "busy");
        var renderFailed = new OperationMetrics.RenderFailure("render failed", null);
        for (var exception : new RuntimeException[]{invalid, busy, renderFailed}) {
            assertThatThrownBy(() -> metrics.measure("pdf_preview", () -> { throw exception; })).isSameAs(exception);
        }
        for (String outcome : new String[]{"success", "invalid", "busy", "failed"}) {
            assertThat(meters.get("peel.operation.duration").tags("operation", "pdf_preview", "outcome", outcome)
                    .timer().count()).isEqualTo(1);
        }
        assertThat(meters.get("peel.operation.failures").tags("operation", "pdf_preview", "cause", RENDER_FAILED.code())
                .counter().count()).isEqualTo(1);
    }

    @Test
    void countsDependencyFailureOnceWhenItAlsoFailsAnOperation() {
        assertThatThrownBy(() -> metrics.measure("pdf_preview", () -> {
            metrics.dependency("storage_write", STORAGE_WRITE_FAILED);
            throw new OperationMetrics.StorageFailure(STORAGE_WRITE_FAILED, null);
        })).isInstanceOf(OperationMetrics.StorageFailure.class);

        assertThat(meters.get("peel.infrastructure.errors").tag("cause", STORAGE_WRITE_FAILED.code())
                .counter().count()).isEqualTo(1);
        assertThat(meters.get("peel.dependency.requests").tags("operation", "storage_write", "outcome", "failed")
                .counter().count()).isEqualTo(1);
    }
}
