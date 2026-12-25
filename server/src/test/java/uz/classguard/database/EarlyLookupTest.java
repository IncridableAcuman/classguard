package uz.classguard.database;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import uz.classguard.audit.internal.TestAuditLogs;
import uz.classguard.organization.api.CreationResult;
import uz.classguard.organization.api.NewOrganization;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.organization.internal.TestOrganizations;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/**
 * Early lookups of DATABASE_ARCHITECTURE §3.4 with the application account: they work before the organization is
 * known (platform context) and return only the listed values; the tables themselves stay closed there.
 */
class EarlyLookupTest {

    private static final String HASH = "d".repeat(64);
    private static final String PASSWORD_HASH = "$argon2id$v=19$m=19456,t=2,p=1$c2FsdA$aGFzaA";

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static OrganizationId organization;
    private static UUID user;

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        organization = ((CreationResult.Created) TestOrganizations.creation(storage, TestAuditLogs.real()).create(
                new NewOrganization("L", "lookup-org", "o@example.org", null),
                new OperatorActor(UUID.randomUUID(), "Operator", null, "lookup"))).organization();
        user = UUID.randomUUID();
        storage.inOrganization(organization, Access.READ_WRITE, s -> {
            s.update("INSERT INTO app.user_account (organization_id, id, email, name, role, state, password_hash,"
                    + " created_at, revision) VALUES (?, ?, 'u@example.org', 'U', 'owner', 'active', ?, now(), 1)",
                    organization, user, PASSWORD_HASH);
            s.update("INSERT INTO app.user_session (organization_id, id, user_id, token_hash, started_at,"
                    + " last_activity_at) VALUES (?, ?, ?, ?, now(), now())", organization, UUID.randomUUID(), user,
                    HASH);
            return s.update("INSERT INTO app.user_session (organization_id, id, user_id, token_hash, started_at,"
                    + " last_activity_at, ended_at, end_reason) VALUES (?, ?, ?, ?, now(), now(), now(), 'sign_out')",
                    organization, UUID.randomUUID(), user, "e".repeat(64));
        });
    }

    @AfterAll
    static void stop() {
        testStorage.close();
        database.close();
        material.close();
    }

    private static List<Row> platform(String sql, Object... parameters) {
        return storage.inPlatform(Access.READ_ONLY, s -> s.query(sql, parameters));
    }

    @Test
    void signInLookupFindsOrganizationAndAccountBeforeTheContextIsKnown() {
        List<Row> known = platform("SELECT * FROM lookup.sign_in_account(?, ?)", "lookup-org", "u@example.org");
        assertThat(known).hasSize(1);
        assertThat(known.getFirst().values()).containsEntry("organization_id", organization.value())
                .containsEntry("organization_state", "active").containsEntry("account_id", user)
                .containsEntry("account_state", "active").containsEntry("password_hash", PASSWORD_HASH);

        List<Row> unknownAddress = platform("SELECT * FROM lookup.sign_in_account(?, ?)", "lookup-org", "x@example.org");
        assertThat(unknownAddress).hasSize(1);
        assertThat(unknownAddress.getFirst().values()).containsEntry("account_id", null)
                .containsEntry("password_hash", null);
        assertThat(platform("SELECT * FROM lookup.sign_in_account(?, ?)", "no-such-org", "u@example.org")).isEmpty();
        assertThat(platform("SELECT id FROM app.user_account")).as("the table stays closed").isEmpty();
    }

    @Test
    void sessionLookupFindsOnlyOpenSessions() {
        List<Row> open = platform("SELECT * FROM lookup.user_session(?)", HASH);
        assertThat(open).hasSize(1);
        assertThat(open.getFirst().values()).containsEntry("organization_id", organization.value())
                .containsEntry("user_id", user).doesNotContainKey("token_hash");
        assertThat(platform("SELECT * FROM lookup.user_session(?)", "e".repeat(64))).as("ended").isEmpty();
        assertThat(platform("SELECT * FROM lookup.user_session(?)", "f".repeat(64))).as("unknown").isEmpty();
    }
}
