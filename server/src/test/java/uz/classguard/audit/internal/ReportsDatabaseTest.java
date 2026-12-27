package uz.classguard.audit.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.device.internal.DeviceReports;
import uz.classguard.organization.api.CreationResult;
import uz.classguard.organization.api.NewOrganization;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.organization.internal.TestOrganizations;
import uz.classguard.platform.api.AccessScope;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.ReportSource;
import uz.classguard.platform.api.Storage;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/** Reports (map section 15, change file 0041) against PostgreSQL as the application account. */
class ReportsDatabaseTest {

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static AuditLog audit;
    private static Reports reports;
    private static OrganizationId a;
    private static OrganizationId b;

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        audit = TestAuditLogs.real();
        AuditReading reading = new AuditReading(storage, audit);
        List<ReportSource> sources = new ArrayList<>(DeviceReports.all(storage));
        sources.add(new AuditReports.UserActivity(storage, reading));
        sources.add(new AuditReports.Security(storage, reading));
        reports = new Reports(storage, audit, () -> false, sources, Clock.systemUTC());
        a = organization("report-a");
        b = organization("report-b");
        // The assertions below read the English texts (D-236: a new organization writes in Uzbek).
        language(a, "en");
        language(b, "en");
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

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    private static void language(OrganizationId org, String language) {
        sql("UPDATE app.organization SET language = '" + language + "' WHERE id = '" + org.value() + "';");
    }

    private static UUID device(OrganizationId org, String name) {
        UUID id = UUID.randomUUID();
        sql("INSERT INTO app.device (organization_id, id, name, os, state, ownership, created_at, suspected_copy,"
                + " revision, activated_at, last_seen_at) VALUES ('" + org.value() + "', '" + id + "', '" + name
                + "', 'windows', 'active', 'corporate', now(), false, 1, now(), now());");
        return id;
    }

    private static UUID owner(OrganizationId org) {
        UUID id = UUID.randomUUID();
        sql("INSERT INTO app.user_account (organization_id, id, email, name, role, state, password_hash, created_at,"
                + " revision) VALUES ('" + org.value() + "', '" + id + "', 'u-" + id + "@example.org', 'U', 'owner',"
                + " 'active', chr(36) || 'argon2id' || chr(36) || 'v=19', now(), 1);");
        return id;
    }

    private static ConsolePrincipal user(OrganizationId org, UUID actor, AccessScope scope, String... permissions) {
        return new ConsolePrincipal(org, actor, "Aziza Admin", UUID.randomUUID(), Set.of(permissions),
                Instant.now().plusSeconds(600), Instant.now(), scope);
    }

    private static String audited(OrganizationId org, String action) {
        return sql("SELECT count(*) FROM audit.organization_record WHERE organization_id = '" + org.value()
                + "' AND action = '" + action + "';");
    }

