package de.flogehring.peelserver.api;

import io.swagger.v3.oas.models.media.ObjectSchema;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import java.util.List;
import java.util.Map;

/** SpringDoc can describe arbitrary JSON objects as strings; retain their actual wire type. */
@Configuration
class JsonObjectSchemaConfiguration {
    @Bean
    OpenApiCustomizer arbitraryJsonObjects() {
        return api -> {
            var schemas = api.getComponents().getSchemas();
            Map.of("RunRequest", List.of("bindings"), "PlaygroundRunRequest", List.of("bindings"),
                    "RunResponse", List.of("trace", "result"), "DocumentNode", List.of("attrs"),
                    "Mark", List.of("attrs"), "DocumentPreviewRequest", List.of("bindings"))
                    .forEach((name, properties) -> {
                        var schema = schemas.get(name);
                        if (schema != null) properties.forEach(property -> {
                            if (schema.getProperties().containsKey(property))
                                schema.addProperty(property, new ObjectSchema().additionalProperties(true));
                        });
                    });
        };
    }
}
