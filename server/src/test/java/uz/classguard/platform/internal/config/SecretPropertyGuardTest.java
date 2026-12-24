package uz.classguard.platform.internal.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.SimpleCommandLinePropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;

/** AT-197: a secret given as an environment variable, a command argument, or a property is not accepted. */
class SecretPropertyGuardTest {

    private static final String FAKE = "fake-guard-value-5d1c9e";
    private final SecretPropertyGuard guard = new SecretPropertyGuard("own");

    @Test
    void environmentVariableWithASecretIsRefused() {
        StandardEnvironment environment = empty();
        environment.getPropertySources().addFirst(new SystemEnvironmentPropertySource("env",
                Map.of("SPRING_DATASOURCE_PASSWORD", FAKE, "CLASSGUARD_DATABASE_APPLICATION_PASSWORD", FAKE)));
        assertThatThrownBy(() -> guard.check(environment))
                .isInstanceOf(ConfigurationException.class)
                .hasMessageContaining("SPRING_DATASOURCE_PASSWORD")
                .hasMessageContaining("CLASSGUARD_DATABASE_APPLICATION_PASSWORD")
                .satisfies(e -> assertThat(e.getMessage()).doesNotContain(FAKE));
    }

    @Test
    void commandArgumentWithASecretIsRefused() {
        StandardEnvironment environment = empty();
        environment.getPropertySources().addFirst(new SimpleCommandLinePropertySource(
                "--spring.datasource.password=" + FAKE, "--classguard.tls.private-key=" + FAKE));
        assertThatThrownBy(() -> guard.check(environment))
                .isInstanceOf(ConfigurationException.class)
                .hasMessageContaining("spring.datasource.password")
                .hasMessageContaining("classguard.tls.private-key")
                .satisfies(e -> assertThat(e.getMessage()).doesNotContain(FAKE));
    }

    @ParameterizedTest
    @ValueSource(strings = {"spring.liquibase.password", "server.ssl.key-store-password",
        "spring.ssl.bundle.pem.x.keystore.private-key", "classguard.database.migration.secret",
        "javax.net.ssl.keyStorePassword", "management.token"})
    void otherSecretKeysAreRefused(String key) {
        StandardEnvironment environment = empty();
        environment.getPropertySources().addFirst(new MapPropertySource("props", Map.of(key, FAKE)));
        assertThatThrownBy(() -> guard.check(environment)).hasMessageContaining(key)
                .satisfies(e -> assertThat(e.getMessage()).doesNotContain(FAKE));
    }

    @Test
    void pathsOfSecretFilesAndUnrelatedVariablesAreAccepted() {
        StandardEnvironment environment = empty();
        environment.getPropertySources().addFirst(new MapPropertySource("props", Map.of(
                "classguard.database.application.password-file", "/x/app",
                "classguard.tls.private-key-file", "/x/key",
                "SOME_OTHER_TOOL_TOKEN", FAKE)));
        environment.getPropertySources().addFirst(new SystemEnvironmentPropertySource("env", Map.of(
                "CLASSGUARD_SECRETS_DIR", "/x/secrets")));
        environment.getPropertySources().addFirst(new MapPropertySource("own", Map.of(
                "spring.ssl.bundle.pem.classguard.keystore.private-key", "file:/x/key")));
        assertThatCode(() -> guard.check(environment)).doesNotThrowAnyException();
    }

    /** AT-197: a real JVM system property (-D...) is refused as well. */
    @Test
    void jvmSystemPropertyWithASecretIsRefused() {
        String fake = "fake-" + java.util.UUID.randomUUID();
        System.setProperty("spring.datasource.password", fake);
        try {
            assertThatThrownBy(() -> guard.check(new StandardEnvironment()))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessageContaining("spring.datasource.password")
                    .satisfies(e -> assertThat(e.getMessage()).doesNotContain(fake));
        } finally {
            System.clearProperty("spring.datasource.password");
        }
    }

    private static StandardEnvironment empty() {
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        environment.getPropertySources().remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
        return environment;
    }
}