    @Test
    void catalogDevicesApplicationsAndExportFollowThePermissions() {
        UUID pc = device(a, "Lab-PC-01");
        device(a, "=cmd|/C calc!A0");
        device(b, "Other-PC");
        sql("INSERT INTO app.device_inventory (organization_id, device_id, collected_at, received_at, confirmed_at,"
                + " model, unknown, software_count) VALUES ('" + a.value() + "', '" + pc + "', now(), now(), now(),"
                + " 'M', '{}', 1); INSERT INTO app.device_software (organization_id, device_id, name, version)"
                + " VALUES ('" + a.value() + "', '" + pc + "', 'Steam', '2.0');");
        sql("INSERT INTO app.unwanted_software (organization_id, id, pattern, created_at, created_by_name)"
                + " VALUES ('" + a.value() + "', gen_random_uuid(), 'steam', now(), 'U');");
        UUID me = owner(a);
        ConsolePrincipal reader = user(a, me, AccessScope.ORGANIZATION, "device.read");
        assertThat(reports.catalog(reader)).extracting(ReportSource::id)
                .containsExactly("devices", "organization", "applications");
        assertThat(reports.catalog(user(a, me, AccessScope.ORGANIZATION, "device.read", "audit.read")))
                .extracting(ReportSource::id)
                .containsExactly("devices", "organization", "user-activity", "security", "applications");
        assertThat(reports.build(reader, "security", null, null)).isEmpty();
        assertThat(reports.build(reader, "nothing", null, null)).isEmpty();

        Reports.Built devices = reports.build(reader, "devices", null, null).orElseThrow();
        assertThat(devices.sections().get(0).rows()).extracting(r -> r.get(0))
                .containsExactly("=cmd|/C calc!A0", "Lab-PC-01");
        assertThat(devices.sections().get(0).rows().get(1).get(3)).isEqualTo("online");
        String csv = Reports.csv(devices);
        assertThat(csv).startsWith("\uFEFFDevices,").contains("\"'=cmd|/C calc!A0\"").doesNotContain("Other-PC");

        Reports.Built overview = reports.build(reader, "organization", null, null).orElseThrow();
        assertThat(overview.sections().get(0).rows().get(0)).containsExactly("All computers", "2");

        Reports.Built apps = reports.build(reader, "applications", null, null).orElseThrow();
        assertThat(apps.sections().get(1).rows()).containsExactly(List.of("Steam", "1", "2.0"));
        assertThat(apps.sections().get(2).rows()).containsExactly(List.of("steam", "Lab-PC-01", "Steam", "2.0"));

        reports.exported(reader, devices, "r", "192.0.2.1");
        assertThat(audited(a, "report.exported")).isEqualTo("1");
    }

    @Test
    void auditReportsNeedAPeriodAndCountAsAReading() {
        UUID me = owner(b);
        ConsolePrincipal auditor = user(b, me, AccessScope.ORGANIZATION, "audit.read");
        Instant now = Instant.now();
        Reports.Built security = reports.build(auditor, "security", now.minusSeconds(86400), now.plusSeconds(60))
                .orElseThrow();
        assertThat(security.sections().get(0).rows()).extracting(r -> r.get(0))
                .startsWith("signin.failed", "signin.factor_failed");
        Reports.Built activity = reports.build(auditor, "user-activity", null, null).orElseThrow();
        assertThat(activity.from()).isEqualTo(activity.to().minus(Reports.DEFAULT_PERIOD));
        assertThat(audited(b, AuditReading.READ_ACTION)).isEqualTo("1");
        assertThatThrownBy(() -> reports.build(auditor, "security", now, now.minusSeconds(1)))
                .isInstanceOf(Reports.InvalidPeriod.class);
        assertThatThrownBy(() -> reports.build(auditor, "security", now.minus(Reports.MAX_PERIOD).minusSeconds(5), now))
                .isInstanceOf(Reports.InvalidPeriod.class);
    }

    @Test
    void schedulesRunStoreAndAreOnlyForTheWholeOrganization() {
        OrganizationId c = organization("report-c");
        device(c, "Lab-PC-09");
        UUID me = owner(c);
        ConsolePrincipal admin = user(c, me, AccessScope.ORGANIZATION, "device.read", "data.export");
        ConsolePrincipal limited = user(c, me, AccessScope.limited(Set.of(), Set.of(UUID.randomUUID())),
                "device.read", "data.export");
        assertThat(reports.createSchedule(limited, "devices", "daily", null, "r", "192.0.2.1"))
                .isInstanceOf(Reports.Result.Forbidden.class);
        assertThat(reports.createSchedule(admin, "security", "daily", null, "r", "192.0.2.1"))
                .isInstanceOf(Reports.Result.Forbidden.class);
        assertThat(reports.createSchedule(admin, "devices", "monthly", null, "r", "192.0.2.1"))
                .isEqualTo(new Reports.Result.Invalid("frequency"));
        Reports.Schedule s = ((Reports.Result.Created) reports.createSchedule(admin, "devices", "weekly", null, "r",
                "192.0.2.1")).schedule();
        assertThat(s.periodDays()).isEqualTo(7);
        assertThat(audited(c, "report.schedule_created")).isEqualTo("1");
        assertThat(reports.schedules(admin)).extracting(Reports.Schedule::id).containsExactly(s.id());
        assertThat(reports.schedules(limited)).isEmpty();

        assertThat(reports.runDue(c)).isEqualTo(1);
        assertThat(reports.runDue(c)).isZero();
        List<Reports.Run> runs = reports.runs(admin);
        assertThat(runs).hasSize(1);
        assertThat(runs.get(0).rows()).isEqualTo(1);
        assertThat(reports.runs(limited)).isEmpty();
        assertThat(reports.runContent(admin, runs.get(0).id(), "r", "192.0.2.1")).hasValueSatisfying(
                text -> assertThat(text).contains("Lab-PC-09"));
        assertThat(reports.runContent(user(b, me, AccessScope.ORGANIZATION, "device.read"), runs.get(0).id(), "r",
                "192.0.2.1")).isEmpty();

        assertThat(reports.removeSchedule(admin, s.id(), "r", "192.0.2.1")).isInstanceOf(Reports.Result.Removed.class);
        assertThat(audited(c, "report.schedule_removed")).isEqualTo("1");
        // The run stays after its schedule is removed.
        assertThat(reports.runs(admin)).hasSize(1).first().extracting(Reports.Run::scheduleId).isNull();
    }

