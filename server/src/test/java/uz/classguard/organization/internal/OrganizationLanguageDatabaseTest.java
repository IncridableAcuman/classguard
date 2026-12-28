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
import uz.classguard.platform.api.AccessScope;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Storage;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/** D-236 (map 20.16, change file 0054): the organization's language, against PostgreSQL as the application account. */
class OrganizationLanguageDatabaseTest {

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static OrganizationSettings settings;
    private static OrganizationId school;
    private static final OperatorActor OPERATOR = new OperatorActor(UUID.randomUUID(), "Olim Operator", "192.0.2.4",
            "req-lang-setup");

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        Storage storage = testStorage.storage();
        AuditLog audit = TestAuditLogs.real();
        settings = new OrganizationSettings(storage, audit, () -> false);
        school = ((CreationResult.Created) TestOrganizations.creation(storage, audit)
                .create(new NewOrganization("School 9", "school-9-lang", "owner@example.org", null), OPERATOR))
                .organization();
    }

    @AfterAll
    static void stop() {
        testStorage.close();
        database.close();
        material.close();
    }

    private static ConsolePrincipal user(String... permissions) {
        return new ConsolePrincipal(school, UUID.randomUUID(), "Oydin Owner", UUID.randomUUID(), Set.of(permissions),
                Instant.now().plusSeconds(600), Instant.now(), AccessScope.ORGANIZATION, false);
    }

    private static String audited(String requestId) {
        return database.admin("classguard", "SELECT coalesce(string_agg(action || ' ' || details::text, ';'), '-')"
                + " FROM audit.organization_record WHERE request_id = '" + requestId + "';").strip();
    }

    @Test
    void aNewOrganizationWritesInUzbekAndTheOwnerChangesTheLanguageWithAnAuditRecord() {
        ConsolePrincipal owner = user("organization.manage", "device.read");
        OrganizationSettings.Settings before = settings.read(owner);
        assertThat(before.language()).isEqualTo("uz");

        var done = (OrganizationSettings.Result.Done) settings.change(owner, new OrganizationSettings.Change(null, "ru", null), before.revision(),
                "req-lang-1", "192.0.2.9");
        assertThat(done.settings().language()).isEqualTo("ru");
        assertThat(done.settings().displayName()).isEqualTo("School 9");
        assertThat(done.settings().revision()).isEqualTo(before.revision() + 1);
        assertThat(settings.read(user("device.read")).language()).isEqualTo("ru");
        assertThat(audited("req-lang-1")).contains("organization.changed").contains("\"language_after\": \"ru\"")
                .contains("\"language_before\": \"uz\"").doesNotContain("name_before");

        // The same language again changes nothing and records nothing.
        var same = (OrganizationSettings.Result.Done) settings.change(owner, new OrganizationSettings.Change(null, "ru", null), done.settings().revision(),
                "req-lang-2", "192.0.2.9");
        assertThat(same.settings().revision()).isEqualTo(done.settings().revision());
        assertThat(audited("req-lang-2")).isEqualTo("-");

        // A name change keeps the language.
        var renamed = (OrganizationSettings.Result.Done) settings.change(owner,
                new OrganizationSettings.Change("School 9 Urganch", null, null), done.settings().revision(),
                "req-lang-3", "192.0.2.9");
        assertThat(renamed.settings().language()).isEqualTo("ru");
        assertThat(audited("req-lang-3")).contains("name_after").doesNotContain("language_after");

        settings.change(owner, new OrganizationSettings.Change(null, "uz", null), renamed.settings().revision(), "req-lang-4", "192.0.2.9");
    }

    @Test
    void onlyKnownLanguagesTheCurrentRevisionAndTheOwnerAreAccepted() {
        ConsolePrincipal owner = user("organization.manage");
        long revision = settings.read(owner).revision();
        assertThatThrownBy(() -> settings.change(owner, new OrganizationSettings.Change(null, "de", null), revision, "req-lang-5", "192.0.2.9"))
                .isInstanceOf(InvalidInput.class).extracting("field").isEqualTo("language");
        assertThatThrownBy(() -> settings.change(owner, new OrganizationSettings.Change(null, null, null), revision, "req-lang-5", "192.0.2.9"))
                .isInstanceOf(InvalidInput.class);
        assertThat(settings.change(owner, new OrganizationSettings.Change(null, "en", null), revision + 5, "req-lang-5", "192.0.2.9"))
                .isInstanceOf(OrganizationSettings.Result.OldRevision.class);
        assertThatThrownBy(() -> settings.change(user("device.read"), new OrganizationSettings.Change(null, "en", null), revision, "req-lang-5", "x"))
                .isInstanceOf(IllegalStateException.class);
        assertThat(settings.read(owner).language()).isEqualTo("uz");
        assertThat(audited("req-lang-5")).isEqualTo("-");
        // The database refuses an unknown language even past the service.
        String refused = "UPDATE app.organization SET language = 'de' WHERE id = '" + school.value() + "';";
        assertThatThrownBy(() -> database.admin("classguard", refused))
                .hasMessageContaining("organization_language_check");
    }
}
