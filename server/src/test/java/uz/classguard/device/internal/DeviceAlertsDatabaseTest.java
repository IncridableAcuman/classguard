package uz.classguard.device.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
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
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Storage;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/** Alerts (map section 12, change file 0040) against PostgreSQL as the application account. */
class DeviceAlertsDatabaseTest {

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static AuditLog audit;
    private static DeviceAlerts alerts;
    private static OrganizationId a;
    private static OrganizationId b;

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        audit = TestAuditLogs.real();
        // Started an hour ago: the time after a start without offline alerts is over.
        alerts = new DeviceAlerts(storage, audit, () -> false,
                Clock.fixed(Instant.now().minusSeconds(3600), ZoneOffset.UTC));
        a = organization("alert-a");
        b = organization("alert-b");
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

    private static UUID device(OrganizationId org, String name, String lastSeen, boolean copy) {
        UUID id = UUID.randomUUID();
        sql("INSERT INTO app.device (organization_id, id, name, os, state, ownership, created_at, suspected_copy,"
                + " revision, activated_at, last_seen_at) VALUES ('" + org.value() + "', '" + id + "', '" + name
                + "', 'windows', 'active', 'corporate', now() - interval '3 days', " + copy + ", 1,"
                + " now() - interval '3 days', " + lastSeen + ");");
        return id;
    }

    private static void sample(UUID device, OrganizationId org, long diskUsed) {
        sql("INSERT INTO app.device_metric (organization_id, device_id, received_at, period_seconds, disk_used_bytes,"
                + " disk_total_bytes) VALUES ('" + org.value() + "', '" + device + "', clock_timestamp(), 300, "
                + diskUsed + ", 100);");
    }

    private static ConsolePrincipal user(OrganizationId org, UUID actor, String... permissions) {
        return new ConsolePrincipal(org, actor, "Aziza Admin", UUID.randomUUID(), Set.of(permissions),
                Instant.now().plusSeconds(600), Instant.now());
    }

    private static String owner(OrganizationId org) {
        UUID id = UUID.randomUUID();
        sql("INSERT INTO app.user_account (organization_id, id, email, name, role, state, password_hash, created_at,"
                + " revision) VALUES ('" + org.value() + "', '" + id + "', 'u-" + id + "@example.org', 'U', 'owner',"
                + " 'active', chr(36) || 'argon2id' || chr(36) || 'v=19', now(), 1);");
        return id.toString();
    }