    @Test
    void reportsAndStoredRunsFollowTheOrganizationLanguage() {
        OrganizationId r = organization("report-ru");
        device(r, "Lab-PC-11");
        UUID me = owner(r);
        ConsolePrincipal admin = user(r, me, AccessScope.ORGANIZATION, "device.read", "data.export");

        language(r, "ru");
        assertThat(reports.language(admin)).isEqualTo("ru");
        Reports.Built devices = reports.build(admin, "devices", null, null).orElseThrow();
        assertThat(devices.language()).isEqualTo("ru");
        assertThat(devices.sections().get(0).title()).isEqualTo("Устройства");
        assertThat(devices.sections().get(0).columns()).startsWith("Название", "Операционная система", "Состояние",
                "Подключение");
        assertThat(devices.sections().get(0).rows().get(0)).startsWith("Lab-PC-11", "windows", "активен", "в сети");
        Reports.Built overview = reports.build(admin, "organization", null, null).orElseThrow();
        assertThat(overview.sections()).extracting(ReportSource.Section::title)
                .containsExactly("Компьютеры", "Операционные системы", "Структура", "Открытые оповещения");
        assertThat(overview.sections().get(0).rows().get(0)).containsExactly("Все компьютеры", "1");
        assertThat(Reports.csv(devices)).startsWith("\uFEFFУстройства,построен " + devices.generatedAt()
                + ",текущее состояние\r\n");

        reports.createSchedule(admin, "devices", "daily", null, "r", "192.0.2.1");
        assertThat(reports.runDue(r)).isEqualTo(1);
        Reports.Run run = reports.runs(admin).get(0);
        assertThat(reports.runContent(admin, run.id(), "r", "192.0.2.1")).hasValueSatisfying(text -> assertThat(text)
                .startsWith("\uFEFFУстройства,построен ").contains(",текущее состояние\r\n", "Название,"));

        language(r, "en");
        Reports.Built english = reports.build(admin, "devices", null, null).orElseThrow();
        assertThat(english.sections().get(0).title()).isEqualTo("Devices");
        assertThat(english.sections().get(0).columns()).startsWith("Name", "Operating system", "State",
                "Connection");
        assertThat(english.sections().get(0).rows().get(0)).startsWith("Lab-PC-11", "windows", "active", "online");
        assertThat(Reports.csv(english)).startsWith("\uFEFFDevices,generated " + english.generatedAt()
                + ",state now\r\n");
    }

    @Test
    void theJobClaimsItsLockOnce() {
        sql("SELECT set_config('classguard.context', 'platform', false); UPDATE app.job SET next_start_at = now()"
                + " - interval '1 minute', locked_until = NULL, locked_by = NULL WHERE name = 'report_schedule';");
        assertThat(reports.runJob()).isTrue();
        assertThat(reports.runJob()).isFalse();
        assertThat(sql("SELECT set_config('classguard.context', 'platform', false) || last_result FROM app.job"
                + " WHERE name = 'report_schedule';")).isEqualTo("platformsuccess");
    }
}
