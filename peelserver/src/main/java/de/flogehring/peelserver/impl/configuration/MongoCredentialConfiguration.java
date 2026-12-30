package de.flogehring.peelserver.impl.configuration;

import com.mongodb.MongoCredential;
import org.springframework.boot.mongodb.autoconfigure.MongoClientSettingsBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.StandardEnvironment;

@Configuration(proxyBeanMethods = false)
public class MongoCredentialConfiguration {
    @Bean
    @Order(1) // Apply after Spring Boot's standard connection settings (order 0).
    MongoClientSettingsBuilderCustomizer peelMongoCredential(ConfigurableEnvironment environment) {
        // Read the literal environment value, without Spring placeholder or URI decoding.
        var source = environment.getPropertySources().get(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        var password = source == null ? null : (String) source.getProperty("PEEL_MONGO_APP_PASSWORD");
        return builder -> {
            if (password != null) {
                if (password.isEmpty()) throw new IllegalStateException("MongoDB app password must not be empty");
                // The initialization script creates this user in the peel authentication database.
                builder.credential(MongoCredential.createCredential("peel", "peel", password.toCharArray()));
            }
        };
    }
}
