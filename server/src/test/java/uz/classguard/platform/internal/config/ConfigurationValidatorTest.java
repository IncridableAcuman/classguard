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
        // Part 3: public certificate of the database authority (P3-7 A).
        environment.setProperty(ConfigurationValidator.DB_CA_CERTIFICATE_FILE, material.caCertificate().toString());
        environment.setProperty(ConfigurationValidator.SIGN_IN_FAILURE_KEY_FILE,
                material.secretFile("sign-in-failure-key").toString());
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
        assertThat(configuration.toString()).satisfies(text ->
                material.secretValues().forEach(secret -> assertThat(text).doesNotContain(secret)));
    }

    /** AT-194: a missing required value refuses the start; only the key is named. */
    @ParameterizedTest
    @ValueSource(strings = {
        ConfigurationValidator.SERVER_ADDRESS, ConfigurationValidator.SERVER_PORT,
        ConfigurationValidator.TLS_CERTIFICATE_FILE, ConfigurationValidator.TLS_PRIVATE_KEY_FILE,
        ConfigurationValidator.APP_DB_URL, ConfigurationValidator.APP_DB_USERNAME,
        ConfigurationValidator.APP_DB_PASSWORD_FILE, ConfigurationValidator.DB_CA_CERTIFICATE_FILE,
        ConfigurationValidator.SIGN_IN_FAILURE_KEY_FILE})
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
        environment.setProperty(ConfigurationValidator.APP_DB_USERNAME, "Robert'); DROP");
        assertThatThrownBy(() -> validator.validate(environment))
                .isInstanceOf(ConfigurationException.class)
                .satisfies(e -> {
                    List<String> problems = ((ConfigurationException) e).problems();
                    assertThat(problems).hasSize(4);
                    assertThat(problems).anyMatch(p -> p.startsWith(ConfigurationValidator.SERVER_ADDRESS + ":"))
                            .anyMatch(p -> p.startsWith(ConfigurationValidator.SERVER_PORT + ":"))
                            .anyMatch(p -> p.startsWith(ConfigurationValidator.APP_DB_URL + ":"))
                            .anyMatch(p -> p.startsWith(ConfigurationValidator.APP_DB_USERNAME + ":"));
                    assertThat(e.getMessage()).doesNotContain(secret).doesNotContain("0.0.0.0")
                            .doesNotContain("not-a-port-77").doesNotContain("Robert");
                });
    }

    @Test
    void portOutOfRangeIsRefused() {
        environment.setProperty(ConfigurationValidator.SERVER_PORT, "70000");
        assertThatThrownBy(() -> validator.validate(environment))
                .hasMessageContaining(ConfigurationValidator.SERVER_PORT + ": out of range");
    }

    @Test
    void tlsPrivateKeyFollowsTheSecretFileRules() throws Exception {
        java.nio.file.Files.setPosixFilePermissions(material.serverKey(),
                java.nio.file.attribute.PosixFilePermissions.fromString("rw-r--r--"));
        assertThatThrownBy(() -> validator.validate(environment))
                .hasMessageContaining(ConfigurationValidator.TLS_PRIVATE_KEY_FILE
                        + ": file permissions give rights to group or others");
    }

    // P3-3 M-3: the server has no migration account, so the checks "both accounts with the same name" (AT-195)
    // and "one file for both accounts, also through a hard link" (AT-196, D-105) move to the start of the
    // migration program (part 4). The refusal of migration keys is tested in StorageConfigurationGuardTest (C2).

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
                ConfigurationValidator.APP_DB_PASSWORD_FILE, ConfigurationValidator.DB_CA_CERTIFICATE_FILE,
                ConfigurationValidator.SIGN_IN_FAILURE_KEY_FILE)) {
            if (!name.equals(key)) {
                copy.setProperty(name, environment.getProperty(name));
            }
        }
        return copy;
    }

    /** D-158: the agent TLS name is optional; without it the server has no agent address. */
    @Test
    void theAgentNameIsOptional() {
        assertThat(validator.validate(environment).agentTls()).isNull();
    }

    @Test
    void theAgentNameIsAcceptedWithItsCertificate() {
        environment.setProperty(ConfigurationValidator.AGENT_SERVER_NAME, TestMaterial.AGENT_NAME);
        environment.setProperty(ConfigurationValidator.AGENT_TLS_CERTIFICATE_FILE,
                material.agentCertificate().toString());
        environment.setProperty(ConfigurationValidator.AGENT_TLS_PRIVATE_KEY_FILE, material.agentKey().toString());
        ClassGuardConfiguration.AgentTls agent = validator.validate(environment).agentTls();
        assertThat(agent.serverName()).isEqualTo(TestMaterial.AGENT_NAME);
        assertThat(agent.privateKeyFile()).isEqualTo(material.agentKey());
    }

    @Test
    void theAgentSettingsComeTogether() {
        environment.setProperty(ConfigurationValidator.AGENT_SERVER_NAME, TestMaterial.AGENT_NAME);
        assertThatThrownBy(() -> validator.validate(environment)).isInstanceOf(ConfigurationException.class)
                .satisfies(e -> assertThat(((ConfigurationException) e).problems()).singleElement()
                        .asString().contains("must be given together"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"localhost", "127.0.0.1", "Agent.Example.org", "agent..example", "-agent.example",
        "agent.example."})
    void theAgentNameMustBeALowerCaseDnsNameWithADot(String name) {
        environment.setProperty(ConfigurationValidator.AGENT_SERVER_NAME, name);
        environment.setProperty(ConfigurationValidator.AGENT_TLS_CERTIFICATE_FILE,
                material.agentCertificate().toString());
        environment.setProperty(ConfigurationValidator.AGENT_TLS_PRIVATE_KEY_FILE, material.agentKey().toString());
        assertThatThrownBy(() -> validator.validate(environment)).isInstanceOf(ConfigurationException.class)
                .satisfies(e -> assertThat(((ConfigurationException) e).problems())
                        .containsExactly(ConfigurationValidator.AGENT_SERVER_NAME
                                + ": not a lower-case DNS name with a dot"));
    }

    @Test
    void theAgentKeyFollowsTheSecretFileRules() throws Exception {
        java.nio.file.Files.setPosixFilePermissions(material.agentKey(),
                java.nio.file.attribute.PosixFilePermissions.fromString("rw-r--r--"));
        environment.setProperty(ConfigurationValidator.AGENT_SERVER_NAME, TestMaterial.AGENT_NAME);
        environment.setProperty(ConfigurationValidator.AGENT_TLS_CERTIFICATE_FILE,
                material.agentCertificate().toString());
        environment.setProperty(ConfigurationValidator.AGENT_TLS_PRIVATE_KEY_FILE, material.agentKey().toString());
        assertThatThrownBy(() -> validator.validate(environment)).isInstanceOf(ConfigurationException.class)
                .satisfies(e -> assertThat(((ConfigurationException) e).problems()).singleElement().asString()
                        .startsWith(ConfigurationValidator.AGENT_TLS_PRIVATE_KEY_FILE));
    }
}
