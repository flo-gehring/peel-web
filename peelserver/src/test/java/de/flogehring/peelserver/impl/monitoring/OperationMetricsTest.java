package de.flogehring.peelserver.impl.monitoring;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.MessagingException;
import jakarta.mail.SendFailedException;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailSendException;

import javax.net.ssl.SSLHandshakeException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.Map;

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

    @Test
    void identifiesSmtpFailureWithoutProviderMessages() {
        assertThat(OperationMetrics.smtpReason(new MailAuthenticationException("secret"))).isEqualTo("authentication");
        assertThat(OperationMetrics.smtpReason(new MailSendException("secret", new UnknownHostException("secret"))))
                .isEqualTo("dns");
        assertThat(OperationMetrics.smtpReason(new MailSendException("secret", new SSLHandshakeException("secret"))))
                .isEqualTo("tls");
        assertThat(OperationMetrics.smtpReason(new MailSendException("secret", new SocketTimeoutException("secret"))))
                .isEqualTo("timeout");
        assertThat(OperationMetrics.smtpReason(new MailSendException("secret", new ConnectException("secret"))))
                .isEqualTo("connection");
        assertThat(OperationMetrics.smtpReason(new MailSendException(Map.of("message body", new SendFailedException("secret")))))
                .isEqualTo("rejected");
        var chained = new MessagingException("secret");
        chained.setNextException(new AuthenticationFailedException("secret"));
        assertThat(OperationMetrics.smtpReason(new MailSendException("secret", chained))).isEqualTo("authentication");
        assertThat(OperationMetrics.smtpReason(new MailSendException("secret"))).isEqualTo("unknown");
    }

    @Test
    void preservesSmtpCountersAndLogsOnlyFixedReason() {
        var logger = (Logger) LoggerFactory.getLogger(OperationMetrics.class);
        var appender = new ListAppender<ILoggingEvent>();
        appender.start();
        logger.addAppender(appender);
        try {
            metrics.smtpFailure("smtp_login", new MailAuthenticationException("secret@example.org"));
            assertThat(meters.get("peel.infrastructure.errors").tag("cause", "smtp_failed").counter().count()).isEqualTo(1);
            assertThat(meters.get("peel.dependency.requests").tags("operation", "smtp_login", "outcome", "failed")
                    .counter().count()).isEqualTo(1);
            assertThat(appender.list).hasSize(1);
            var event = appender.list.getFirst();
            assertThat(event.getFormattedMessage()).isEqualTo("operation_failed");
            assertThat(event.getThrowableProxy()).isNull();
            assertThat(event.getKeyValuePairs()).anySatisfy(pair -> {
                assertThat(pair.key).isEqualTo("smtpReason");
                assertThat(pair.value).isEqualTo("authentication");
            });
            assertThat(event.getKeyValuePairs().toString()).doesNotContain("secret@example.org");
        } finally {
            logger.detachAppender(appender);
            appender.stop();
        }
    }
}
