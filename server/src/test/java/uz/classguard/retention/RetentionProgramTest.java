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
        sql("TRUNCATE app.sign_in_failure; DELETE FROM app.enrollment_token;");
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
        assertThat(run.out()).contains("retention: done; 4 failed sign-in(s) deleted;");
        assertThat(sql("SELECT count(*), bool_and(occurred_at > now() - interval '24 hours')"
                + " FROM app.sign_in_failure;")).isEqualTo("2|t");
        assertThat(sql("SELECT actor_kind, details->>'deleted' FROM audit.platform_record"
                + " WHERE action = 'retention.sign_in_failures_deleted' ORDER BY position DESC LIMIT 1;"))
                .isEqualTo("system|4");
    }

    private static final String ORG_A = "aaaaaaaa-0000-4000-8000-000000000001";
    private static final String ORG_B = "bbbbbbbb-0000-4000-8000-000000000002";

    /** Two organizations, each with an owner and a started audit chain; nothing if they exist. */
    private static void organizations() {
        sql("INSERT INTO app.organization (id, sign_in_name, display_name, state, created_at, revision) VALUES"
                + " ('" + ORG_A + "', 'retention-a', 'A', 'active', now(), 1),"
                + " ('" + ORG_B + "', 'retention-b', 'B', 'active', now(), 1) ON CONFLICT DO NOTHING;"
                + " INSERT INTO app.user_account (organization_id, id, email, name, role, state, password_hash,"
                + " created_at, revision) SELECT id, id, 'owner@example.org', 'Owner', 'owner', 'active',"
                + " '$argon2id$x', now(), 1 FROM app.organization WHERE id IN ('" + ORG_A + "', '" + ORG_B + "')"
                + " ON CONFLICT DO NOTHING;"
                + " INSERT INTO app.organization_chain SELECT id, 0, repeat('0', 64) FROM app.organization"
                + " WHERE id IN ('" + ORG_A + "', '" + ORG_B + "') ON CONFLICT DO NOTHING;");
    }

    /** A token created {@code created} ago; cancelled {@code cancelled} ago or never. */
    private static void token(String organization, String label, String created, String cancelled) {
        String cancelledAt = cancelled == null ? "NULL" : "now() - interval '" + cancelled + "'";
        sql("INSERT INTO app.enrollment_token (organization_id, id, token_hash, label, state, created_at, created_by,"
                + " created_by_name, expires_at, cancelled_at, cancelled_by_name) VALUES ('" + organization + "',"
                + " gen_random_uuid(), encode(sha256(convert_to('" + label + "', 'UTF8')), 'hex'), '" + label + "', '"
                + (cancelled == null ? "open" : "cancelled") + "', now() - interval '" + created + "', '"
                + organization + "', 'Owner', now() - interval '" + created + "' + interval '24 hours', "
                + cancelledAt + ", " + (cancelled == null ? "NULL" : "'Owner'") + ");");
    }

    /** SRS §7.1 EnrollmentToken: deleted 30 days after the end, per organization, with a record; audit kept. */
    @Test
    void deletesEnrollmentTokens30DaysAfterTheirEnd() {
        organizations();
        token(ORG_A, "open", "1 hour", null);
        token(ORG_A, "expired-29-days", "30 days", null);
        token(ORG_A, "expired-31-days", "32 days", null);
        token(ORG_A, "cancelled-31-days", "40 days", "31 days");
        token(ORG_A, "cancelled-29-days", "29 days 1 hour", "29 days");
        token(ORG_A, "expired-31-cancelled-1", "32 days", "1 day");
        token(ORG_B, "b-expired-31-days", "32 days", null);
        token(ORG_B, "b-open", "1 hour", null);
        sql("INSERT INTO audit.organization_record (organization_id, position, id, stored_at, actor_kind, action,"
                + " result, target_kind, details, previous_value, chain_value) VALUES ('" + ORG_A + "', 99,"
                + " gen_random_uuid(), now(), 'user', 'enrollment.token_created', 'success', 'enrollment_token',"
                + " '{}', repeat('0', 64), repeat('1', 64));");

        Run run = run(database.retentionArguments(material));

        assertThat(run.code()).as(run.err()).isZero();
        assertThat(run.out()).contains("4 enrollment token(s) deleted in 2 of 2 organization(s)");
        assertThat(sql("SELECT string_agg(label, ',' ORDER BY label) FROM app.enrollment_token;"))
                .isEqualTo("b-open,cancelled-29-days,expired-29-days,open");
        assertThat(sql("SELECT organization_id || ':' || (details->>'deleted') FROM audit.organization_record"
                + " WHERE action = 'retention.enrollment_tokens_deleted' ORDER BY organization_id;"))
                .isEqualTo(ORG_A + ":3\n" + ORG_B + ":1");
        assertThat(sql("SELECT count(*) FROM audit.organization_record WHERE action = 'enrollment.token_created';"))
                .isEqualTo("1");
        assertThat(sql("SELECT details->>'deleted' FROM audit.platform_record"
                + " WHERE action = 'retention.enrollment_tokens_deleted' ORDER BY position DESC LIMIT 1;"))
                .isEqualTo("4");

        Run again = run(database.retentionArguments(material));
        assertThat(again.out()).contains("0 enrollment token(s) deleted in 0 of 2 organization(s)");
        assertThat(sql("SELECT count(*) FROM app.enrollment_token;")).isEqualTo("4");
    }

    /** No stored record about the deletion, no deletion (FR-ORG-005): the run fails and the token stays. */
    @Test
    void aTokenStaysWhenTheRecordOfItsDeletionCannotBeStored() {
        organizations();
        token(ORG_A, "expired-40-days", "41 days", null);
        sql("DELETE FROM app.organization_chain WHERE organization_id = '" + ORG_A + "';");
        try {
            Run run = run(database.retentionArguments(material));
            assertThat(run.code()).isEqualTo(3);
            assertThat(sql("SELECT count(*) FROM app.enrollment_token;")).isEqualTo("1");
        } finally {
            sql("INSERT INTO app.organization_chain VALUES ('" + ORG_A + "', 0, repeat('0', 64))"
                    + " ON CONFLICT DO NOTHING;");
        }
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

        List<String> slow = new ArrayList<>(database.retentionArguments(material));
        slow.add("--classguard.retention.connect-timeout=121");
        Run tooLong = run(slow);
        assertThat(tooLong.code()).isEqualTo(2);
        assertThat(tooLong.err()).contains("classguard.retention.connect-timeout: a whole number of seconds");
        slow.set(slow.size() - 1, "--classguard.retention.connect-timeout=30");
        Run accepted = run(slow);
        assertThat(accepted.code()).as(accepted.err()).isZero();
    }

    /** The retention account has only the rights of its task: it may remove old audit records, never change one. */
    @Test
    void theAccountHasOnlyTheRightsOfItsTask() {
        for (String statement : List.of("SELECT count(*) FROM app.user_account;",
                "INSERT INTO app.sign_in_failure (id, key_hash, network, occurred_at, kind)"
                        + " VALUES (gen_random_uuid(), repeat('a', 64), 'x', now(), 'password');",
                "UPDATE audit.platform_record SET actor_name = 'x';", "TRUNCATE app.sign_in_failure;",
                "SELECT count(*) FROM app.operator_account;", "SELECT token_hash FROM app.enrollment_token;",
                "SELECT label FROM app.enrollment_token;", "UPDATE app.enrollment_token SET state = 'cancelled';",
                "UPDATE audit.organization_record SET actor_name = 'x';", "SELECT * FROM lookup.organization_list(NULL, 10);",
                "SELECT count(*) FROM app.device;")) {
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

    /**
     * Device map 13.10 (SRS §7.1 AuditEvent: 1 year; FR-AUD-002 main flow 4): records older than one year are removed
     * from the beginning of the chain with a record of the last removed position, and the rest stays verifiable.
     */
    @Test
    void removesAuditRecordsOlderThanOneYearAndKeepsTheChainVerifiable() {
        organizations();
        java.util.UUID orgId = java.util.UUID.fromString(ORG_A);
        uz.classguard.platform.api.OrganizationId org = new uz.classguard.platform.api.OrganizationId(orgId);
        try (uz.classguard.support.TestStorage storage = new uz.classguard.support.TestStorage(database, material)) {
            uz.classguard.audit.api.AuditLog audit = uz.classguard.audit.internal.TestAuditLogs.real();
            long start = Long.parseLong(sql("SELECT last_position FROM app.organization_chain WHERE organization_id"
                    + " = '" + ORG_A + "';"));
            for (int i = 0; i < 5; i++) {
                storage.storage().inOrganization(org, uz.classguard.platform.api.Access.READ_WRITE,
                        s -> audit.recordInOrganization(s, new uz.classguard.audit.api.AuditRecord("r",
                                uz.classguard.audit.api.ActorKind.SYSTEM, null, null, null, "user.changed",
                                uz.classguard.audit.api.AuditResult.SUCCESS, null, null, null,
                                new java.util.TreeMap<>())));
            }
            // A part for the month 400 days ago, then the first three new records (and every older one) move there.
            sql("DO $$ DECLARE m date := date_trunc('month', now() - interval '400 days')::date; BEGIN"
                    + " EXECUTE format('CREATE TABLE IF NOT EXISTS audit.organization_record_old_%s PARTITION OF"
                    + " audit.organization_record FOR VALUES FROM (%L) TO (%L)', to_char(m, 'YYYY_MM'), m,"
                    + " (m + interval '1 month')::date); END $$;"
                    + " UPDATE audit.organization_record SET stored_at = now() - interval '400 days'"
                    + " WHERE organization_id = '" + ORG_A + "' AND position <= " + (start + 3) + ";");

            Run run = run(database.retentionArguments(material));

            assertThat(run.code()).as(run.err()).isZero();
            assertThat(run.out()).contains("audit record(s) older than one year removed");
            assertThat(sql("SELECT min(position) FROM audit.organization_record WHERE organization_id = '" + ORG_A
                    + "';")).isEqualTo(Long.toString(start + 4));
            assertThat(sql("SELECT (details ->> 'last_removed_position') || '|' || (details ->> 'removed')"
                    + " FROM audit.organization_record WHERE organization_id = '" + ORG_A + "' AND action ="
                    + " 'audit.records_removed' ORDER BY position DESC LIMIT 1;"))
                    .isEqualTo((start + 3) + "|" + (start + 3));
            assertThat(new uz.classguard.audit.internal.ChainCheck(storage.storage()).verify(org, List.of())
                    .problemCount()).isZero();

            // A second run removes nothing more in this chain.
            String before = sql("SELECT count(*) FROM audit.organization_record WHERE organization_id = '" + ORG_A
                    + "';");
            assertThat(run(database.retentionArguments(material)).code()).isZero();
            assertThat(sql("SELECT count(*) FROM audit.organization_record WHERE organization_id = '" + ORG_A
                    + "';")).isEqualTo(before);
        }
    }
}
