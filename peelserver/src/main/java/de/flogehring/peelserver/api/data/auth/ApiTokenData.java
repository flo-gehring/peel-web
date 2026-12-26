package de.flogehring.peelserver.api.data.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.Set;

public final class ApiTokenData {
    private ApiTokenData() {}

    @Schema(name = "ApiTokenScope", enumAsRef = true)
    public enum Scope {
        SCRIPTS_READ, SCRIPTS_WRITE, SCRIPTS_RUN,
        DOCUMENTS_READ, DOCUMENTS_WRITE, DOCUMENTS_PREVIEW,
        RENDER_CONFIGS_READ, RENDER_CONFIGS_WRITE,
        PRINT_JOBS_READ, PRINT_JOBS_RUN
    }

    public record CreateApiToken(
            @NotBlank @Size(max = 100) String name,
            @NotBlank String projectId,
            @NotEmpty Set<@NotNull Scope> scopes,
            @Min(1) @Max(90) Integer expiresInDays
    ) {}

    @Schema(name = "ApiTokenStatus", enumAsRef = true)
    public enum Status { ACTIVE, EXPIRED, REVOKED, PROJECT_DELETING, PROJECT_DELETED, PROJECT_ACCESS_REVOKED }

    public record ApiTokenSummary(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String id,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String name,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String projectId,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Set<Scope> scopes,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant createdAt,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant expiresAt,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Status status,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean projectArchived
    ) {}

    public record CreatedApiToken(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ApiTokenSummary metadata,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Secret returned only upon creation")
            String token
    ) {}
}
