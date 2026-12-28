package uz.classguard.organization.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.StoredAuditRecord;
import uz.classguard.audit.internal.TestAuditLogs;
import uz.classguard.organization.api.CreationResult;
import uz.classguard.organization.api.NewOrganization;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageException;
import uz.classguard.platform.api.StorageSession;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/**
 * AT-013, M1 part (inside the server, without a route; FR-ORG-001/1, /4, /5, /6; SRS §7.5; D-47, D-65) against the
 * real database with the application account.
 */
class OrganizationCreationTest {

    private static final UUID OPERATOR = UUID.fromString("0f0f0f0f-0000-4000-8000-000000000001");

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static OrganizationCreationService service;

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        service = new OrganizationCreationService(storage, TestAuditLogs.real());
    }

    @AfterAll
    static void stop() {
        testStorage.close();
        database.close();
        material.close();
    }

    @BeforeEach
    void empty() {
        // The superuser of the test database sees past the row rules; only tests use it.
        database.admin("classguard", "SET ROLE classguard_partition_owner;"
                + " TRUNCATE audit.organization_record, audit.platform_record;");
        database.admin("classguard", "TRUNCATE app.organization, app.organization_chain CASCADE;"
                + " UPDATE app.platform_chain SET last_position = 0, last_value = repeat('0', 64);");
    }

    private static OperatorActor actor(String request) {
        return new OperatorActor(OPERATOR, "Operator One", "192.0.2.5", request);
    }

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    @Test
    void createsOrganizationWithExactlyOneOpenOwnerInvitationAndBothRecords() {
        CreationResult result = service.create(new NewOrganization("Maktab 1", "Maktab-1", "Owner@Example.ORG",
                "+998 90 000 00 00"), actor("req-1"));

        CreationResult.Created created = (CreationResult.Created) result;
        String id = created.organization().value().toString();
        assertThat(sql("SELECT sign_in_name, display_name, state, recovery_contact, revision FROM app.organization;"))
                .isEqualTo("maktab-1|Maktab 1|active|+998 90 000 00 00|1");
        assertThat(sql("SELECT id, email, role, first_owner, state, token_hash, expires_at - created_at"
                + " FROM app.invitation WHERE organization_id = '" + id + "';"))
                .isEqualTo(created.invitationId() + "|owner@example.org|owner|t|open|"
                        + InvitationSecrets.hash(created.invitationToken()) + "|3 days");
        assertThat(created.invitationToken().reveal()).matches("[A-Za-z0-9_-]{43}");

        // Organization log: §7.5, left column.
        assertThat(sql("SELECT position, request_id, actor_kind, actor_id, actor_name, network_address, action,"
                + " result, target_kind, target_id, target_name FROM audit.organization_record;"))
                .isEqualTo("1|req-1|operator|" + OPERATOR + "|Operator One|192.0.2.5|organization.created|success|"
                        + "organization|" + id + "|maktab-1");
        assertThat(sql("SELECT details FROM audit.organization_record;")).isEqualTo("{\"kind\": \"school\", \"display_name\": \"Maktab 1\", "
                + "\"invitation_id\": \"" + created.invitationId() + "\", \"invitation_role\": \"owner\", "
                + "\"invitation_email\": \"owner@example.org\", \"invitation_expires_at\": \""
                + created.invitationExpiresAt() + "\", \"recovery_contact_recorded\": \"yes\"}");
        // Platform log: §7.5, right column, same request number.
        assertThat(sql("SELECT position, request_id, actor_id, actor_name, network_address, action, result,"
                + " target_id, target_name, details FROM audit.platform_record;"))
                .isEqualTo("1|req-1|" + OPERATOR + "|Operator One|192.0.2.5|organization.created|success|" + id
                        + "|maktab-1|{\"invitation_id\": \"" + created.invitationId() + "\"}");
        assertNoSecretInAnyRecord(created);
    }

    private static void assertNoSecretInAnyRecord(CreationResult.Created created) {
        String everything = sql("SELECT string_agg(r::text, ' ') FROM (SELECT * FROM audit.organization_record) r;")
                + sql("SELECT string_agg(r::text, ' ') FROM (SELECT * FROM audit.platform_record) r;");
        assertThat(everything).doesNotContain(created.invitationToken().reveal())
                .doesNotContain(InvitationSecrets.hash(created.invitationToken()))
                .doesNotContain("+998");
    }

    @Test
    void equalDisplayNameIsAcceptedButEqualSignInNameIsRefusedAlsoInCapitals() {
        assertThat(service.create(new NewOrganization("School", "school-a", "a@example.org", null), actor("r1")))
                .isInstanceOf(CreationResult.Created.class);
        assertThat(service.create(new NewOrganization("School", "school-b", "b@example.org", null), actor("r2")))
                .isInstanceOf(CreationResult.Created.class);
        CreationResult refused = service.create(new NewOrganization("Other", "SCHOOL-A", "c@example.org", null),
                actor("r3"));

        assertThat(refused).isEqualTo(new CreationResult.Refused(CreationResult.Reason.SIGN_IN_NAME_USED,
                "signInName"));
        assertThat(sql("SELECT count(*) FROM app.organization;")).isEqualTo("2");
        assertThat(sql("SELECT count(*) FROM app.invitation;")).isEqualTo("2");
        assertThat(sql("SELECT count(*) FROM audit.organization_record;")).isEqualTo("2");
        assertThat(sql("SELECT request_id, result, target_id IS NULL, target_name, details FROM audit.platform_record"
                + " WHERE result = 'refused';")).isEqualTo("r3|refused|t|school-a|"
                        + "{\"field\": \"signInName\", \"reason\": \"sign_in_name_used\"}");
        assertThat(sql("SELECT count(*) FROM app.organization_chain;")).isEqualTo("2");
    }

    @Test
    void everyWrongFormIsRefusedAndRecordedWithoutTheTypedText() {
        record Case(NewOrganization input, String field, String typed) {
        }
        List<Case> cases = List.of(
                new Case(new NewOrganization("S", "ab", "a@example.org", null), "signInName", "ab"),
                new Case(new NewOrganization("S", "x".repeat(41), "a@example.org", null), "signInName",
                        "x".repeat(41)),
                new Case(new NewOrganization("S", "ab$cd", "a@example.org", null), "signInName", "ab$cd"),
                new Case(new NewOrganization("S", "-abcd", "a@example.org", null), "signInName", "-abcd"),
                new Case(new NewOrganization("S", "abcd-", "a@example.org", null), "signInName", "abcd-"),
                new Case(new NewOrganization("S", "Secret-Pass1", "not-an-address", null), "ownerEmail",
                        "not-an-address"),
                new Case(new NewOrganization(" ", "valid-name", "a@example.org", null), "name", null),
                new Case(new NewOrganization("S", "valid-name", "a@example.org", "line\nbreak"), "recoveryContact",
                        "line"));
        int request = 0;
        for (Case c : cases) {
            String requestId = "wrong-" + request++;
            assertThat(service.create(c.input(), actor(requestId))).as(c.field())
                    .isEqualTo(new CreationResult.Refused(CreationResult.Reason.INVALID_VALUE, c.field()));
            String row = sql("SELECT target_name IS NULL, details FROM audit.platform_record WHERE request_id = '"
                    + requestId + "';");
            assertThat(row).isEqualTo("t|{\"field\": \"" + c.field() + "\", \"reason\": \"invalid_value\"}");
            if (c.typed() != null) {
                assertThat(row).doesNotContain(c.typed());
            }
        }
        assertThat(sql("SELECT count(*) FROM app.organization;")).isEqualTo("0");
        assertThat(sql("SELECT count(*) FROM audit.platform_record WHERE result = 'refused';"))
                .isEqualTo(String.valueOf(cases.size()));
        assertThat(sql("SELECT string_agg(r::text, ' ') FROM (SELECT * FROM audit.platform_record) r;"))
                .doesNotContain("Secret-Pass1").doesNotContain("not-an-address");
    }

    /** FR-ORG-001/5: no operation changes a sign-in name; the application account has no right for it. */
    @Test
    void theSignInNameCannotBeChanged() {
        CreationResult.Created created = (CreationResult.Created) service.create(
                new NewOrganization("S", "fixed-name", "a@example.org", null), actor("r"));
        assertThatThrownBy(() -> storage.inOrganization(created.organization(), Access.READ_WRITE,
                s -> s.update("UPDATE app.organization SET sign_in_name = 'other-name'")))
                .isInstanceOf(StorageException.NotPermitted.class);
        assertThatThrownBy(() -> storage.inOrganization(created.organization(), Access.READ_WRITE,
                s -> s.update("UPDATE app.organization SET id = ?", UUID.randomUUID())))
                .isInstanceOf(StorageException.NotPermitted.class);
        int changed = storage.inOrganization(created.organization(), Access.READ_WRITE,
                s -> s.update("UPDATE app.organization SET display_name = 'New', revision = revision + 1"));
        assertThat(changed).isOne();
        assertThat(sql("SELECT sign_in_name FROM app.organization;")).isEqualTo("fixed-name");
    }

    /** FR-ORG-001/6: if one record cannot be stored, nothing is created. */
    @Test
    void aFailureOfAnyAuditStepLeavesNothing() {
        for (int failAt = 1; failAt <= 3; failAt++) {
            int step = failAt;
            OrganizationCreationService failing = new OrganizationCreationService(storage,
                    new FailingAuditLog(TestAuditLogs.real(), step));
            assertThatThrownBy(() -> failing.create(
                    new NewOrganization("S", "fail-" + step, "a@example.org", null), actor("fail-" + step)))
                    .as("step " + step).isInstanceOf(StorageException.Failed.class);
            assertThat(sql("SELECT (SELECT count(*) FROM app.organization) || ',' || (SELECT count(*) FROM"
                    + " app.invitation) || ',' || (SELECT count(*) FROM app.organization_chain) || ',' ||"
                    + " (SELECT count(*) FROM audit.organization_record) || ',' || (SELECT count(*) FROM"
                    + " audit.platform_record) || ',' || (SELECT last_position FROM app.platform_chain);"))
                    .as("step " + step).isEqualTo("0,0,0,0,0,0");
        }
    }

    /** Fails the n-th call: 1 start of the chain, 2 organization record, 3 platform record. */
    private static final class FailingAuditLog implements AuditLog {
        private final AuditLog real;
        private final int failAt;
        private final AtomicInteger calls = new AtomicInteger();

        FailingAuditLog(AuditLog real, int failAt) {
            this.real = real;
            this.failAt = failAt;
        }

        private void maybeFail() {
            if (calls.incrementAndGet() == failAt) {
                throw new StorageException.Failed("XX000");
            }
        }

        @Override
        public void startOrganizationChain(StorageSession session) {
            maybeFail();
            real.startOrganizationChain(session);
        }

        @Override
        public StoredAuditRecord recordInOrganization(StorageSession session, AuditRecord record) {
            maybeFail();
            return real.recordInOrganization(session, record);
        }

        @Override
        public StoredAuditRecord recordInPlatform(StorageSession session, AuditRecord record) {
            maybeFail();
            return real.recordInPlatform(session, record);
        }

        @Override
        public java.util.Optional<StoredAuditRecord> recordFailureWithinLimit(StorageSession session,
                AuditRecord record, int perHour, int perDay) {
            return real.recordFailureWithinLimit(session, record, perHour, perDay);
        }

        @Override
        public void count(StorageSession session, uz.classguard.audit.api.CountedKind kind, UUID existingAccount) {
            real.count(session, kind, existingAccount);
        }
    }
}
