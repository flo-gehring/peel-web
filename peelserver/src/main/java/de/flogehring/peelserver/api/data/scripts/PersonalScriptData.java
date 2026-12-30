package de.flogehring.peelserver.api.data.scripts;

import de.flogehring.peelserver.impl.run.ExpectedBinding;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class PersonalScriptData {
    private PersonalScriptData() {}

    public record PersonalScriptSummary(@NotNull String id, @NotNull String name, @NotNull Long version,
                          @NotNull Instant createdAt, @NotNull Instant updatedAt) {}
    public record PersonalScriptDetail(@NotNull String id, @NotNull String name, @NotNull String source,
                         @NotNull List<ExpectedBinding> expectedBindings, @NotNull String bindingsJson,
                         @NotNull Long version, @NotNull Instant createdAt, @NotNull Instant updatedAt) {}
    public record PersonalScriptCreate(@NotNull UUID id, @NotNull String name, @NotNull String source,
                         @NotNull List<@NotNull @Valid ExpectedBinding> expectedBindings,
                         @NotNull String bindingsJson) {}
    public record PersonalScriptChange(@NotNull String name, @NotNull String source,
                         @NotNull List<@NotNull @Valid ExpectedBinding> expectedBindings,
                         @NotNull String bindingsJson, @NotNull @PositiveOrZero Long expectedVersion) {}
}
