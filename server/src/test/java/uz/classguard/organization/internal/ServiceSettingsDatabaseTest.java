package uz.classguard.organization.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.internal.TestAuditLogs;
import uz.classguard.organization.api.CreationResult;
import uz.classguard.organization.api.NewOrganization;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.ServiceHealth;
import uz.classguard.platform.api.ServiceState;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.internal.service.JdbcServiceState;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/** Map 18.1 (D-268, change file 0074): the server-wide settings against PostgreSQL as the application account. */
class ServiceSettingsDatabaseTest {

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static AuditLog audit;
    private static ServiceState state;
    private static Operations operations;
    private static final OperatorActor OPERATOR = new OperatorActor(UUID.randomUUID(), "Olim Operator", "192.0.2.4",
            "req-settings");

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        audit = TestAuditLogs.real();
        state = new JdbcServiceState(storage, Clock.systemUTC());
        ServiceHealth health = new ServiceHealth() {
            @Override
            public boolean databaseHealthy() {
                return true;
            }

            @Override
            public int structureVersion() {
                return 74;
            }

            @Override
            public Map<String, Object> backup() {
                return Map.of("configured", false, "warnings", List.of());
            }
        };
        operations = new Operations(storage, audit, health, state);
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

    private static Operations.SettingsChange change(String supportName, String message, String level, Instant until,
            String language, long revision) {
        return new Operations.SettingsChange(supportName, "help@example.org", "+998 71 200-00-00",
                "https://t.me/classguard_help", message, level, until, language, revision);
    }

    @Test
    void settingsAreChangedWithTheRevisionRecordedAndReadBack() {
        ServiceState.Settings before = state.settings();
        assertThat(before.defaultLanguage()).isEqualTo("uz");
        Instant until = Instant.now().plusSeconds(86_400);
        assertThat(operations.setSettings(change("  ClassGuard support ", "Update tonight at 22:00", "warning", until,
                "ru", before.revision()), OPERATOR)).isEqualTo(new Operations.Result.Done());

        ServiceState.Settings after = state.settings();
        assertThat(after.support()).isEqualTo(new ServiceState.Support("ClassGuard support", "help@example.org",
                "+998 71 200-00-00", "https://t.me/classguard_help"));
        assertThat(after.announcement()).hasValueSatisfying(a -> {
            assertThat(a.message()).isEqualTo("Update tonight at 22:00");
            assertThat(a.level()).isEqualTo("warning");
            assertThat(a.until()).isEqualTo(until.truncatedTo(java.time.temporal.ChronoUnit.SECONDS));
        });
        assertThat(after.defaultLanguage()).isEqualTo("ru");
        assertThat(after.revision()).isEqualTo(before.revision() + 1);
        assertThat(after.changedByName()).isEqualTo("Olim Operator");
        assertThat(sql("SELECT details->>'support_name' || '|' || (details ? 'default_language')::text"
                + " FROM audit.platform_record WHERE action = 'service.settings_changed' AND request_id ="
                + " 'req-settings' ORDER BY position DESC LIMIT 1;")).isEqualTo("ClassGuard support|true");

        // The same values again: nothing changes, no new revision.
        assertThat(operations.setSettings(change("ClassGuard support", "Update tonight at 22:00", "warning", until,
                "ru", after.revision()), OPERATOR)).isEqualTo(new Operations.Result.Done());
        assertThat(state.settings().revision()).isEqualTo(after.revision());

        // A stale revision is refused.
        assertThat(operations.setSettings(change(null, null, null, null, "uz", before.revision()), OPERATOR))
                .isEqualTo(new Operations.Result.Conflict("revision"));

        // Removing the announcement and the contact.
        assertThat(operations.setSettings(new Operations.SettingsChange("", "", "", "", "", "info", until, "uz",
                after.revision()), OPERATOR)).isEqualTo(new Operations.Result.Done());
        ServiceState.Settings cleared = state.settings();
        assertThat(cleared.support().isEmpty()).isTrue();
        assertThat(cleared.announcement()).isEmpty();
        assertThat(sql("SELECT announcement_until IS NULL AND announcement_level IS NULL FROM app.service_setting;"))
                .isEqualTo("t");
    }

    @Test
    void wrongValuesAreRefusedByName() {
        long r = state.settings().revision();
        Instant soon = Instant.now().plusSeconds(3600);
        assertThat(operations.setSettings(change("x".repeat(201), null, null, null, "uz", r), OPERATOR))
                .isEqualTo(new Operations.Result.Invalid("supportName"));
        assertThat(operations.setSettings(new Operations.SettingsChange(null, "not-an-address", null, null, null,
                null, null, "uz", r), OPERATOR)).isEqualTo(new Operations.Result.Invalid("supportEmail"));
        assertThat(operations.setSettings(new Operations.SettingsChange(null, null, "call me", null, null, null, null,
                "uz", r), OPERATOR)).isEqualTo(new Operations.Result.Invalid("supportPhone"));
        assertThat(operations.setSettings(new Operations.SettingsChange(null, null, null, "http://t.me/x", null, null,
                null, "uz", r), OPERATOR)).isEqualTo(new Operations.Result.Invalid("supportLink"));
        assertThat(operations.setSettings(new Operations.SettingsChange(null, null, null, "https://user@evil.example",
                null, null, null, "uz", r), OPERATOR)).isEqualTo(new Operations.Result.Invalid("supportLink"));
        assertThat(operations.setSettings(change(null, "x".repeat(501), "info", null, "uz", r), OPERATOR))
                .isEqualTo(new Operations.Result.Invalid("announcementMessage"));
        assertThat(operations.setSettings(change(null, "Hello", "urgent", null, "uz", r), OPERATOR))
                .isEqualTo(new Operations.Result.Invalid("announcementLevel"));
        assertThat(operations.setSettings(change(null, "Hello", "info", Instant.now().minusSeconds(60), "uz", r),
                OPERATOR)).isEqualTo(new Operations.Result.Invalid("announcementUntil"));
        assertThat(operations.setSettings(change(null, "Hello", "info", soon, "de", r), OPERATOR))
                .isEqualTo(new Operations.Result.Invalid("defaultLanguage"));
        assertThat(operations.setSettings(new Operations.SettingsChange(null, null, null, null, null, null, null, "uz",
                null), OPERATOR))
                .isEqualTo(new Operations.Result.Invalid("revision"));
        assertThat(state.settings().revision()).isEqualTo(r);
    }

    @Test
    void aNewOrganizationStartsWithTheDefaultLanguage() {
        long r = state.settings().revision();
        assertThat(operations.setSettings(new Operations.SettingsChange(null, null, null, null, null, null, null,
                "en", r), OPERATOR)).isEqualTo(new Operations.Result.Done());
        OrganizationCreationService creation = new OrganizationCreationService(storage, audit, () -> false, state);
        OrganizationId school = ((CreationResult.Created) creation.create(new NewOrganization("School 9",
                "school-9-settings", "owner9@example.org", null), OPERATOR)).organization();
        assertThat(sql("SELECT language FROM app.organization WHERE id = '" + school.value() + "';"))
                .isEqualTo("en");
        operations.setSettings(new Operations.SettingsChange(null, null, null, null, null, null, null, "uz",
                state.settings().revision()), OPERATOR);
    }
}
