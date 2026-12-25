package uz.classguard.retention;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;

/**
 * The retention program (DATABASE_ARCHITECTURE §3, D-41, D-53): deletes failed sign-ins after 24 hours with its own
 * account, records the run, and refuses wrong settings, wrong accounts and a test database.
 */
class RetentionProgramTest {

    private static TestMaterial material;
    private static TestDatabase database;

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
    }

    @AfterAll
    static void stop() {
        database.close();
        material.close();
    }

    @BeforeEach
    void empty() {
        sql("TRUNCATE app.sign_in_failure;");
    }

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    private record Run(int code, String out, String err) {
    }

    private static Run run(List<String> arguments) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        int code = RetentionProgram.run(arguments.toArray(String[]::new),
                new PrintStream(out, true, StandardCharsets.UTF_8), new PrintStream(err, true, StandardCharsets.UTF_8));
        return new Run(code, out.toString(StandardCharsets.UTF_8), err.toString(StandardCharsets.UTF_8));
    }

    private static void failures(int count, String age) {
        sql("INSERT INTO app.sign_in_failure (id, key_hash, network, occurred_at, kind, state)"
                + " SELECT gen_random_uuid(), repeat('a', 64), '192.0.2.1', now() - interval '" + age + "',"
                + " 'password', 'failure' FROM generate_series(1, " + count + ");");
    }

    @Test
    void deletesFailuresOlderThan24HoursAndRecordsTheRun() {
        failures(3, "25 hours");
        failures(2, "23 hours");
        sql("INSERT INTO app.sign_in_failure (id, key_hash, network, occurred_at, kind, wait_limit, state)"
                + " VALUES (gen_random_uuid(), repeat('b', 64), '192.0.2.2', now() - interval '30 hours',"
                + " 'wait_start', 'account_address', 'failure');");

        Run run = run(database.retentionArguments(material));

        assertThat(run.code()).as(run.err()).isZero();
        assertThat(run.out()).contains("retention: done; 4 failed sign-in(s) deleted");
        assertThat(sql("SELECT count(*), bool_and(occurred_at > now() - interval '24 hours')"
                + " FROM app.sign_in_failure;")).isEqualTo("2|t");
        assertThat(sql("SELECT actor_kind, details->>'deleted' FROM audit.platform_record"
                + " WHERE action = 'retention.sign_in_failures_deleted' ORDER BY position DESC LIMIT 1;"))
                .isEqualTo("system|4");
    }

    @Test
    void deletesLargeTablesInBatches() {
        failures(10_001, "2 days");
        Run run = run(database.retentionArguments(material));
        assertThat(run.code()).as(run.err()).isZero();
        assertThat(run.out()).contains("10001 failed sign-in(s) deleted");
        assertThat(sql("SELECT count(*) FROM app.sign_in_failure;")).isEqualTo("0");
    }

    @Test
    void refusesWrongSettingsWithoutShowingValues() {
        List<String> arguments = new ArrayList<>(database.retentionArguments(material));
        arguments.set(1, "--classguard.retention.username=classguard_app");
        Run app = run(arguments);
        assertThat(app.code()).isEqualTo(2);
        assertThat(app.err()).contains("must differ from the application account");

        Run unknown = run(List.of("--classguard.retention.password=secret-value"));
        assertThat(unknown.code()).isEqualTo(2);
        assertThat(unknown.err()).contains("unknown setting").contains("classguard.retention.url: missing")
                .doesNotContain("secret-value");
    }

    /** The retention account has only the rights of its task. */
    @Test
    void theAccountHasOnlyTheRightsOfItsTask() {
        for (String statement : List.of("SELECT count(*) FROM app.user_account;",
                "INSERT INTO app.sign_in_failure (id, key_hash, network, occurred_at, kind)"
                        + " VALUES (gen_random_uuid(), repeat('a', 64), 'x', now(), 'password');",
                "DELETE FROM audit.platform_record;", "TRUNCATE app.sign_in_failure;",
                "SELECT count(*) FROM app.operator_account;")) {
            assertThat(database.psql("classguard", "SET ROLE classguard_retention; " + statement).getExitCode())
                    .as(statement).isNotZero();
        }
    }

    /** AT-004: the normal retention program refuses a database with the test mark. */
    @Test
    void refusesATestDatabase() {
        try (TestDatabase marked = TestDatabase.dedicated("localhost")) {
            marked.admin("classguard", "INSERT INTO mark.test_mark (singleton) VALUES (true);");
            Run run = run(marked.retentionArguments(material));
            assertThat(run.code()).isEqualTo(3);
            assertThat(run.err()).contains("this database has the test mark");
        }
    }
}
