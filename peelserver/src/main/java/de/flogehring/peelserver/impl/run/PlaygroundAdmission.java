package de.flogehring.peelserver.impl.run;

import de.flogehring.peelserver.api.error.ApiRequestException;
import de.flogehring.peelserver.impl.monitoring.OperationMetrics;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Supplier;

/** Separate, bounded budgets. Public traffic can occupy at most one run and one analysis. */
@Component
public class PlaygroundAdmission {
    public enum Operation { RUN, ANALYSIS }
    private static final int MAX_CLIENTS = 4096;
    private final Clock clock;
    private final Budget publicRuns;
    private final Budget publicAnalysis;
    private final Budget personalRuns;
    private final Budget personalAnalysis;

    @org.springframework.beans.factory.annotation.Autowired
    public PlaygroundAdmission(
            io.micrometer.core.instrument.MeterRegistry meters,
            @Value("${peel.playground.public-runs-per-minute:6}") int publicRunRate,
            @Value("${peel.playground.public-analyses-per-minute:60}") int publicAnalysisRate,
            @Value("${peel.playground.personal-runs-per-minute:20}") int personalRunRate,
            @Value("${peel.playground.personal-analyses-per-minute:120}") int personalAnalysisRate,
            @Value("${peel.playground.global-public-runs-per-minute:60}") int globalPublicRuns,
            @Value("${peel.playground.global-public-analyses-per-minute:240}") int globalPublicAnalysis) {
        this(Clock.systemUTC(), publicRunRate, publicAnalysisRate, personalRunRate, personalAnalysisRate,
                globalPublicRuns, globalPublicAnalysis);
        register(meters, "public", "run", publicRuns);
        register(meters, "public", "analysis", publicAnalysis);
        register(meters, "personal", "run", personalRuns);
        register(meters, "personal", "analysis", personalAnalysis);
    }

    private static void register(io.micrometer.core.instrument.MeterRegistry meters, String mode, String operation, Budget budget) {
        io.micrometer.core.instrument.Gauge.builder("peel.playground.active", budget,
                        Budget::activeCount)
                .tags("mode", mode, "operation", operation).register(meters);
    }

    PlaygroundAdmission(Clock clock, int publicRunRate, int publicAnalysisRate, int personalRunRate,
                        int personalAnalysisRate, int globalPublicRuns, int globalPublicAnalysis) {
        this.clock = clock;
        publicRuns = new Budget(publicRunRate, globalPublicRuns, 1);
        publicAnalysis = new Budget(publicAnalysisRate, globalPublicAnalysis, 1);
        personalRuns = new Budget(personalRunRate, 120, 2);
        personalAnalysis = new Budget(personalAnalysisRate, 480, 2);
    }

    public <T> T execute(ComputeMode mode, Operation operation, String client, Supplier<T> action) {
        if (!mode.isPlayground()) throw new IllegalArgumentException("Playground mode required");
        boolean analysis = operation == Operation.ANALYSIS;
        var budget = mode == ComputeMode.PUBLIC_PLAYGROUND
                ? (analysis ? publicAnalysis : publicRuns) : (analysis ? personalAnalysis : personalRuns);
        budget.reserve(client, clock.millis());
        try {
            return action.get();
        } finally {
            budget.release(client);
        }
    }

    private static final class Budget {
        private final int perClient;
        private final int global;
        private final Map<String, Integer> clients = new HashMap<>();
        private final int maxActive;
        private final Set<String> active = new HashSet<>();
        private long resetAt;
        private int total;

        Budget(int perClient, int global, int maxActive) {
            if (perClient < 1 || global < 1) throw new IllegalArgumentException("Playground limits must be positive");
            this.perClient = perClient;
            this.global = global;
            this.maxActive = maxActive;
        }

        synchronized void reserve(String client, long now) {
            if (now >= resetAt) {
                clients.clear();
                total = 0;
                resetAt = now + 60_000;
            }
            int count = clients.getOrDefault(client, 0);
            if (total >= global || count >= perClient || (!clients.containsKey(client) && clients.size() >= MAX_CLIENTS))
                throw new ApiRequestException(429, "playground_rate_limited", "Too many playground requests. Try again later.",
                        Math.max(1, (resetAt - now + 999) / 1000));
            if (active.size() >= maxActive || !active.add(client))
                throw new OperationMetrics.Unavailable(OperationMetrics.Failure.WORKER_BUSY,
                        "Playground is busy. Try again shortly.");
            clients.put(client, count + 1);
            total++;
        }

        synchronized void release(String client) { active.remove(client); }
        synchronized int activeCount() { return active.size(); }
    }
}