    @Test
    void alertsOpenWhileARuleHoldsAndCloseAfterwardsWithAHistory() {
        UUID full = device(a, "Lab-PC-01", "now()", false);
        sample(full, a, 97);
        UUID gone = device(a, "Lab-PC-02", "now() - interval '2 days'", false);
        UUID copy = device(a, "Lab-PC-03", "now() - interval '2 days'", true);
        device(a, "Lab-PC-04", "now()", false);
        sample(UUID.fromString(sql("SELECT id FROM app.device WHERE name = 'Lab-PC-04';")), a, 10);

        assertThat(alerts.check(a)).isEqualTo(new DeviceAlerts.Checked(4, 0));
        UUID me = UUID.fromString(owner(a));
        ConsolePrincipal admin = user(a, me, "device.read", "device.manage", "policy.manage");
        DeviceAlerts.Listing open = alerts.list(admin, "open");
        assertThat(open.items()).extracting(x -> x.deviceName() + ":" + x.kind() + ":" + x.level())
                .containsExactlyInAnyOrder("Lab-PC-01:disk_low:critical", "Lab-PC-02:offline_long:warning",
                        "Lab-PC-03:offline_long:warning", "Lab-PC-03:suspected_copy:critical");
        assertThat(open.fresh()).isEqualTo(4);
        assertThat(sql("SELECT summary FROM app.device_event WHERE device_id = '" + full
                + "' AND type = 'alert_opened';")).isEqualTo("Alert: the system disk is almost full.");
        // A second check changes nothing.
        assertThat(alerts.check(a)).isEqualTo(new DeviceAlerts.Checked(0, 0));

        // Muted kinds leave the count; acknowledged alerts too.
        assertThat(alerts.changePreferences(admin, List.of("offline_long"))).isInstanceOf(DeviceAlerts.Result.Done.class);
        assertThat(alerts.list(admin, "open").fresh()).isEqualTo(2);
        UUID disk = open.items().stream().filter(x -> x.kind().equals("disk_low")).findFirst().orElseThrow().id();
        assertThat(alerts.acknowledge(admin, disk, "r", "192.0.2.1")).isInstanceOf(DeviceAlerts.Result.Done.class);
        assertThat(alerts.list(admin, "open").fresh()).isEqualTo(1);
        assertThat(sql("SELECT count(*) FROM audit.organization_record WHERE organization_id = '" + a.value()
                + "' AND action = 'alert.acknowledged' AND target_id = '" + disk + "';")).isEqualTo("1");

        // The organization turns off copies: that alert closes. The disk gets space: closed too.
        assertThat(alerts.changeSettings(admin, List.of("suspected_copy"), 0L, "r", "192.0.2.1"))
                .isEqualTo(new DeviceAlerts.Result.SettingsDone(new DeviceAlerts.Settings(List.of("suspected_copy"),
                        1)));
        assertThat(alerts.changeSettings(admin, List.of(), 0L, "r", "192.0.2.1"))
                .isInstanceOf(DeviceAlerts.Result.OldRevision.class);
        sample(full, a, 50);
        assertThat(alerts.check(a)).isEqualTo(new DeviceAlerts.Checked(0, 2));
        assertThat(alerts.list(admin, "closed").items()).extracting(DeviceAlerts.Alert::kind)
                .containsExactlyInAnyOrder("disk_low", "suspected_copy");
        assertThat(alerts.acknowledge(admin, disk, "r", "192.0.2.1"))
                .isInstanceOf(DeviceAlerts.Result.AlreadyClosed.class);
        // A device that is retired loses its alerts.
        sql("UPDATE app.device SET state = 'retired', retired_at = now(), removal_confirmed = false WHERE id = '"
                + gone + "';");
        assertThat(alerts.check(a)).isEqualTo(new DeviceAlerts.Checked(0, 1));
        assertThat(alerts.list(admin, "open").items()).extracting(DeviceAlerts.Alert::deviceId)
                .containsExactly(copy);

        // Another organization sees none of them.
        ConsolePrincipal other = user(b, UUID.fromString(owner(b)), "device.read", "device.manage");
        assertThat(alerts.list(other, "open").items()).isEmpty();
        assertThat(alerts.acknowledge(other, disk, "r", "192.0.2.1")).isInstanceOf(DeviceAlerts.Result.NotFound.class);
    }

    @Test
    void theJobRunsOnceWhenDueAndChecksEveryOrganization() {
        UUID offline = device(organization("alert-c"), "Office-PC", "now() - interval '2 days'", false);
        sql("SELECT set_config('classguard.context', 'platform', false);"
                + " UPDATE app.job SET next_start_at = now() - interval '1 minute', locked_until = NULL,"
                + " locked_by = NULL WHERE name = 'alert_check';");
        assertThat(alerts.runJob()).isTrue();
        assertThat(alerts.runJob()).isFalse();
        assertThat(sql("SELECT count(*) FROM app.device_alert WHERE device_id = '" + offline + "' AND closed_at IS"
                + " NULL;")).isEqualTo("1");
        assertThat(sql("SELECT set_config('classguard.context', 'platform', false) || last_result FROM app.job"
                + " WHERE name = 'alert_check';")).isEqualTo("platformsuccess");
    }

    @Test
    void unknownKindsAreRefused() {
        assertThat(DeviceAlerts.kinds(List.of("disk_low", "weather"))).isNull();
        assertThat(DeviceAlerts.kinds(List.of("suspected_copy", "disk_low", "disk_low")))
                .containsExactly("disk_low", "suspected_copy");
    }
}
