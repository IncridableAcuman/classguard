package uz.classguard.identity.internal.token;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.internal.TestAuditLogs;
import uz.classguard.organization.api.CreationResult;
import uz.classguard.organization.api.NewOrganization;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.organization.internal.TestOrganizations;
import uz.classguard.platform.api.AccessScope;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Storage;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/** API tokens (map 19.1, D-227, change file 0051) against PostgreSQL as the application account. */
class ApiTokensDatabaseTest {

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static AuditLog audit;
    private static ApiTokens tokens;
    private static OrganizationId a;
    private static OrganizationId b;

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        audit = TestAuditLogs.real();
        tokens = new ApiTokens(storage, audit, () -> false, TestOrganizations.directory(), Clock.systemUTC());
        a = organization("token-a");
        b = organization("token-b");
    }

    @AfterAll
    static void stop() {
        testStorage.close();
        database.close();
        material.close();
    }

    private static OrganizationId organization(String name) {
        return ((CreationResult.Created) TestOrganizations.creation(storage, audit)
                .create(new NewOrganization("Org " + name, name, "owner@example.org", null),
                        new OperatorActor(UUID.randomUUID(), "Operator", null, "setup"))).organization();
    }

    private static ConsolePrincipal owner(OrganizationId org, String... permissions) {
        return new ConsolePrincipal(org, UUID.randomUUID(), "Aziza Owner", UUID.randomUUID(), Set.of(permissions),
                Instant.now().plusSeconds(600), Instant.now());
    }

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    @Test
    void aTokenReadsWithItsOwnPermissionsUntilItIsRevoked() {
        ConsolePrincipal admin = owner(a, "user.manage", "device.read", "audit.read");
        // Only reading permissions the maker holds; a sensible name and lifetime.
        assertThat(tokens.create(admin, "Power BI", List.of("device.manage"), null, "r", "192.0.2.1"))
                .isEqualTo(new ApiTokens.Result.Invalid("permissions"));
        assertThat(tokens.create(admin, "Power BI", List.of("data.export"), null, "r", "192.0.2.1"))
                .isEqualTo(new ApiTokens.Result.Invalid("permissions"));
        assertThat(tokens.create(admin, " ", List.of("device.read"), null, "r", "192.0.2.1"))
                .isEqualTo(new ApiTokens.Result.Invalid("name"));
        assertThat(tokens.create(admin, "Power BI", List.of("device.read"), 400, "r", "192.0.2.1"))
                .isEqualTo(new ApiTokens.Result.Invalid("days"));

        ApiTokens.Result.Created created = (ApiTokens.Result.Created) tokens.create(admin, "Power BI",
                List.of("audit.read", "device.read"), 30, "r", "192.0.2.1");
        String value = created.value();
        assertThat(value).matches("cg_[A-Za-z0-9_-]{43}").startsWith(created.token().prefix());
        assertThat(created.token().permissions()).containsExactly("device.read", "audit.read");
        // Only the hash is stored; the value is in no table and in no audit record.
        assertThat(sql("SELECT count(*) FROM app.api_token WHERE token_hash = '" + ApiTokens.hash(value) + "';"))
                .isEqualTo("1");
        assertThat(sql("SELECT count(*) FROM audit.organization_record WHERE details::text LIKE '%" + value.substring(3)
                + "%';")).isEqualTo("0");
        assertThat(sql("SELECT count(*) FROM audit.organization_record WHERE organization_id = '" + a.value()
                + "' AND action = 'token.created';")).isEqualTo("1");

        ConsolePrincipal reader = tokens.authenticateToken(value).orElseThrow();
        assertThat(reader.organization()).isEqualTo(a);
        assertThat(reader.permissions()).containsExactlyInAnyOrder("device.read", "audit.read");
        assertThat(reader.scope()).isEqualTo(AccessScope.ORGANIZATION);
        assertThat(reader.actorName()).isEqualTo("API token Power BI");
        assertThat(reader.passwordChangeRequired()).isFalse();
        assertThat(tokens.list(admin)).singleElement().satisfies(t -> assertThat(t.lastUsedAt()).isNotNull());

        // Wrong or malformed values.
        assertThat(tokens.authenticateToken(value.substring(0, value.length() - 1) + "x")).isEmpty();
        assertThat(tokens.authenticateToken("cg_short")).isEmpty();
        assertThat(tokens.authenticateToken(null)).isEmpty();

        // Another organization neither sees nor revokes it.
        ConsolePrincipal other = owner(b, "user.manage", "device.read");
        assertThat(tokens.list(other)).isEmpty();
        assertThat(tokens.revoke(other, created.token().id(), "r", "192.0.2.1"))
                .isInstanceOf(ApiTokens.Result.NotFound.class);

        assertThat(tokens.revoke(admin, created.token().id(), "r", "192.0.2.1"))
                .isInstanceOf(ApiTokens.Result.Revoked.class);
        assertThat(tokens.authenticateToken(value)).isEmpty();
        assertThat(tokens.list(admin)).singleElement().satisfies(t -> assertThat(t.revokedByName())
                .isEqualTo("Aziza Owner"));
    }

    @Test
    void anExpiredTokenIsRefused() {
        ConsolePrincipal admin = owner(b, "user.manage", "device.read");
        ApiTokens.Result.Created created = (ApiTokens.Result.Created) tokens.create(admin, "Script",
                List.of("device.read"), 1, "r", "192.0.2.1");
        assertThat(tokens.authenticateToken(created.value())).isPresent();
        sql("UPDATE app.api_token SET created_at = now() - interval '2 days', expires_at = now() - interval '1 day'"
                + " WHERE id = '" + created.token().id() + "';");
        assertThat(tokens.authenticateToken(created.value())).isEmpty();
    }

    @Test
    void atMostTwentyActiveTokens() {
        OrganizationId c = organization("token-c");
        ConsolePrincipal admin = owner(c, "user.manage", "device.read");
        for (int i = 0; i < ApiTokens.MAX_ACTIVE; i++) {
            assertThat(tokens.create(admin, "T" + i, List.of("device.read"), 1, "r", "192.0.2.1"))
                    .isInstanceOf(ApiTokens.Result.Created.class);
        }
        assertThat(tokens.create(admin, "One more", List.of("device.read"), 1, "r", "192.0.2.1"))
                .isInstanceOf(ApiTokens.Result.TooMany.class);
    }
}
