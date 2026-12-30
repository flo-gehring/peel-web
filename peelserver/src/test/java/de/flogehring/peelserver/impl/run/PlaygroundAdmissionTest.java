package de.flogehring.peelserver.impl.run;

import de.flogehring.peelserver.impl.auth.AuthRequestException;
import de.flogehring.peelserver.impl.monitoring.OperationMetrics;
import org.junit.jupiter.api.Test;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import static org.assertj.core.api.Assertions.*;

class PlaygroundAdmissionTest {
    @Test void publicRequestsDoNotConsumePersonalBudgetOrAnalysisSlot() throws Exception {
        var admission = new PlaygroundAdmission(Clock.systemUTC(), 4, 4, 4, 4, 4, 4);
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        try (var executor = Executors.newSingleThreadExecutor()) {
            var blocked = executor.submit(() -> admission.execute(ComputeMode.PUBLIC_PLAYGROUND, false, "ip1", () -> {
                entered.countDown();
                try { release.await(5, TimeUnit.SECONDS); } catch (InterruptedException ex) { Thread.currentThread().interrupt(); }
                return 1;
            }));
            try {
                assertThat(entered.await(5, TimeUnit.SECONDS)).isTrue();
                assertThatThrownBy(() -> admission.execute(ComputeMode.PUBLIC_PLAYGROUND, false, "ip2", () -> 2))
                        .isInstanceOf(OperationMetrics.Unavailable.class);
                assertThat(admission.execute(ComputeMode.PERSONAL_PLAYGROUND, false, "user", () -> 3)).isEqualTo(3);
                assertThat(admission.execute(ComputeMode.PUBLIC_PLAYGROUND, true, "ip2", () -> 4)).isEqualTo(4);
            } finally { release.countDown(); }
            assertThat(blocked.get(5, TimeUnit.SECONDS)).isEqualTo(1);
        }
    }

    @Test void globalAndPerClientRateLimitsApplySeparately() {
        var admission = new PlaygroundAdmission(Clock.systemUTC(), 1, 2, 2, 2, 2, 3);
        admission.execute(ComputeMode.PUBLIC_PLAYGROUND, false, "ip1", () -> 1);
        assertThatThrownBy(() -> admission.execute(ComputeMode.PUBLIC_PLAYGROUND, false, "ip1", () -> 2))
                .isInstanceOfSatisfying(AuthRequestException.class, ex -> {
                    assertThat(ex.status()).isEqualTo(429);
                    assertThat(ex.retryAfter()).isPositive();
                });
        admission.execute(ComputeMode.PUBLIC_PLAYGROUND, false, "ip2", () -> 1);
        assertThatThrownBy(() -> admission.execute(ComputeMode.PUBLIC_PLAYGROUND, false, "ip3", () -> 3))
                .isInstanceOf(AuthRequestException.class);
    }

    @Test void aSingleConfiguredScriptSlotIsReservedForAuthenticatedWork() {
        var service = new PeelExecutionService(Duration.ofSeconds(5), 1, 100000, 64, 500000, 65536);
        assertThatThrownBy(() -> service.execute("2+3;", Map.of(), ComputeMode.PUBLIC_PLAYGROUND))
                .isInstanceOf(OperationMetrics.Unavailable.class);
        assertThat(service.execute("2+3;", Map.of()).value()).containsEntry("value", 5);
    }

    @Test void checksInputBoundsAndAcceptsNullAndNestedValues() {
        PlaygroundLimits.source("", List.of(), ComputeMode.PUBLIC_PLAYGROUND);
        assertThatThrownBy(() -> PlaygroundLimits.source("x".repeat(16385), List.of(), ComputeMode.PUBLIC_PLAYGROUND))
                .isInstanceOf(AuthRequestException.class);
        var bindings = new java.util.HashMap<String, Object>();
        bindings.put("nullValue", null);
        bindings.put("list", List.of(1, true, "text"));
        PlaygroundLimits.bindings(bindings, ComputeMode.PUBLIC_PLAYGROUND);
        assertThatThrownBy(() -> PlaygroundLimits.bindings(Map.of("value", "x".repeat(32768)), ComputeMode.PUBLIC_PLAYGROUND))
                .isInstanceOf(AuthRequestException.class);
    }

    @Test void subprocessOutputCannotExceedItsBudgetAndSubsequentCallsStillWork() {
        var limits = new PeelScriptWorker.Limits(4000, 100000, 64, 500000, 65536);
        assertThatThrownBy(() -> ChildComputeProcess.run(new PeelScriptWorker.Input("2 + 3;", Map.of(), limits, 32),
                PeelScriptWorker.Output.class, PeelScriptWorker.class, "--peel-script-worker", 5000, 32, "script"))
                .isInstanceOfSatisfying(BindingInputException.class, error -> assertThat(error.code()).isEqualTo("script_resource_limit"));
        var execution = new PeelExecutionService(Duration.ofSeconds(5), 2, 100000, 64, 500000, 65536);
        assertThat(execution.execute("2 + 3;", Map.of(), ComputeMode.PUBLIC_PLAYGROUND).value()).containsEntry("value", 5);
        var analysis = new AnalysisService();
        assertThat(analysis.analyzePlayground("amount;", List.of(new ExpectedBinding("amount", "")), ComputeMode.PUBLIC_PLAYGROUND)
                .symbols()).anyMatch(symbol -> symbol.name().equals("amount"));
    }
}
