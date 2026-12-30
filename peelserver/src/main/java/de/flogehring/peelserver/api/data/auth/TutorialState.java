package de.flogehring.peelserver.api.data.auth;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record TutorialState(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Status status,
        @Nullable String projectId
) {
    public enum Status { NOT_STARTED, IN_PROGRESS, COMPLETED }
}
