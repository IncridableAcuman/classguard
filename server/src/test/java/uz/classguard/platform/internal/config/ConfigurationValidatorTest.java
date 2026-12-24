package uz.classguard.platform.internal.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.env.MockEnvironment;
import uz.classguard.platform.internal.secret.SecretFilePolicy;
import uz.classguard.support.TestMaterial;

/** AT-194 and AT-195: values are checked at the start; messages name keys, never values. */
class ConfigurationValidatorTest {

    private TestMaterial material;
    private MockEnvironment environment;
    private final ConfigurationValidator validator = new ConfigurationValidator(new SecretFilePolicy());

    @BeforeEach
    void setUp() {
        material = TestMaterial.create().withTls();
        environment = new MockEnvironment();
        environment.setProperty(ConfigurationValidator.SERVER_ADDRESS, "127.0.0.1");
        environment.setProperty(ConfigurationValidator.SERVER_PORT, "8443");
        environment.setProperty(ConfigurationValidator.TLS_CERTIFICATE_FILE, material.serverCertificate().toString());
        environment.setProperty(ConfigurationValidator.TLS_PRIVATE_KEY_FILE, material.serverKey().toString());
        environment.setProperty(ConfigurationValidator.APP_DB_URL, "jdbc:postgresql://127.0.0.1:5442/classguard");
        environment.setProperty(ConfigurationValidator.APP_DB_USERNAME, "cg_app");
        environment.setProperty(ConfigurationValidator.APP_DB_PASSWORD_FILE, material.secretFile("app-db").toString());
        environment.setProperty(ConfigurationValidator.MIGRATION_DB_URL, "jdbc:postgresql://127.0.0.1:5442/classguard");
        environment.setProperty(ConfigurationValidator.MIGRATION_DB_USERNAME, "cg_migration");
        environment.setProperty(ConfigurationValidator.MIGRATION_DB_PASSWORD_FILE,
                material.secretFile("migration-db").toString());
        // Part 3: public certificate of the database authority (P3-7 A).
        environment.setProperty(ConfigurationValidator.DB_CA_CERTIFICATE_FILE, material.caCertificate().toString());
    }

    @AfterEach
    void tearDown() {
        material.close();
    }

    @Test
    void acceptsACompleteConfiguration() {
        ClassGuardConfiguration configuration = validator.validate(environment);
        assertThat(configuration.serverPort()).isEqualTo(8443);
        assertThat(configuration.applicationDatabase().username()).isEqualTo("cg_app");
        assertThat(configuration.migrationDatabase().username()).isEqualTo("cg_migration");
        assertThat(configuration.toString()).satisfies(text ->
                material.secretValues().forEach(secret -> assertThat(text).doesNotContain(secret)));
    }

    /** AT-194: a missing required value refuses the start; only the key is named. */
    @ParameterizedTest
    @ValueSource(strings = {
        ConfigurationValidator.SERVER_ADDRESS, ConfigurationValidator.SERVER_PORT,
        ConfigurationValidator.TLS_CERTIFICATE_FILE, ConfigurationValidator.TLS_PRIVATE_KEY_FILE,
        ConfigurationValidator.APP_DB_URL, ConfigurationValidator.APP_DB_USERNAME,
        ConfigurationValidator.APP_DB_PASSWORD_FILE, ConfigurationValidator.MIGRATION_DB_URL,
        ConfigurationValidator.MIGRATION_DB_USERNAME, ConfigurationValidator.MIGRATION_DB_PASSWORD_FILE,
        ConfigurationValidator.DB_CA_CERTIFICATE_FILE})
    void missingValueIsRefusedAndNamesTheKey(String key) {
        MockEnvironment incomplete = copyWithout(key);
        assertThatThrownBy(() -> validator.validate(incomplete))
                .isInstanceOf(ConfigurationException.class)
                .satisfies(e -> assertThat(((ConfigurationException) e).problems()).containsExactly(key + ": missing"));
    }

