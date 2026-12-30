package de.flogehring.peelserver.impl.configuration;

import com.mongodb.MongoClientSettings;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.mongodb.autoconfigure.MongoProperties;
import org.springframework.boot.mongodb.autoconfigure.PropertiesMongoConnectionDetails;
import org.springframework.boot.mongodb.autoconfigure.StandardMongoClientSettingsBuilderCustomizer;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;

import java.util.Arrays;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MongoCredentialConfigurationTest {
    @ParameterizedTest
    @ValueSource(strings = {"synthetic-hex-123", "synthetic@:/?#[]%40+$!", "synthetic ä + %", "synthetic${literal},'\\"})
    void appliesRawComposeCredentialsWithoutChangingThePassword(String password) {
        var environment = environment(Map.of(
                "SPRING_MONGODB_HOST", "mongodb",
                "SPRING_MONGODB_PORT", "27017",
                "SPRING_MONGODB_DATABASE", "peel",
                "PEEL_MONGO_APP_PASSWORD", password));

        var properties = Binder.get(environment).bind("spring.mongodb", MongoProperties.class).get();
        var details = new PropertiesMongoConnectionDetails(properties, null);
        var builder = MongoClientSettings.builder();
        new StandardMongoClientSettingsBuilderCustomizer(details, properties.getRepresentation().getUuid()).customize(builder);
        new MongoCredentialConfiguration().peelMongoCredential(environment).customize(builder);
        var settings = builder.build();
        var credential = settings.getCredential();

        assertEquals("peel", details.getConnectionString().getDatabase());
        assertEquals("mongodb:27017", settings.getClusterSettings().getHosts().getFirst().toString());
        assertEquals("peel", credential.getUserName());
        assertEquals("peel", credential.getSource());
        assertTrue(Arrays.equals(password.toCharArray(), credential.getPassword()),
                "MongoDB password must round-trip unchanged");
    }

    @Test
    void leavesOtherConnectionsUnchangedWhenDeploymentPasswordIsAbsent() {
        var builder = MongoClientSettings.builder();
        new MongoCredentialConfiguration().peelMongoCredential(environment(Map.of())).customize(builder);
        assertNull(builder.build().getCredential());
    }

    @Test
    void rejectsAnExplicitlyEmptyDeploymentPassword() {
        var customizer = new MongoCredentialConfiguration().peelMongoCredential(environment(Map.of("PEEL_MONGO_APP_PASSWORD", "")));
        assertThrows(IllegalStateException.class, () -> customizer.customize(MongoClientSettings.builder()));
    }

    private StandardEnvironment environment(Map<String, Object> values) {
        var environment = new StandardEnvironment();
        environment.getPropertySources().replace(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                new SystemEnvironmentPropertySource("systemEnvironment", values));
        return environment;
    }
}
