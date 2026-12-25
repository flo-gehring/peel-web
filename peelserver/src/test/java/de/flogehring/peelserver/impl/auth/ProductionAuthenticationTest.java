package de.flogehring.peelserver.impl.auth;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.env.MockEnvironment;

import java.net.URI;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

class ProductionAuthenticationTest {
    private final MockEnvironment environment = new MockEnvironment()
            .withProperty("server.servlet.session.cookie.secure", "true")
            .withProperty("server.servlet.session.cookie.http-only", "true")
            .withProperty("server.servlet.session.cookie.same-site", "lax")
            .withProperty("spring.mail.host", "smtp.example.test")
            .withProperty("spring.mail.username", "test")
            .withProperty("spring.mail.password", "test")
            .withProperty("spring.mail.properties[mail.smtp.auth]", "true")
            .withProperty("spring.mail.properties[mail.smtp.starttls.enable]", "true")
            .withProperty("spring.mail.properties[mail.smtp.starttls.required]", "true")
            .withProperty("spring.mail.properties[mail.smtp.ssl.checkserveridentity]", "true");

    @BeforeEach
    void activateProduction() {
        environment.setActiveProfiles("prod");
    }

    @Test
    void acceptsSecureProductionConfiguration() {
        validate("https://beta.example.test");
    }

    @Test
    void rejectsHttpOriginAndMixedDevProfile() {
        assertThatIllegalStateException().isThrownBy(() -> validate("http://beta.example.test"));
        environment.setActiveProfiles("prod", "dev");
        assertThatIllegalStateException().isThrownBy(() -> validate("https://beta.example.test"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"server.servlet.session.cookie.secure", "server.servlet.session.cookie.http-only",
            "server.servlet.session.cookie.same-site", "spring.mail.host", "spring.mail.username", "spring.mail.password",
            "spring.mail.properties[mail.smtp.auth]", "spring.mail.properties[mail.smtp.starttls.enable]",
            "spring.mail.properties[mail.smtp.starttls.required]", "spring.mail.properties[mail.smtp.ssl.checkserveridentity]"})
    void refusesUnsafeSetting(String key) {
        environment.setProperty(key, "");
        assertThatIllegalStateException().isThrownBy(() -> validate("https://beta.example.test"));
    }

    @Test
    void permitsPlainSmtpOnlyForTheLocalComposeRehearsal() {
        environment.setProperty("spring.mail.properties[mail.smtp.starttls.required]", "false");
        environment.setProperty("spring.mail.host", "mailpit");
        assertThatIllegalStateException().isThrownBy(() -> validate("https://localhost"));
        environment.setActiveProfiles("prod", "compose-local");
        assertThatIllegalStateException().isThrownBy(() -> validate("https://beta.example.test"));
        validate("https://localhost");
        environment.setProperty("spring.mail.host", "smtp.example.test");
        assertThatIllegalStateException().isThrownBy(() -> validate("https://localhost"));
    }

    private void validate(String origin) {
        var properties = new AuthProperties(URI.create(origin), "noreply@example.test",
                Duration.ofMinutes(15), Duration.ofMinutes(1), 20);
        SecurityConfig.validateProductionAuthentication(properties, environment);
    }
}
