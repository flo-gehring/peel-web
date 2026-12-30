package de.flogehring.peelserver.api.data.scripts;

import de.flogehring.peelserver.impl.run.ExpectedBinding;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;

public record PlaygroundAnalyzeRequest(@NotNull String script,
        @NotNull List<@NotNull @Valid ExpectedBinding> expectedBindings) {}
