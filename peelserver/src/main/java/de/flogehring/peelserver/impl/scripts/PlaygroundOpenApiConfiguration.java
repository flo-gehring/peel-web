package de.flogehring.peelserver.impl.scripts;

import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class PlaygroundOpenApiConfiguration {
    @Bean
    OpenApiCustomizer playgroundErrors() {
        return api -> {
            api.getPaths().forEach((path, item) -> {
                if (!path.startsWith("/api/playground/") && !path.startsWith("/api/me/playground/")) return;
                item.readOperationsMap().forEach((method, operation) -> {
                    var codes = new java.util.LinkedHashSet<>(java.util.List.of("400", "403", "500", "503"));
                    if (path.startsWith("/api/me/")) codes.add("401");
                    if (path.endsWith("/run") || path.endsWith("/analyze")) {
                        codes.add("413");
                        codes.add("429");
                    } else {
                        if (path.endsWith("/{id}")) codes.add("404");
                        if (method != io.swagger.v3.oas.models.PathItem.HttpMethod.GET) codes.add("409");
                        if (method == io.swagger.v3.oas.models.PathItem.HttpMethod.POST ||
                                method == io.swagger.v3.oas.models.PathItem.HttpMethod.PUT) codes.add("413");
                    }
                    for (String code : codes) {
                        operation.getResponses().addApiResponse(code, new ApiResponse().description("Playground request failed")
                                .content(new Content().addMediaType("application/json", new MediaType().schema(
                                        new Schema<>().$ref("#/components/schemas/ApiErrorResponse")))));
                    }
                });
            });
        };
    }
}
