package de.flogehring.peelserver.impl.scripts;

import de.flogehring.peel.analysis.AnalysisResult;
import de.flogehring.peelserver.api.data.scripts.PlaygroundAnalyzeRequest;
import de.flogehring.peelserver.api.data.scripts.PlaygroundRunRequest;
import de.flogehring.peelserver.api.data.scripts.RunResponse;
import de.flogehring.peelserver.impl.auth.SessionIdentity;
import de.flogehring.peelserver.impl.run.ComputeMode;
import de.flogehring.peelserver.impl.users.SpringUserDetails;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
public class PlaygroundController {
    private final PlaygroundService playground;

    @PostMapping(path = "/api/playground/analyze", consumes = "application/json", produces = "application/json")
    public AnalysisResult publicAnalyze(@Valid @RequestBody PlaygroundAnalyzeRequest body, HttpServletRequest request) {
        return playground.analyze(body, ComputeMode.PUBLIC_PLAYGROUND, request.getRemoteAddr());
    }

    @PutMapping(path = "/api/playground/run", consumes = "application/json", produces = "application/json")
    public RunResponse publicRun(@Valid @RequestBody PlaygroundRunRequest body, HttpServletRequest request) {
        return playground.run(body, ComputeMode.PUBLIC_PLAYGROUND, request.getRemoteAddr());
    }

    @PostMapping(path = "/api/me/playground/analyze", consumes = "application/json", produces = "application/json")
    public AnalysisResult personalAnalyze(@Valid @RequestBody PlaygroundAnalyzeRequest body, @AuthenticationPrincipal SpringUserDetails user) {
        return playground.analyze(body, ComputeMode.PERSONAL_PLAYGROUND, SessionIdentity.requireOwner(user));
    }

    @PutMapping(path = "/api/me/playground/run", consumes = "application/json", produces = "application/json")
    public RunResponse personalRun(@Valid @RequestBody PlaygroundRunRequest body, @AuthenticationPrincipal SpringUserDetails user) {
        return playground.run(body, ComputeMode.PERSONAL_PLAYGROUND, SessionIdentity.requireOwner(user));
    }

}