    /** AT-195: a wrong value is refused; the key is named and no value or secret is shown. */
    @Test
    void wrongValuesAreRefusedWithoutShowingValues() {
        String secret = material.secretValues().get(0);
        environment.setProperty(ConfigurationValidator.SERVER_ADDRESS, "0.0.0.0");
        environment.setProperty(ConfigurationValidator.SERVER_PORT, "not-a-port-77");
        environment.setProperty(ConfigurationValidator.APP_DB_URL,
                "jdbc:postgresql://127.0.0.1:5442/classguard?password=" + secret);
        environment.setProperty(ConfigurationValidator.MIGRATION_DB_URL, "mysql://somewhere-unusual/x");
        environment.setProperty(ConfigurationValidator.APP_DB_USERNAME, "Robert'); DROP");
        assertThatThrownBy(() -> validator.validate(environment))
                .isInstanceOf(ConfigurationException.class)
                .satisfies(e -> {
                    List<String> problems = ((ConfigurationException) e).problems();
                    assertThat(problems).hasSize(5);
                    assertThat(problems).anyMatch(p -> p.startsWith(ConfigurationValidator.SERVER_ADDRESS + ":"))
                            .anyMatch(p -> p.startsWith(ConfigurationValidator.SERVER_PORT + ":"))
                            .anyMatch(p -> p.startsWith(ConfigurationValidator.APP_DB_URL + ":"))
                            .anyMatch(p -> p.startsWith(ConfigurationValidator.MIGRATION_DB_URL + ":"))
                            .anyMatch(p -> p.startsWith(ConfigurationValidator.APP_DB_USERNAME + ":"));
                    assertThat(e.getMessage()).doesNotContain(secret).doesNotContain("0.0.0.0")
                            .doesNotContain("not-a-port-77").doesNotContain("somewhere-unusual")
                            .doesNotContain("Robert");
                });
    }

    @Test
    void portOutOfRangeIsRefused() {
        environment.setProperty(ConfigurationValidator.SERVER_PORT, "70000");
        assertThatThrownBy(() -> validator.validate(environment))
                .hasMessageContaining(ConfigurationValidator.SERVER_PORT + ": out of range");
    }

    @Test
    void applicationAndMigrationAccountsMustBeSeparate() {
        environment.setProperty(ConfigurationValidator.MIGRATION_DB_USERNAME, "cg_app");
        environment.setProperty(ConfigurationValidator.MIGRATION_DB_PASSWORD_FILE,
                environment.getProperty(ConfigurationValidator.APP_DB_PASSWORD_FILE));
        assertThatThrownBy(() -> validator.validate(environment))
                .isInstanceOf(ConfigurationException.class)
                .satisfies(e -> assertThat(((ConfigurationException) e).problems()).hasSize(2));
    }

    @Test
    void tlsPrivateKeyFollowsTheSecretFileRules() throws Exception {
        java.nio.file.Files.setPosixFilePermissions(material.serverKey(),
                java.nio.file.attribute.PosixFilePermissions.fromString("rw-r--r--"));
        assertThatThrownBy(() -> validator.validate(environment))
                .hasMessageContaining(ConfigurationValidator.TLS_PRIVATE_KEY_FILE
                        + ": file permissions give rights to group or others");
    }

    /** D-105: one secret file per account; a hard link is the same file under a second name. */
    @Test
    void applicationAndMigrationMayNotShareOneFileThroughAHardLink() throws Exception {
        java.nio.file.Path app = java.nio.file.Path.of(environment.getProperty(ConfigurationValidator.APP_DB_PASSWORD_FILE));
        java.nio.file.Path link = material.secretsDirectory().resolve("migration-hardlink");
        java.nio.file.Files.createLink(link, app);
        environment.setProperty(ConfigurationValidator.MIGRATION_DB_PASSWORD_FILE, link.toString());
        assertThatThrownBy(() -> validator.validate(environment))
                .isInstanceOf(ConfigurationException.class)
                .hasMessageContaining(ConfigurationValidator.MIGRATION_DB_PASSWORD_FILE + ": must differ from")
                .satisfies(e -> material.secretValues().forEach(s -> assertThat(e.getMessage()).doesNotContain(s)));
    }

    /** AT-194: an empty or blank value counts as missing; no default is used instead. */
    @ParameterizedTest
    @ValueSource(strings = {"", "   "})
    void blankValueIsMissing(String blank) {
        environment.setProperty(ConfigurationValidator.TLS_CERTIFICATE_FILE, blank);
        assertThatThrownBy(() -> validator.validate(environment))
                .satisfies(e -> assertThat(((ConfigurationException) e).problems())
                        .containsExactly(ConfigurationValidator.TLS_CERTIFICATE_FILE + ": missing"));
    }

    private MockEnvironment copyWithout(String key) {
        MockEnvironment copy = new MockEnvironment();
        for (String name : List.of(ConfigurationValidator.SERVER_ADDRESS, ConfigurationValidator.SERVER_PORT,
                ConfigurationValidator.TLS_CERTIFICATE_FILE, ConfigurationValidator.TLS_PRIVATE_KEY_FILE,
                ConfigurationValidator.APP_DB_URL, ConfigurationValidator.APP_DB_USERNAME,
                ConfigurationValidator.APP_DB_PASSWORD_FILE, ConfigurationValidator.MIGRATION_DB_URL,
                ConfigurationValidator.MIGRATION_DB_USERNAME, ConfigurationValidator.MIGRATION_DB_PASSWORD_FILE,
                ConfigurationValidator.DB_CA_CERTIFICATE_FILE)) {
            if (!name.equals(key)) {
                copy.setProperty(name, environment.getProperty(name));
            }
        }
        return copy;
    }
}
