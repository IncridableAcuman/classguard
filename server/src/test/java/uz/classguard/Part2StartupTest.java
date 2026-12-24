package uz.classguard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ConfigurableApplicationContext;
import uz.classguard.platform.internal.config.ConfigurationException;
import uz.classguard.support.TestMaterial;

/**
 * M1 part 2 at the level of the whole start: other Spring property sources cannot bypass the rule of
 * D-105 (AT-197), and no secret appears in any output, even with --debug and TRACE logging (AT-198).
 */
@ExtendWith(OutputCaptureExtension.class)
class Part2StartupTest {

    private TestMaterial material;

    @BeforeEach
    void setUp() {
        material = TestMaterial.create().withTls();
    }

    @AfterEach
    void tearDown() {
        material.close();
    }

    @Test
    void springApplicationJsonCannotCarryASecret(CapturedOutput output) {
        String fake = fake();
        List<String> arguments = material.validArguments(0);
        arguments.add("--spring.application.json={\"spring.datasource.password\":\"" + fake + "\"}");
        assertRefused(arguments, "spring.datasource.password");
        assertThat(output.getAll()).doesNotContain(fake);
        assertNoSecret(output);
    }

    @Test
    void additionalConfigurationFileCannotCarryASecret(CapturedOutput output) {
        String fake = fake();
        Path extra = material.writePrivate(material.root().resolve("extra.properties"),
                "spring.liquibase.password=" + fake + "\n");
        List<String> arguments = material.validArguments(0);
        arguments.add("--spring.config.additional-location=file:" + extra);
        assertRefused(arguments, "spring.liquibase.password");
        assertThat(output.getAll()).doesNotContain(fake);
        assertNoSecret(output);
    }

    @Test
    void jvmSystemPropertyCannotCarryASecret(CapturedOutput output) {
        String fake = fake();
        System.setProperty("classguard.database.application.password", fake);
        try {
            assertRefused(material.validArguments(0), "classguard.database.application.password");
        } finally {
            System.clearProperty("classguard.database.application.password");
        }
        assertThat(output.getAll()).doesNotContain(fake);
        assertNoSecret(output);
    }

    /** AT-198: diagnostic output (--debug) and TRACE logging during a normal start show no secret. */
    @Test
    void debugAndTraceOutputShowNoSecret(CapturedOutput output) {
        List<String> arguments = new ArrayList<>(material.validArguments(0));
        arguments.add("--debug");
        arguments.add("--logging.level.root=TRACE");
        try (ConfigurableApplicationContext context = new SpringApplicationBuilder(ClassGuardApplication.class)
                .run(arguments.toArray(String[]::new))) {
            assertThat(context.isRunning()).isTrue();
        }
        assertThat(output.getAll()).contains("CONDITIONS EVALUATION REPORT"); // proves --debug was active
        assertNoSecret(output);
    }

    private static void assertRefused(List<String> arguments, String key) {
        assertThatThrownBy(() -> new SpringApplicationBuilder(ClassGuardApplication.class)
                .run(arguments.toArray(String[]::new)).close())
                .satisfies(e -> {
                    Throwable root = e;
                    while (root.getCause() != null) {
                        root = root.getCause();
                    }
                    assertThat(root).isInstanceOf(ConfigurationException.class).hasMessageContaining(key);
                });
    }

    private void assertNoSecret(CapturedOutput output) {
        for (String secret : material.secretValues()) {
            assertThat(output.getAll()).doesNotContain(secret);
        }
    }

    private static String fake() {
        return "fake-" + UUID.randomUUID();
    }
}
