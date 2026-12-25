package uz.classguard.insecure;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import uz.classguard.migration.InsecureTestMigration;
import uz.classguard.migration.MigrationProgram;
import uz.classguard.platform.internal.storage.StructureVersion;
import uz.classguard.retention.InsecureTestRetention;
import uz.classguard.retention.RetentionProgram;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;

/**
 * AT-004 (SECURITY_ARCHITECTURE §2.2): the insecure-test build has its own migration and retention commands, which
 * accept only a database with the test mark; the normal commands refuse such a database.
 */
class InsecureTestCommandsTest {

    private static TestMaterial material;

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
    }

    @AfterAll
    static void stop() {
        material.close();
    }

    private record Run(int code, String err) {
    }

    private interface Command {
        int run(String[] arguments, PrintStream out, PrintStream err);
    }

    private static Run run(Command command, List<String> arguments) {
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        int code = command.run(arguments.toArray(String[]::new),
                new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8),
                new PrintStream(err, true, StandardCharsets.UTF_8));
        return new Run(code, err.toString(StandardCharsets.UTF_8));
    }

    @Test
    void theInsecureMigrationRunsOnlyOnATestDatabase() {
        try (TestDatabase database = TestDatabase.dedicatedWithoutMigration("localhost")) {
            Run unmarked = run(InsecureTestMigration::run, database.migrationArguments(material));
            assertThat(unmarked.code()).isEqualTo(3);
            assertThat(unmarked.err()).contains("has no test mark");

            database.admin("classguard", "INSERT INTO mark.test_mark (singleton) VALUES (true);");
            Run marked = run(InsecureTestMigration::run, database.migrationArguments(material));
            assertThat(marked.code()).as(marked.err()).isZero();
            assertThat(database.admin("classguard", "SELECT version FROM app.structure_version;"))
                    .isEqualTo(String.valueOf(StructureVersion.EXPECTED));
            assertThat(run(MigrationProgram::run, database.migrationArguments(material)).err())
                    .contains("this database has the test mark");
        }
    }

    @Test
    void theInsecureRetentionRunsOnlyOnATestDatabase() {
        try (TestDatabase database = TestDatabase.dedicated("localhost")) {
            Run unmarked = run(InsecureTestRetention::run, database.retentionArguments(material));
            assertThat(unmarked.code()).isEqualTo(3);
            assertThat(unmarked.err()).contains("has no test mark");

            database.admin("classguard", "INSERT INTO mark.test_mark (singleton) VALUES (true);");
            Run marked = run(InsecureTestRetention::run, database.retentionArguments(material));
            assertThat(marked.code()).as(marked.err()).isZero();
            Run normal = run(RetentionProgram::run, database.retentionArguments(material));
            assertThat(normal.code()).isEqualTo(3);
            assertThat(normal.err()).contains("this database has the test mark");
        }
    }
}
