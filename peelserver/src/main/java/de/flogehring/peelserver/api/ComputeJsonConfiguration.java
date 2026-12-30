package de.flogehring.peelserver.api;

import de.flogehring.peelserver.impl.run.ComputeJson;
import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class ComputeJsonConfiguration {
    @Bean
    JsonMapperBuilderCustomizer exactDecimals() {
        return ComputeJson::configure;
    }
}
