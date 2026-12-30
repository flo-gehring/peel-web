package de.flogehring.peelserver.api.data.scripts;

import de.flogehring.peelserver.impl.run.ExpectedBinding;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.Map;

public record PlaygroundRunRequest(@NotNull String script,
        @NotNull List<@NotNull @Valid ExpectedBinding> expectedBindings,
        @NotNull @Schema(type = "object", additionalProperties = Schema.AdditionalPropertiesValue.TRUE)
        Map<String, Object> bindings) {}
