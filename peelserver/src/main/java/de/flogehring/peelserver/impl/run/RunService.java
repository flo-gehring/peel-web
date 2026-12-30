package de.flogehring.peelserver.impl.run;

import de.flogehring.peelserver.api.data.scripts.RunRequest;
import de.flogehring.peelserver.api.data.scripts.RunResponse;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class RunService {

    private final PeelExecutionService peelExecutionService;

    public RunResponse run(RunRequest request) {
        return run(request.script(), request.expectedBindings(), request.bindings(), ComputeMode.PROJECT);
    }

    public RunResponse run(String script, List<ExpectedBinding> expectedBindings,
                           Map<String, Object> bindings, ComputeMode mode) {
        if (script == null || script.isBlank()) {
            throw new IllegalArgumentException("script must not be blank");
        }
        ExpectedBindings.require(expectedBindings, bindings.keySet());
        var trace = mode == ComputeMode.PROJECT ? peelExecutionService.execute(script, bindings)
                : peelExecutionService.execute(script, bindings, mode);
        return new RunResponse(trace.trace(), trace.value());
    }
}
