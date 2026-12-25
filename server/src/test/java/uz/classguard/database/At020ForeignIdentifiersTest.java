package uz.classguard.database;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import uz.classguard.audit.internal.TestAuditLogs;
import uz.classguard.organization.api.CreationResult;
import uz.classguard.organization.api.NewOrganization;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.organization.api.OrganizationCreation;
import uz.classguard.organization.internal.TestOrganizations;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageException;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/**
 * AT-020, database part (FR-ORG-004/2, /4): in the context of organization A, the identifiers of organization B find,
 * change and remove nothing, lists and counts show only A, and a reference from A to a row of B is refused
 * (foreign keys contain the organization). The 404 bodies and the recorded attempts are the route part of M2.
 */
class At020ForeignIdentifiersTest {

    private static final String HASH_A = "a".repeat(64);
    private static final String HASH_B = "b".repeat(64);

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static OrganizationId a;
    private static OrganizationId b;
    private static UUID userB;

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        OrganizationCreation creation = TestOrganizations.creation(storage, TestAuditLogs.real());
        OperatorActor actor = new OperatorActor(UUID.randomUUID(), "Operator", null, "at-020");
        a = ((CreationResult.Created) creation.create(new NewOrganization("A", "org-a", "a@example.org", null), actor))
                .organization();
        b = ((CreationResult.Created) creation.create(new NewOrganization("B", "org-b", "b@example.org", null), actor))
                .organization();
        addUser(a, UUID.randomUUID(), HASH_A);
        userB = UUID.randomUUID();
        addUser(b, userB, HASH_B);
    }

    private static void addUser(OrganizationId organization, UUID user, String sessionHash) {
        storage.inOrganization(organization, Access.READ_WRITE, s -> {
            s.update("INSERT INTO app.user_account (organization_id, id, email, name, role, state, password_hash,"
                    + " created_at, revision) VALUES (?, ?, 'owner@example.org', 'Owner', 'owner', 'active', ?,"
                    + " now(), 1)", organization, user, "$argon2id$v=19$m=19456,t=2,p=1$c2FsdA$aGFzaA");
            return s.update("INSERT INTO app.user_session (organization_id, id, user_id, token_hash, started_at,"
                    + " last_activity_at) VALUES (?, ?, ?, ?, now(), now())", organization, UUID.randomUUID(), user,
                    sessionHash);
        });
    }

    @AfterAll
    static void stop() {
        testStorage.close();
        database.close();
        material.close();
    }

    @Test
    void identifiersOfBFindChangeAndRemoveNothingInA() {
        List<String> byId = List.of(
                "SELECT id FROM app.organization WHERE id = ?",
                "SELECT id FROM app.invitation WHERE organization_id = ?",
                "SELECT id FROM app.user_account WHERE organization_id = ?",
                "SELECT id FROM app.user_session WHERE organization_id = ?",
                "SELECT organization_id FROM app.organization_chain WHERE organization_id = ?",
                "SELECT id FROM audit.organization_record WHERE organization_id = ?");
        for (String sql : byId) {
            List<Row> rows = storage.inOrganization(a, Access.READ_ONLY, s -> s.query(sql, b));
            assertThat(rows).as(sql).isEmpty();
        }
        List<Row> user = storage.inOrganization(a, Access.READ_ONLY,
                s -> s.query("SELECT id FROM app.user_account WHERE id = ?", userB));
        assertThat(user).isEmpty();
        int changed = storage.inOrganization(a, Access.READ_WRITE, s ->
                s.update("UPDATE app.organization SET display_name = 'taken' WHERE id = ?", b)
                + s.update("UPDATE app.user_account SET state = 'disabled', disabled_at = now() WHERE id = ?", userB)
                + s.update("UPDATE app.invitation SET state = 'cancelled' WHERE organization_id = ?", b)
                + s.update("DELETE FROM app.user_session WHERE organization_id = ?", b)
                + s.update("UPDATE app.user_session SET ended_at = now(), end_reason = 'x' WHERE user_id = ?",
                        userB));
        assertThat(changed).isZero();
        assertThat(database.admin("classguard", "SELECT display_name, (SELECT state FROM app.user_account WHERE id = '"
                + userB + "'), (SELECT count(*) FROM app.user_session WHERE organization_id = '" + b.value()
                + "' AND ended_at IS NULL) FROM app.organization WHERE id = '" + b.value() + "';"))
                .isEqualTo("B|active|1");
    }

    @Test
    void listsAndCountsShowOnlyTheOwnOrganization() {
        Row counts = storage.inOrganization(a, Access.READ_ONLY, s -> s.queryOne("SELECT"
                + " (SELECT count(*) FROM app.organization) AS organizations,"
                + " (SELECT count(*) FROM app.invitation) AS invitations,"
                + " (SELECT count(*) FROM app.user_account) AS users,"
                + " (SELECT count(*) FROM app.user_session) AS sessions,"
                + " (SELECT count(*) FROM audit.organization_record) AS records").orElseThrow());
        assertThat(counts.values()).containsEntry("organizations", 1L).containsEntry("invitations", 1L)
                .containsEntry("users", 1L).containsEntry("sessions", 1L).containsEntry("records", 1L);
    }

    /** A row of A cannot refer to a user of B: the reference contains the organization. */
    @Test
    void aReferenceFromAToARowOfBIsRefused() {
        assertThatThrownBy(() -> storage.inOrganization(a, Access.READ_WRITE, s -> s.update(
                "INSERT INTO app.user_session (organization_id, id, user_id, token_hash, started_at, last_activity_at)"
                        + " VALUES (?, ?, ?, ?, now(), now())", a, UUID.randomUUID(), userB, "c".repeat(64))))
                .isInstanceOf(StorageException.class)
                .satisfies(e -> assertThat(((StorageException) e).sqlState()).isEqualTo("23503"));
    }
}
