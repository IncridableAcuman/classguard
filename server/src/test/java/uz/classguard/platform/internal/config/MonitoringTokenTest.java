package uz.classguard.platform.internal.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import uz.classguard.platform.api.MonitoringToken;
import uz.classguard.support.TestMaterial;

/** Map 19.8 (D-230): the monitoring token comes from a secret file of at least 32 characters, or there is none. */
class MonitoringTokenTest {

    private static final String VALUE = "m0n1t0r-q2H1y9bW0cXnU4mJ7sPzA6kLrT3v";

    @Test
    void readFromTheSecretFile() {
        try (TestMaterial material = TestMaterial.create()) {
            MockEnvironment environment = new MockEnvironment().withProperty(FileServerKeys.MONITORING_TOKEN_FILE,
                    material.writePrivate(material.secretsDirectory().resolve("monitoring"), VALUE + "\n").toString());
            MonitoringToken token = new FileServerKeys().monitoringToken(environment);
            assertThat(token.configured()).isTrue();
            assertThat(token.matches(VALUE)).isTrue();
            assertThat(token.matches(VALUE + "x")).isFalse();
            assertThat(token.matches("")).isFalse();
            assertThat(token.matches(null)).isFalse();
            assertThat(token.toString()).doesNotContain(VALUE);
        }
    }

    @Test
    void absentOrShort() {
        assertThat(new FileServerKeys().monitoringToken(new MockEnvironment()).configured()).isFalse();
        try (TestMaterial material = TestMaterial.create()) {
            MockEnvironment environment = new MockEnvironment().withProperty(FileServerKeys.MONITORING_TOKEN_FILE,
                    material.writePrivate(material.secretsDirectory().resolve("short"), "too-short").toString());
            assertThatThrownBy(() -> new FileServerKeys().monitoringToken(environment))
                    .isInstanceOf(ConfigurationException.class).hasMessageContaining("at least 32");
        }
    }
}
