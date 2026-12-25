package uz.classguard.insecure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ConfigurableApplicationContext;
import uz.classguard.identity.internal.signin.PasswordOnlyCompletion;
import uz.classguard.identity.internal.signin.SignInCompletion;
import uz.classguard.platform.internal.storage.TestDatabaseOnly;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;

/**
 * AT-004 build part (SECURITY_ARCHITECTURE §2.2): the insecure-test build starts only on a database with the test mark
 * and only on a loopback address, warns at the start, and replaces the completion of sign-in. The normal program's
 * refusal of a marked database is tested in {@code DatabaseStartupTest}.
 */
@ExtendWith(OutputCaptureExtension.class)
class InsecureTestBuildTest {

    private static TestMaterial material;
    private static TestDatabase database;

    @BeforeAll
    static void start() {
        material = TestMaterial.create().withTls();
        database = TestDatabase.dedicated("localhost");
    }

    @AfterAll
    static void stop() {
        database.close();
        material.close();
    }

    private static ConfigurableApplicationContext run(List<String> arguments) {
        return InsecureTestApplication.builder().run(arguments.toArray(String[]::new));
    }

    private static void assertRefused(List<String> arguments, String message) {
        assertThatThrownBy(() -> run(arguments).close()).satisfies(e -> {
            StringBuilder messages = new StringBuilder();
            for (Throwable t = e; t != null; t = t.getCause()) {
                messages.append(t.getMessage()).append('\n');
            }
            assertThat(messages.toString()).contains(message);
        });
    }

    @Test
    void startsOnlyOnATestDatabaseAndWarns(CapturedOutput output) {
        List<String> arguments = material.validArguments(0, database);
        assertRefused(arguments, TestDatabaseOnly.REFUSAL);

        database.admin("classguard", "INSERT INTO mark.test_mark (singleton) VALUES (true) ON CONFLICT DO NOTHING;");
        try (ConfigurableApplicationContext server = run(arguments)) {
            assertThat(server.getBean(SignInCompletion.class)).isInstanceOf(PasswordOnlyCompletion.class);
        }
        assertThat(output.getAll()).contains(InsecureTestApplication.WARNING);
    }

    @Test
    void startsOnlyOnALoopbackAddress() {
        List<String> arguments = new ArrayList<>(material.validArguments(0, database));
        arguments.add("--classguard.server.address=0.0.0.0");
        assertRefused(arguments, "must be a loopback address");
    }
}
