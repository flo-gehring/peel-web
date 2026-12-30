package de.flogehring.peelserver.impl.scripts;

import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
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
            // SpringDoc may emit arbitrary JSON object fields as strings. Preserve their wire types.
            var schemas = api.getComponents().getSchemas();
            java.util.Map.of("RunRequest", java.util.List.of("bindings"),
                    "PlaygroundRunRequest", java.util.List.of("bindings"),
                    "RunResponse", java.util.List.of("trace", "result"),
                    "DocumentNode", java.util.List.of("attrs"), "Mark", java.util.List.of("attrs"),
                    "DocumentPreviewRequest", java.util.List.of("bindings")).forEach((name, properties) -> {
                var schema = schemas.get(name);
                if (schema != null) properties.forEach(property -> {
                    if (schema.getProperties().containsKey(property))
                        schema.addProperty(property, new ObjectSchema().additionalProperties(true));
                });
            });
            api.getPaths().forEach((path, item) -> {
                if (!path.startsWith("/api/playground/") && !path.startsWith("/api/me/playground/")) return;
                item.readOperations().forEach(operation -> {
                    for (String code : new String[]{"400", "401", "403", "404", "409", "413", "429", "503"}) {
                        operation.getResponses().addApiResponse(code, new ApiResponse().description("Playground request failed")
                                .content(new Content().addMediaType("application/json", new MediaType().schema(
                                        new Schema<>().$ref("#/components/schemas/ApiErrorResponse")))));
                    }
                });
            });
        };
    }
}
