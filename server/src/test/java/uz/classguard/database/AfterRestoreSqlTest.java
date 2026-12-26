package uz.classguard.database;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import uz.classguard.audit.internal.TestAuditLogs;
import uz.classguard.organization.api.CreationResult;
import uz.classguard.organization.api.NewOrganization;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.organization.internal.TestOrganizations;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/**
 * The closing step after a restore (database/backup/after-restore.sql, D-217) on the real structure: every session,
 * known browser, open invitation, enrollment token, room enrollment code, password reset and setup link ends, of
 * every organization and of the platform, and the file can run twice.
 */
class AfterRestoreSqlTest {

    private static final Path FILE = Path.of("..", "database", "backup", "after-restore.sql").toAbsolutePath().normalize();

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
    }

    @AfterAll
    static void stop() {
        testStorage.close();
        database.close();
        material.close();
    }

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    private static void seed(String name) {
        OrganizationId org = ((CreationResult.Created) TestOrganizations.creation(testStorage.storage(), TestAuditLogs.real())
                .create(new NewOrganization("Org " + name, name, "owner@" + name + ".test", null),
                        new OperatorActor(UUID.randomUUID(), "Operator", null, "setup"))).organization();
        String id = "'" + org.value() + "'";
        String hash = "encode(sha256(gen_random_uuid()::text::bytea), 'hex')";
        sql("INSERT INTO app.user_account (organization_id, id, email, name, role, state, password_hash, created_at,"
                + " revision) VALUES (" + id + ", gen_random_uuid(), 'a@" + name + ".test', 'A', 'owner', 'active',"
                + " chr(36) || 'argon2id' || chr(36) || 'v=19', now() - interval '1 hour', 1), (" + id
                + ", gen_random_uuid(), 'b@" + name + ".test', 'B', 'read_only', 'active',"
                + " chr(36) || 'argon2id' || chr(36) || 'v=19', now() - interval '1 hour', 1);"
                + " INSERT INTO app.user_session (organization_id, id, user_id, token_hash, started_at, last_activity_at)"
                + " SELECT " + id + ", gen_random_uuid(), id, " + hash + ", now() - interval '1 minute', now()"
                + " FROM app.user_account WHERE organization_id = " + id + ";"
                + " INSERT INTO app.user_known_browser (organization_id, id, user_id, value_hash, started_at, expires_at)"
                + " SELECT " + id + ", gen_random_uuid(), id, " + hash + ", now(), now() + interval '1 day'"
                + " FROM app.user_account WHERE organization_id = " + id + ";"
                + " INSERT INTO app.enrollment_token (organization_id, id, token_hash, state, created_at, created_by,"
                + " created_by_name, expires_at) SELECT " + id + ", gen_random_uuid(), " + hash + ", 'open', now(), id,"
                + " 'A', now() + interval '24 hours' FROM app.user_account WHERE email = 'a@" + name + ".test';"
                + " INSERT INTO app.password_reset (organization_id, id, user_id, started_by, token_hash, reason,"
                + " started_at, expires_at, state) SELECT " + id + ", gen_random_uuid(), b.id, a.id, " + hash
                + ", 'Seed', now(), now() + interval '1 hour', 'open' FROM app.user_account a, app.user_account b"
                + " WHERE a.email = 'a@" + name + ".test' AND b.email = 'b@" + name + ".test';"
                + " WITH br AS (INSERT INTO app.branch (organization_id, id, name, created_at, revision) VALUES (" + id
                + ", gen_random_uuid(), 'B', now(), 1) RETURNING id),"
                + " r AS (INSERT INTO app.room (organization_id, id, branch_id, name, created_at, revision)"
                + " SELECT " + id + ", gen_random_uuid(), br.id, '101', now(), 1 FROM br RETURNING id)"
                + " INSERT INTO app.room_enrollment_code (organization_id, id, room_id, code_hash, state, max_uses,"
                + " created_at, created_by, created_by_name, expires_at) SELECT " + id + ", gen_random_uuid(), r.id, "
                + hash + ", 'open', 50, now(), u.id, 'A', now() + interval '7 days' FROM r, app.user_account u"
                + " WHERE u.email = 'a@" + name + ".test';");
    }

    private static String open() {
        return sql("SELECT (SELECT count(*) FROM app.user_session WHERE ended_at IS NULL)"
                + " || ' ' || (SELECT count(*) FROM app.user_known_browser WHERE ended_at IS NULL)"
                + " || ' ' || (SELECT count(*) FROM app.invitation WHERE state = 'open')"
                + " || ' ' || (SELECT count(*) FROM app.enrollment_token WHERE state = 'open')"
                + " || ' ' || (SELECT count(*) FROM app.room_enrollment_code WHERE state = 'open')"
                + " || ' ' || (SELECT count(*) FROM app.password_reset WHERE state = 'open')"
                + " || ' ' || (SELECT count(*) FROM app.operator_session WHERE ended_at IS NULL)"
                + " || ' ' || (SELECT count(*) FROM app.operator_known_browser WHERE ended_at IS NULL)"
                + " || ' ' || (SELECT count(*) FROM app.operator_setup_link WHERE state = 'open');");
    }

    @Test
    void everyWayInEndsInEveryOrganizationAndThePlatform() throws IOException {
        seed("restore-a");
        seed("restore-b");
        sql("INSERT INTO app.operator_account (id, email, name, state, password_hash, created_at, completed_at, revision)"
                + " VALUES (gen_random_uuid(), 'op@restore.test', 'Operator', 'active',"
                + " chr(36) || 'argon2id' || chr(36) || 'v=19', now() - interval '1 hour', now() - interval '1 hour', 1);"
                + " INSERT INTO app.operator_setup_link (id, operator_id, token_hash, created_at, expires_at, state)"
                + " SELECT gen_random_uuid(), id, repeat('b', 64), now(), now() + interval '1 hour', 'open'"
                + " FROM app.operator_account;"
                + " INSERT INTO app.operator_session (id, operator_id, token_hash, started_at, last_activity_at)"
                + " SELECT gen_random_uuid(), id, repeat('c', 64), now(), now() FROM app.operator_account;"
                + " INSERT INTO app.operator_known_browser (id, operator_id, value_hash, started_at, expires_at)"
                + " SELECT gen_random_uuid(), id, repeat('d', 64), now(), now() + interval '1 day' FROM app.operator_account;");
        assertThat(open()).isEqualTo("4 4 2 2 2 2 1 1 1");

        String closing = Files.readString(FILE);
        database.admin("classguard", closing);
        assertThat(open()).isEqualTo("0 0 0 0 0 0 0 0 0");
        assertThat(sql("SELECT DISTINCT end_reason FROM app.user_session")).isEqualTo("restore");
        assertThat(sql("SELECT DISTINCT cancelled_by_name FROM app.enrollment_token")).isEqualTo("Restore");
        // A second run changes nothing and fails nowhere.
        database.admin("classguard", closing);
        assertThat(open()).isEqualTo("0 0 0 0 0 0 0 0 0");
    }
}
