package uz.classguard.device.internal;

import static org.assertj.core.api.Assertions.assertThat;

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
import uz.classguard.support.DeviceKeyMaterial;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/**
 * Disk and battery health against PostgreSQL as the application account, with real device keys (map 10.9, D-271):
 * stored with a metrics sample, replaced by the next reading, shown in the series and turned into problems.
 */
class DeviceHealthDatabaseTest {

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static AuditLog audit;
    private static DeviceKeyMaterial keys;
    private static DeviceMetrics metrics;

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        audit = TestAuditLogs.real();
        keys = new DeviceKeyMaterial(material.root());
        metrics = new DeviceMetrics(storage, new DeviceAgentIdentity(storage));
    }

    @AfterAll
    static void stop() {
        testStorage.close();
        database.close();
        material.close();
    }

    private static OrganizationId organization() {
        String name = "hl-" + UUID.randomUUID().toString().substring(0, 8);
        return ((CreationResult.Created) TestOrganizations.creation(storage, audit)
                .create(new NewOrganization("Org " + name, name, "owner@example.org", null),
                        new OperatorActor(UUID.randomUUID(), "Operator", null, "setup"))).organization();
    }

    private static ConsolePrincipal reader(OrganizationId org) {
        return new ConsolePrincipal(org, UUID.randomUUID(), "Reader", UUID.randomUUID(), Set.of("device.read"),
                Instant.now().plusSeconds(600), Instant.now());
    }

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    private static UUID device(OrganizationId org, DeviceKeyMaterial.Key key, String state) {
        UUID id = UUID.randomUUID();
        String fingerprint = uz.classguard.platform.api.DeviceKeys.fingerprint(key.certificate().getPublicKey());
        String time = "active".equals(state) ? ", activated_at" : "";
        sql("INSERT INTO app.device (organization_id, id, name, os, state, ownership, created_at, suspected_copy,"
                + " revision, last_seen_at" + time + ") VALUES ('" + org.value() + "', '" + id + "', 'PC-"
                + id.toString().substring(0, 6) + "', 'windows', '" + state + "', 'corporate', now(), false, 1, now()"
                + (time.isEmpty() ? "" : ", now()") + "); INSERT INTO app.device_credential (organization_id, id,"
                + " device_id, fingerprint, key_protection, started_at) VALUES ('" + org.value() + "',"
                + " gen_random_uuid(), '" + id + "', '" + fingerprint + "', 'file', now());");
        return id;
    }

    private static DeviceMetrics.Sample sample(double cpu, long memUsed, long diskUsed) {
        return new DeviceMetrics.Sample(300, cpu, Math.min(100, cpu + 5), memUsed, 8_000L, diskUsed, 100_000L, 1_000L,
                2_000L, 3_600L, 3_600L, false);
    }

    /** Moves every sample of a device back, so the next one is not "too soon". */
    private static void age(UUID device, String interval) {
        sql("UPDATE app.device_metric SET received_at = received_at - interval '" + interval + "' WHERE device_id = '"
                + device + "';");
    }

    private static DeviceMetrics.Sample withHealth(DeviceMetrics.Health health) {
        return new DeviceMetrics.Sample(300, 10.0, 20.0, 1_000L, 8_000L, 10_000L, 100_000L, 0L, 0L, 3_600L, 3_600L,
                false, health);
    }

    private static java.security.cert.X509Certificate[] tls(DeviceKeyMaterial.Key key) {
        return new java.security.cert.X509Certificate[] {key.certificate()};
    }

    @Test
    void aReadingIsStoredReplacedAndRaisesProblems() {
        OrganizationId org = organization();
        var key = keys.p256();
        UUID device = device(org, key, "active");
        DeviceMetrics.Health failing = new DeviceMetrics.Health(List.of(
                new DeviceMetrics.Disk("disk 0", "KINGSTON SA400", "ok", 38, 7, 5_120),
                new DeviceMetrics.Disk("disk 1", "ST1000", "failing", null, null, null)),
                new DeviceMetrics.Battery(81, 42, 512, true));
        assertThat(metrics.report(withHealth(failing), tls(key))).isInstanceOf(DeviceMetrics.Outcome.Stored.class);

        DeviceMetrics.Series series = metrics.series(reader(org), device, "24h").orElseThrow();
        assertThat(series.health().disks()).extracting(DeviceMetrics.Disk::status).containsExactly("ok", "failing");
        assertThat(series.health().battery().healthPercent()).isEqualTo(42);
        assertThat(series.issues()).contains(new DeviceMetrics.Issue("disk_health", "critical"),
                new DeviceMetrics.Issue("battery_worn", "warning"));

        // The next reading replaces the earlier one; a sample without a reading keeps it.
        sql("UPDATE app.device_metric SET received_at = received_at - interval '5 minutes' WHERE device_id = '"
                + device + "';");
        DeviceMetrics.Health hot = new DeviceMetrics.Health(List.of(new DeviceMetrics.Disk("/dev/nvme0", null, "ok",
                72, 12, 100)), null);
        assertThat(metrics.report(withHealth(hot), tls(key))).isInstanceOf(DeviceMetrics.Outcome.Stored.class);
        sql("UPDATE app.device_metric SET received_at = received_at - interval '5 minutes' WHERE device_id = '"
                + device + "';");
        assertThat(metrics.report(withHealth(null), tls(key))).isInstanceOf(DeviceMetrics.Outcome.Stored.class);
        series = metrics.series(reader(org), device, "24h").orElseThrow();
        assertThat(series.health().disks()).singleElement().extracting(DeviceMetrics.Disk::name).isEqualTo("/dev/nvme0");
        assertThat(series.health().battery()).isNull();
        assertThat(series.issues()).contains(new DeviceMetrics.Issue("disk_health", "warning"))
                .noneMatch(i -> i.kind().equals("battery_worn"));
        // The alert job sees the same problem.
        assertThat(storage.inOrganization(org, uz.classguard.platform.api.Access.READ_ONLY,
                s -> DeviceMetrics.healthOfAll(s, Instant.now())).get(device))
                .contains(new DeviceMetrics.Issue("disk_health", "warning"));
    }

    @Test
    void anOldReadingRaisesNothingAndBadValuesAreRefused() {
        DeviceMetrics.HealthState old = new DeviceMetrics.HealthState(Instant.now().minus(java.time.Duration.ofDays(4)),
                new DeviceMetrics.Battery(null, 10, null, null), List.of());
        assertThat(DeviceMetrics.healthIssues(old, Instant.now())).isEmpty();
        OrganizationId org = organization();
        var key = keys.p256();
        device(org, key, "active");
        assertThat(metrics.report(withHealth(new DeviceMetrics.Health(List.of(new DeviceMetrics.Disk("d", null,
                "broken", null, null, null)), null)), tls(key)))
                .isEqualTo(new DeviceMetrics.Outcome.Invalid("health.disks[1]"));
        assertThat(metrics.report(withHealth(new DeviceMetrics.Health(null, new DeviceMetrics.Battery(101, null, null,
                null))), tls(key))).isEqualTo(new DeviceMetrics.Outcome.Invalid("health.battery"));
    }

    @Test
    void eachDayKeepsTheLastReadingOfEachDiskAndTheWearPaceFollowsFromIt() {
        OrganizationId org = organization();
        var key = keys.p256();
        UUID device = device(org, key, "active");
        assertThat(metrics.report(withHealth(new DeviceMetrics.Health(List.of(new DeviceMetrics.Disk("disk 0", null,
                "ok", 40, 60, 9_000)), null)), tls(key))).isInstanceOf(DeviceMetrics.Outcome.Stored.class);
        sql("UPDATE app.device_metric SET received_at = received_at - interval '5 minutes' WHERE device_id = '"
                + device + "';");
        metrics.report(withHealth(new DeviceMetrics.Health(List.of(new DeviceMetrics.Disk("disk 0", null, "ok", 45, 61,
                9_001)), null)), tls(key));
        // One line for today, holding the later reading; plus 30 days ago with 51 % wear.
        sql("INSERT INTO app.device_disk_day (organization_id, device_id, day, name, status, temperature_c,"
                + " wear_percent, power_on_hours) VALUES ('" + org.value() + "', '" + device + "', (now() AT TIME ZONE"
                + " 'UTC')::date - 30, 'disk 0', 'ok', 39, 51, 8_300), ('" + org.value() + "', '" + device
                + "', (now() AT TIME ZONE 'UTC')::date - 400, 'disk 0', 'ok', 30, 10, 100);");
        java.util.List<DeviceMetrics.DiskHistory> history = metrics.diskHistory(reader(org), device, 90).orElseThrow();
        assertThat(history).singleElement().extracting(DeviceMetrics.DiskHistory::name).isEqualTo("disk 0");
        assertThat(history.getFirst().days()).extracting(DeviceMetrics.DiskDay::wearPercent).containsExactly(51, 61);
        assertThat(history.getFirst().days().getLast().temperatureC()).isEqualTo(45);
        assertThat(metrics.diskHistory(reader(org), UUID.randomUUID(), 90)).isEmpty();

        // 10 % in 30 days: 29 % to go is 87 days, within 180.
        java.util.Map<String, Double> pace = storage.inOrganization(org, uz.classguard.platform.api.Access.READ_ONLY,
                DeviceInsights::wearPace);
        assertThat(pace.get(device + "|disk 0")).isEqualTo(10.0);

        // The next reading removes days older than a year.
        sql("UPDATE app.device_metric SET received_at = received_at - interval '5 minutes' WHERE device_id = '"
                + device + "';");
        metrics.report(withHealth(new DeviceMetrics.Health(List.of(new DeviceMetrics.Disk("disk 0", null, "ok", 45, 61,
                9_002)), null)), tls(key));
        assertThat(sql("SELECT count(*) FROM app.device_disk_day WHERE device_id = '" + device + "';").strip())
                .isEqualTo("2");
    }
}
