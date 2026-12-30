package de.flogehring.peelserver.impl.scripts;

import de.flogehring.peel.analysis.AnalysisResult;
import de.flogehring.peelserver.api.data.scripts.PlaygroundAnalyzeRequest;
import de.flogehring.peelserver.api.data.scripts.PlaygroundRunRequest;
import de.flogehring.peelserver.api.data.scripts.RunResponse;
import de.flogehring.peelserver.impl.auth.ApiTokenPrincipal;
import de.flogehring.peelserver.impl.monitoring.OperationMetrics;
import de.flogehring.peelserver.impl.run.*;
import de.flogehring.peelserver.impl.users.SpringUserDetails;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequiredArgsConstructor
public class PlaygroundService {
    private final RunService runs;
    private final AnalysisService analysis;
    private final PlaygroundAdmission admission;
    private final OperationMetrics metrics;

    @PostMapping(path = "/api/playground/analyze", consumes = "application/json", produces = "application/json")
    public AnalysisResult publicAnalyze(@Valid @RequestBody PlaygroundAnalyzeRequest body, HttpServletRequest request) {
        return analyze(body, ComputeMode.PUBLIC_PLAYGROUND, request.getRemoteAddr());
    }

    @PutMapping(path = "/api/playground/run", consumes = "application/json", produces = "application/json")
    public RunResponse publicRun(@Valid @RequestBody PlaygroundRunRequest body, HttpServletRequest request) {
        return run(body, ComputeMode.PUBLIC_PLAYGROUND, request.getRemoteAddr());
    }

    @PostMapping(path = "/api/me/playground/analyze", consumes = "application/json", produces = "application/json")
    public AnalysisResult personalAnalyze(@Valid @RequestBody PlaygroundAnalyzeRequest body, @AuthenticationPrincipal SpringUserDetails user) {
        return analyze(body, ComputeMode.PERSONAL_PLAYGROUND, sessionOwner(user));
    }

    @PutMapping(path = "/api/me/playground/run", consumes = "application/json", produces = "application/json")
    public RunResponse personalRun(@Valid @RequestBody PlaygroundRunRequest body, @AuthenticationPrincipal SpringUserDetails user) {
        return run(body, ComputeMode.PERSONAL_PLAYGROUND, sessionOwner(user));
    }

    private AnalysisResult analyze(PlaygroundAnalyzeRequest body, ComputeMode mode, String client) {
        return metrics.measure(operation(mode, "analysis"), () -> admission.execute(mode, true, client, () -> {
            PlaygroundLimits.source(body.script(), body.expectedBindings(), mode);
            return analysis.analyzePlayground(body.script(), body.expectedBindings(), mode);
        }));
    }

    private RunResponse run(PlaygroundRunRequest body, ComputeMode mode, String client) {
        return metrics.measure(operation(mode, "run"), () -> admission.execute(mode, false, client, () -> {
            PlaygroundLimits.source(body.script(), body.expectedBindings(), mode);
            PlaygroundLimits.bindings(body.bindings(), mode);
            return runs.run(body.script(), body.expectedBindings(), body.bindings(), mode);
        }));
    }

    private static String operation(ComputeMode mode, String operation) {
        return (mode == ComputeMode.PUBLIC_PLAYGROUND ? "public_playground_" : "personal_playground_") + operation;
    }

    public static String sessionOwner(SpringUserDetails user) {
        if (user == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        if (user instanceof ApiTokenPrincipal) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        return user.getUserId().id();
    }
}
