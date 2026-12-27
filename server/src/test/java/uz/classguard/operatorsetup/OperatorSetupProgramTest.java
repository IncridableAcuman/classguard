package uz.classguard.operatorsetup;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uz.classguard.identity.internal.password.PasswordHashing;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;

/**
 * The operator setup command (D-64 as changed by the PO on 2026-12-27, D-246): makes an operator account with a one-time
 * password, gives a new one only to an account without an own password, records each use, and refuses wrong settings,
 * wrong accounts and a test database. The database itself refuses changes of an account in use.
 */
class OperatorSetupProgramTest {

    private static final Pattern PASSWORD = Pattern.compile("one-time password: (\\S+)");

    private static TestMaterial material;
    private static TestDatabase database;
    private static List<String> connection;

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        connection = database.operatorSetupArguments(material);
    }

    @AfterAll
    static void stop() {
        database.close();
        material.close();
    }

    @BeforeEach
    void empty() {
        sql("DELETE FROM app.operator_recovery_code; DELETE FROM app.operator_second_factor;"
                + " DELETE FROM app.operator_known_browser; DELETE FROM app.operator_session;"
                + " DELETE FROM app.operator_setup_link; DELETE FROM app.operator_account;");
    }

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    private record Run(int code, String out, String err) {
        String password() {
            Matcher matcher = PASSWORD.matcher(out);
            assertThat(matcher.find()).as(out).isTrue();
            return matcher.group(1);
        }
    }

    private static Run run(String... command) {
        List<String> arguments = new ArrayList<>(connection);
        arguments.addAll(List.of(command));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        int code = OperatorSetupProgram.run(arguments.toArray(String[]::new),
                new PrintStream(out, true, StandardCharsets.UTF_8), new PrintStream(err, true, StandardCharsets.UTF_8));
        return new Run(code, out.toString(StandardCharsets.UTF_8), err.toString(StandardCharsets.UTF_8));
    }

    private static String lastRecord() {
        return sql("SELECT action || '|' || result || '|' || coalesce(details->>'reason', '') FROM audit.platform_record"
                + " ORDER BY position DESC LIMIT 1;");
    }

    @Test
    void createsAnAccountWithAOneTimePasswordThatMustBeChanged() {
        Run run = run("--action=create", "--email=Ops@Example.org", "--name=  Platform Ops ");

        assertThat(run.code()).as(run.err()).isZero();
        String password = run.password();
        assertThat(password).matches("[a-zA-Z2-9]{4}(-[a-zA-Z2-9]{4}){3}");
        assertThat(sql("SELECT email, name, state, password_change_required, completed_at IS NOT NULL"
                + " FROM app.operator_account;")).isEqualTo("ops@example.org|Platform Ops|active|t|t");
        String hash = sql("SELECT password_hash FROM app.operator_account;");
        assertThat(hash).doesNotContain(password);
        assertThat(new PasswordHashing().matches(password, hash)).isTrue();
        assertThat(sql("SELECT actor_kind || '|' || actor_name || '|' || action || '|' || target_name"
                + " FROM audit.platform_record ORDER BY position DESC LIMIT 1;"))
                .isEqualTo("system|operator setup command|operator.created|Platform Ops");
        assertThat(sql("SELECT count(*) FROM audit.platform_record WHERE details::text LIKE '%" + password + "%';"))
                .isEqualTo("0");
    }

    @Test
    void refusesASecondAccountWithTheSameAddress() {
        assertThat(run("--action=create", "--email=ops@example.org", "--name=Ops").code()).isZero();

        Run again = run("--action=create", "--email=OPS@example.org", "--name=Other");

        assertThat(again.code()).isEqualTo(OperatorSetupProgram.REFUSED);
        assertThat(again.err()).contains("exists already");
        assertThat(again.out()).doesNotContain("one-time password:");
        assertThat(sql("SELECT count(*), max(name) FROM app.operator_account;")).isEqualTo("1|Ops");
        assertThat(lastRecord()).isEqualTo("operator.setup_refused|refused|account_exists");
    }

    @Test
    void reissuesForAnUnfinishedAccountAndEndsWhatTheOldPasswordOpened() {
        Run created = run("--action=create", "--email=ops@example.org", "--name=Ops");
        String operator = sql("SELECT id FROM app.operator_account;");
        sql("INSERT INTO app.operator_session (id, operator_id, token_hash, started_at, last_activity_at)"
                + " VALUES (gen_random_uuid(), '" + operator + "', repeat('a', 64), now(), now());"
                + " INSERT INTO app.operator_second_factor (operator_id, secret_ciphertext, key_id, created_at)"
                + " VALUES ('" + operator + "', repeat('A', 32), repeat('0', 16), now());"
                + " INSERT INTO app.operator_recovery_code (id, operator_id, code_hash, created_at)"
                + " VALUES (gen_random_uuid(), '" + operator + "', '$argon2id$x', now());");

        Run reissued = run("--action=reissue", "--email=ops@example.org");

        assertThat(reissued.code()).as(reissued.err()).isZero();
        assertThat(reissued.out()).contains("1 session(s) ended");
        String password = reissued.password();
        assertThat(password).isNotEqualTo(created.password());
        String hash = sql("SELECT password_hash FROM app.operator_account;");
        assertThat(new PasswordHashing().matches(password, hash)).isTrue();
        assertThat(new PasswordHashing().matches(created.password(), hash)).isFalse();
        assertThat(sql("SELECT count(*) FROM app.operator_session WHERE ended_at IS NULL;")).isEqualTo("0");
        assertThat(sql("SELECT end_reason FROM app.operator_session;")).isEqualTo("password_reissued");
        assertThat(sql("SELECT (SELECT count(*) FROM app.operator_second_factor)"
                + " + (SELECT count(*) FROM app.operator_recovery_code);")).isEqualTo("0");
        assertThat(lastRecord()).isEqualTo("operator.password_reissued|success|");
    }

    @Test
    void neverChangesAnAccountThatHasAnOwnPassword() {
        run("--action=create", "--email=ops@example.org", "--name=Ops");
        sql("UPDATE app.operator_account SET password_change_required = false, password_hash = '$argon2id$own';"
                + " INSERT INTO app.operator_second_factor (operator_id, secret_ciphertext, key_id, created_at)"
                + " SELECT id, repeat('A', 32), repeat('0', 16), now() FROM app.operator_account;");

        Run reissued = run("--action=reissue", "--email=ops@example.org");

        assertThat(reissued.code()).isEqualTo(OperatorSetupProgram.REFUSED);
        assertThat(reissued.err()).contains("never changes an account in use");
        assertThat(sql("SELECT password_hash FROM app.operator_account;")).isEqualTo("$argon2id$own");
        assertThat(sql("SELECT count(*) FROM app.operator_second_factor;")).isEqualTo("1");
        assertThat(lastRecord()).isEqualTo("operator.setup_refused|refused|own_password_set");
        assertThat(run("--action=reissue", "--email=nobody@example.org").code())
                .isEqualTo(OperatorSetupProgram.REFUSED);
        assertThat(lastRecord()).isEqualTo("operator.setup_refused|refused|unknown_account");
    }

    /** The restrictive row rules of 0060: even a faulty command cannot take over or delete from an account in use. */
    @Test
    void theDatabaseRefusesChangesOfAnAccountInUse() {
        run("--action=create", "--email=ops@example.org", "--name=Ops");
        sql("UPDATE app.operator_account SET password_change_required = false;"
                + " INSERT INTO app.operator_second_factor (operator_id, secret_ciphertext, key_id, created_at)"
                + " SELECT id, repeat('A', 32), repeat('0', 16), now() FROM app.operator_account;");

        String asCommand = "SET ROLE classguard_operator_setup;"
                + " SELECT set_config('classguard.context', 'platform', false);";
        assertThat(sql(asCommand + " WITH u AS (UPDATE app.operator_account SET password_hash = '$argon2id$taken'"
                + " RETURNING 1) SELECT count(*) FROM u;")).endsWith("0");
        assertThat(sql(asCommand + " WITH d AS (DELETE FROM app.operator_second_factor RETURNING 1)"
                + " SELECT count(*) FROM d;")).endsWith("0");
        assertThatThrownBy(() -> sql(asCommand + " SELECT count(*) FROM app.user_account;"))
                .hasMessageContaining("permission denied");
        assertThat(sql("SELECT password_hash <> '$argon2id$taken' FROM app.operator_account;")).isEqualTo("t");
    }

    @Test
    void refusesWrongSettingsWithoutConnecting() {
        Run run = run("--action=delete", "--email=not-an-address", "--name=x");

        assertThat(run.code()).isEqualTo(OperatorSetupProgram.CONFIGURATION);
        assertThat(run.err()).contains("action: create or reissue").contains("email: not a valid e-mail address");
        assertThat(run("--action=create", "--email=ops@example.org").err()).contains("name: 1 to 200 characters");
        assertThat(run("--action=reissue", "--email=ops@example.org", "--name=x").err())
                .contains("name: only with create");
        assertThat(run("--action=create", "--email=ops@example.org", "--name=x", "--password=secret").err())
                .contains("password: unknown setting");
    }

    @Test
    void refusesTheApplicationAccountAndATestDatabase() {
        List<String> app = new ArrayList<>(connection);
        app.replaceAll(a -> a.startsWith("--classguard.operator-setup.username=")
                ? "--classguard.operator-setup.username=classguard_app" : a);
        app.addAll(List.of("--action=create", "--email=ops@example.org", "--name=Ops"));
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        int code = OperatorSetupProgram.run(app.toArray(String[]::new), new PrintStream(new ByteArrayOutputStream()),
                new PrintStream(err, true, StandardCharsets.UTF_8));
        assertThat(code).isEqualTo(OperatorSetupProgram.CONFIGURATION);
        assertThat(err.toString(StandardCharsets.UTF_8)).contains("must differ from the application account");

        List<String> arguments = new ArrayList<>(connection);
        arguments.addAll(List.of("--action=create", "--email=ops@example.org", "--name=Ops"));
        ByteArrayOutputStream refused = new ByteArrayOutputStream();
        int marked = OperatorSetupProgram.run(arguments.toArray(String[]::new),
                new PrintStream(new ByteArrayOutputStream()), new PrintStream(refused, true, StandardCharsets.UTF_8),
                isMarked -> "test mark refused");
        assertThat(marked).isEqualTo(OperatorSetupProgram.DATABASE);
        assertThat(refused.toString(StandardCharsets.UTF_8)).contains("test mark refused");
        assertThat(sql("SELECT count(*) FROM app.operator_account;")).isEqualTo("0");
    }
}
