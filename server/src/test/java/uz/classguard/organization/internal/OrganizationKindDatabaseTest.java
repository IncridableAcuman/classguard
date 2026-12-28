package uz.classguard.organization.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.internal.TestAuditLogs;
import uz.classguard.organization.api.CreationResult;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.organization.api.NewOrganization;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.organization.api.OrganizationCreation;
import uz.classguard.organization.api.OrganizationKind;
import uz.classguard.platform.api.AccessScope;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Storage;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/** D-288 (change file 0087): the kind of an organization, against PostgreSQL as the application account. */
class OrganizationKindDatabaseTest {

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static OrganizationSettings settings;
    private static OrganizationCreation creation;
    private static final OperatorActor OPERATOR = new OperatorActor(UUID.randomUUID(), "Olim Operator", "192.0.2.4",
            "req-kind-setup");

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        Storage storage = testStorage.storage();
        AuditLog audit = TestAuditLogs.real();
        settings = new OrganizationSettings(storage, audit, () -> false);
        creation = TestOrganizations.creation(storage, audit);
    }

    @AfterAll
    static void stop() {
        testStorage.close();
        database.close();
        material.close();
    }

    private static OrganizationId create(String signInName, String kind) {
        return ((CreationResult.Created) creation.create(new NewOrganization("Org " + signInName, signInName,
                "owner@example.org", null, kind), OPERATOR)).organization();
    }

    private static ConsolePrincipal user(OrganizationId organization, String... permissions) {
        return new ConsolePrincipal(organization, UUID.randomUUID(), "Oydin Owner", UUID.randomUUID(),
                Set.of(permissions), Instant.now().plusSeconds(600), Instant.now(), AccessScope.ORGANIZATION, false);
    }

    private static String audited(String requestId) {
        return database.admin("classguard", "SELECT coalesce(string_agg(action || ' ' || details::text, ';'), '-')"
                + " FROM audit.organization_record WHERE request_id = '" + requestId + "';").strip();
    }

    @Test
    void theOperatorChoosesTheKindAtCreationAndSchoolIsTheDefault() {
        OrganizationId company = create("kind-company", "company");
        assertThat(settings.read(user(company, "device.read")).kind()).isEqualTo("company");
        assertThat(database.admin("classguard", "SELECT details->>'kind' FROM audit.organization_record"
                + " WHERE organization_id = '" + company.value() + "' AND action = 'organization.created';").strip())
                .isEqualTo("company");

        OrganizationId plain = create("kind-default", null);
        assertThat(settings.read(user(plain, "device.read")).kind()).isEqualTo(OrganizationKind.DEFAULT.code());

        assertThat(creation.create(new NewOrganization("Org bad", "kind-bad", "owner@example.org", null, "army"),
                OPERATOR)).isEqualTo(new CreationResult.Refused(CreationResult.Reason.INVALID_VALUE, "kind"));
    }

    @Test
    void theOwnerChangesTheKindWithAnAuditRecordAndOnlyKnownKindsAreAccepted() {
        OrganizationId organization = create("kind-change", "school");
        ConsolePrincipal owner = user(organization, "organization.manage");
        OrganizationSettings.Settings before = settings.read(owner);

        var done = (OrganizationSettings.Result.Done) settings.change(owner,
                new OrganizationSettings.Change(null, null, "government"), before.revision(), "req-kind-1", "192.0.2.9");
        assertThat(done.settings().kind()).isEqualTo("government");
        assertThat(done.settings().language()).isEqualTo(before.language());
        assertThat(done.settings().revision()).isEqualTo(before.revision() + 1);
        assertThat(audited("req-kind-1")).contains("organization.changed").contains("\"kind_after\": \"government\"")
                .contains("\"kind_before\": \"school\"").doesNotContain("name_before").doesNotContain("language_");

        long revision = done.settings().revision();
        assertThatThrownBy(() -> settings.change(owner, new OrganizationSettings.Change(null, null, "army"), revision,
                "req-kind-2", "192.0.2.9")).isInstanceOf(InvalidInput.class).extracting("field").isEqualTo("kind");
        assertThatThrownBy(() -> settings.change(user(organization, "device.read"),
                new OrganizationSettings.Change(null, null, "company"), revision, "req-kind-2", "192.0.2.9"))
                .isInstanceOf(IllegalStateException.class);
        assertThat(audited("req-kind-2")).isEqualTo("-");
        String refused = "UPDATE app.organization SET kind = 'army' WHERE id = '" + organization.value() + "';";
        assertThatThrownBy(() -> database.admin("classguard", refused)).hasMessageContaining("organization_kind_check");
    }
}
