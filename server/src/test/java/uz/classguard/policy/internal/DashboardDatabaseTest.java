package uz.classguard.policy.internal;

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
import uz.classguard.device.api.FleetStatistics;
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

/**
 * The dashboard against PostgreSQL as the application account (map section 14, D-209 to D-212): numbers by
 * permission and scope, the daily history, widgets and the CSV export with its audit record. Nothing is mocked.
 */
class DashboardDatabaseTest {

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static AuditLog audit;
    private static Dashboard dashboard;

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        audit = TestAuditLogs.real();
        EffectiveRules effective = new EffectiveRules(storage, new uz.classguard.device.internal.DeviceRoomReach(),
                new uz.classguard.device.internal.DeviceGroupReach(),
                new uz.classguard.device.internal.DeviceAgentIdentity(storage),
                uz.classguard.platform.api.RulesSigningKey.NONE, Clock.systemUTC());
        FleetStatistics fleet = new uz.classguard.device.internal.DeviceFleetStatistics();
        dashboard = new Dashboard(storage, audit, fleet, effective);
    }

    @AfterAll
    static void stop() {
        testStorage.close();
        database.close();
        material.close();
    }

    private static OrganizationId organization() {
        String name = "db-" + UUID.randomUUID().toString().substring(0, 8);
        return ((CreationResult.Created) TestOrganizations.creation(storage, audit)
                .create(new NewOrganization("Org " + name, name, "owner@example.org", null),
                        new OperatorActor(UUID.randomUUID(), "Operator", null, "setup"))).organization();
    }

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    private static UUID user(OrganizationId org) {
        UUID user = UUID.randomUUID();
        sql("INSERT INTO app.user_account (organization_id, id, email, name, role, scope, state, password_hash,"
                + " created_at, revision) VALUES ('" + org.value() + "', '" + user + "', 'u-" + user + "@x.test', 'U',"
                + " 'it_administrator', 'organization', 'active', chr(36) || 'argon2id' || chr(36) || 'v=19', now(), 1);");
        return user;
    }

    private static ConsolePrincipal reader(OrganizationId org, UUID user, Set<String> permissions, AccessScope scope) {
        return new ConsolePrincipal(org, user, "Reader", UUID.randomUUID(), permissions,
                Instant.now().plusSeconds(600), Instant.now(), scope);
    }

    private static UUID device(OrganizationId org, String name, String state, String lastSeen) {
        UUID id = UUID.randomUUID();
        String activated = "active".equals(state) ? "now()" : "NULL";
        sql("INSERT INTO app.device (organization_id, id, name, os, state, ownership, created_at, suspected_copy,"
                + " revision, last_seen_at, activated_at) VALUES ('" + org.value() + "', '" + id + "', '" + name
                + "', 'windows', '" + state + "', 'corporate', now(), false, 1, " + lastSeen + ", " + activated + ");");
        return id;
    }

    @Test
    void numbersFollowPermissionsAndTheScopeOfTheReader() {
        OrganizationId org = organization();
        UUID branch = UUID.randomUUID();
        UUID room = UUID.randomUUID();
        sql("INSERT INTO app.branch (organization_id, id, name, created_at, revision) VALUES ('" + org.value()
                + "', '" + branch + "', 'Main', now(), 1); INSERT INTO app.room (organization_id, id, branch_id, name,"
                + " created_at, revision) VALUES ('" + org.value() + "', '" + room + "', '" + branch
                + "', 'R1', now(), 1);");
        UUID inRoom = device(org, "A", "active", "now()");
        device(org, "B", "active", "now() - interval '2 hours'");
        device(org, "C", "pending", "NULL");
        sql("INSERT INTO app.room_device (organization_id, device_id, room_id, added_at) VALUES ('" + org.value()
                + "', '" + inRoom + "', '" + room + "', now()); INSERT INTO app.device_alert (organization_id, id,"
                + " device_id, kind, level, opened_at, seen_at) VALUES ('" + org.value() + "', gen_random_uuid(), '"
                + inRoom + "', 'disk_low', 'critical', now(), now());");
        UUID user = user(org);

        Dashboard.Overview all = dashboard.overview(reader(org, user, Set.of("device.read", "policy.read"),
                AccessScope.ORGANIZATION));
        assertThat(all.fleet().devices().total()).isEqualTo(3);
        assertThat(all.fleet().devices().byState()).containsEntry("active", 2L).containsEntry("pending", 1L);
        assertThat(all.fleet().connections().online()).isEqualTo(1);
        assertThat(all.fleet().connections().offline()).isEqualTo(1);
        assertThat(all.fleet().connections().neverConnected()).isEqualTo(1);
        assertThat(all.fleet().security().openCritical()).isEqualTo(1);
        assertThat(all.fleet().structure().branches()).isEqualTo(1);
        assertThat(all.fleet().structure().devicesWithoutRoom()).isEqualTo(2);
        assertThat(all.compliance()).isNotNull();
        assertThat(all.webFiltering().ruleSets()).isZero();
        assertThat(all.history()).isTrue();

        Dashboard.Overview limited = dashboard.overview(reader(org, user, Set.of("device.read"),
                AccessScope.limited(Set.of(), Set.of(room))));
        assertThat(limited.compliance()).isNull();
        assertThat(limited.webFiltering()).isNull();
        assertThat(limited.history()).isFalse();

        Dashboard.Overview none = dashboard.overview(reader(org, user, Set.of(), AccessScope.ORGANIZATION));
        assertThat(none.fleet()).isNull();
        assertThat(none.compliance()).isNull();
    }

    @Test
    void theJobWritesOneLineADayAndRemovesOldLines() {
        OrganizationId org = organization();
        device(org, "A", "active", "now()");
        sql("INSERT INTO app.organization_daily_statistic (organization_id, day, devices, active, online, seen_last_day,"
                + " open_critical, open_warning, devices_unwanted, rules_current, rules_total, recorded_at) VALUES ('"
                + org.value() + "', current_date - 400, 9, 9, 9, 9, 0, 0, 0, 0, 0, now());");
        Dashboard.Day first = dashboard.snapshot(org);
        Dashboard.Day again = dashboard.snapshot(org);
        assertThat(first.devices()).isEqualTo(1);
        assertThat(again.online()).isEqualTo(1);
        assertThat(sql("SELECT count(*) FROM app.organization_daily_statistic WHERE organization_id = '"
                + org.value() + "';")).isEqualTo("1");
        UUID user = user(org);
        List<Dashboard.Day> history = dashboard.history(reader(org, user, Set.of("device.read"),
                AccessScope.ORGANIZATION), 30);
        assertThat(history).hasSize(1);
        assertThat(dashboard.history(reader(org, user, Set.of("device.read"), AccessScope.limited(Set.of(),
                Set.of(UUID.randomUUID()))), 30)).isEmpty();
    }

    @Test
    void widgetsAreSavedPerUserWithRevision() {
        OrganizationId org = organization();
        ConsolePrincipal u = reader(org, user(org), Set.of(), AccessScope.ORGANIZATION);
        assertThat(dashboard.widgets(u).widgets()).isEqualTo(Dashboard.WIDGETS);
        assertThat(dashboard.widgets(u).chosen()).isFalse();
        assertThat(dashboard.saveWidgets(u, List.of("security", "devices"), 0L))
                .isInstanceOf(Dashboard.Saved.Done.class);
        assertThat(dashboard.widgets(u).widgets()).containsExactly("security", "devices");
        assertThat(dashboard.saveWidgets(u, List.of("devices"), 0L)).isEqualTo(new Dashboard.Saved.Conflict(1));
        assertThat(dashboard.saveWidgets(u, List.of("nope"), 1L)).isEqualTo(new Dashboard.Saved.Invalid("widgets"));
        assertThat(dashboard.saveWidgets(u, List.of(), 1L)).isInstanceOf(Dashboard.Saved.Done.class);
        assertThat(dashboard.widgets(u).widgets()).isEmpty();
    }

    @Test
    void exportNeedsThePermissionAndIsRecorded() {
        OrganizationId org = organization();
        device(org, "A", "active", "now()");
        UUID user = user(org);
        ConsolePrincipal r = reader(org, user, Set.of("device.read"), AccessScope.ORGANIZATION);
        Dashboard.Table t = dashboard.export(r, "connections", 30, "req-1", "127.0.0.1").orElseThrow();
        assertThat(t.rows()).contains(List.of("online", "1"));
        assertThat(dashboard.export(r, "compliance", 30, "req-2", "127.0.0.1")).isEmpty();
        assertThat(sql("SELECT count(*) FROM audit.organization_record WHERE organization_id = '" + org.value()
                + "' AND action = 'dashboard.exported';")).isEqualTo("1");
    }
}
