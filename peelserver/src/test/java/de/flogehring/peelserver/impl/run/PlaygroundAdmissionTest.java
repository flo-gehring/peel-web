package de.flogehring.peelserver.impl.run;

import de.flogehring.peelserver.api.error.ApiRequestException;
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
import static de.flogehring.peelserver.impl.run.PlaygroundAdmission.Operation.*;

class PlaygroundAdmissionTest {
    @Test void publicRequestsDoNotConsumePersonalBudgetOrAnalysisSlot() throws Exception {
        var admission = new PlaygroundAdmission(Clock.systemUTC(), 4, 4, 4, 4, 4, 4);
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        try (var executor = Executors.newSingleThreadExecutor()) {
            var blocked = executor.submit(() -> admission.execute(ComputeMode.PUBLIC_PLAYGROUND, RUN, "ip1", () -> {
                entered.countDown();
                try { release.await(5, TimeUnit.SECONDS); } catch (InterruptedException ex) { Thread.currentThread().interrupt(); }
                return 1;
            }));
            try {
                assertThat(entered.await(5, TimeUnit.SECONDS)).isTrue();
                assertThatThrownBy(() -> admission.execute(ComputeMode.PUBLIC_PLAYGROUND, RUN, "ip2", () -> 2))
                        .isInstanceOf(OperationMetrics.Unavailable.class);
                assertThat(admission.execute(ComputeMode.PERSONAL_PLAYGROUND, RUN, "user", () -> 3)).isEqualTo(3);
                assertThat(admission.execute(ComputeMode.PUBLIC_PLAYGROUND, ANALYSIS, "ip2", () -> 4)).isEqualTo(4);
            } finally { release.countDown(); }
            assertThat(blocked.get(5, TimeUnit.SECONDS)).isEqualTo(1);
        }
    }

    @Test void globalAndPerClientRateLimitsApplySeparately() {
        var admission = new PlaygroundAdmission(Clock.systemUTC(), 1, 2, 2, 2, 2, 3);
        admission.execute(ComputeMode.PUBLIC_PLAYGROUND, RUN, "ip1", () -> 1);
        assertThatThrownBy(() -> admission.execute(ComputeMode.PUBLIC_PLAYGROUND, RUN, "ip1", () -> 2))
                .isInstanceOfSatisfying(ApiRequestException.class, ex -> {
                    assertThat(ex.status()).isEqualTo(429);
                    assertThat(ex.retryAfter()).isPositive();
                });
        admission.execute(ComputeMode.PUBLIC_PLAYGROUND, RUN, "ip2", () -> 1);
        assertThatThrownBy(() -> admission.execute(ComputeMode.PUBLIC_PLAYGROUND, RUN, "ip3", () -> 3))
                .isInstanceOf(ApiRequestException.class);
    }

    @Test void personalSlotsCanServeTwoAccountsButNotTwoRequestsFromOneAccount() {
        var admission = new PlaygroundAdmission(Clock.systemUTC(), 4, 4, 2, 4, 4, 4);
        var mode = ComputeMode.PERSONAL_PLAYGROUND;
        admission.execute(mode, RUN, "a", () -> {
            assertThatThrownBy(() -> admission.execute(mode, RUN, "a", () -> 0))
                    .isInstanceOf(OperationMetrics.Unavailable.class);
            return admission.execute(mode, RUN, "b", () -> {
                assertThatThrownBy(() -> admission.execute(mode, RUN, "c", () -> 0))
                        .isInstanceOf(OperationMetrics.Unavailable.class);
                return 1;
            });
        });
        assertThat(admission.execute(mode, RUN, "a", () -> 2)).isEqualTo(2);
        assertThat(admission.execute(mode, RUN, "c", () -> 3)).isEqualTo(3);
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
                .isInstanceOf(ApiRequestException.class);
        var bindings = new java.util.HashMap<String, Object>();
        bindings.put("nullValue", null);
        bindings.put("list", List.of(1, true, "text"));
        PlaygroundLimits.bindings(bindings, ComputeMode.PUBLIC_PLAYGROUND);
        assertThatThrownBy(() -> PlaygroundLimits.bindings(Map.of("value", "x".repeat(32768)), ComputeMode.PUBLIC_PLAYGROUND))
                .isInstanceOf(ApiRequestException.class);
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
