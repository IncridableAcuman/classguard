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
 * Metrics, retention, health and the monitoring view against PostgreSQL as the application account, with real device
 * keys (map section 10, D-200 to D-203). Nothing is mocked.
 */
class DeviceMetricsDatabaseTest {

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
        String name = "mt-" + UUID.randomUUID().toString().substring(0, 8);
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

    @Test
    void aSampleIsStoredAddedToItsHourAndTooSoonIsRefused() {
        OrganizationId org = organization();
        var key = keys.p256();
        UUID device = device(org, key, "active");
        assertThat(metrics.report(sample(20, 4_000, 50_000), new java.security.cert.X509Certificate[] {key.certificate()}))
                .isInstanceOf(DeviceMetrics.Outcome.Stored.class);
        DeviceMetrics.Outcome soon = metrics.report(sample(30, 4_000, 50_000), new java.security.cert.X509Certificate[] {key.certificate()});
        assertThat(soon).isInstanceOf(DeviceMetrics.Outcome.TooSoon.class);
        assertThat(((DeviceMetrics.Outcome.TooSoon) soon).retryAfter().toSeconds()).isBetween(1L, 240L);
        age(device, "5 minutes");
        metrics.report(sample(40, 6_000, 50_000), new java.security.cert.X509Certificate[] {key.certificate()});
        assertThat(sql("SELECT count(*) FROM app.device_metric WHERE device_id = '" + device + "';")).isEqualTo("2");
        assertThat(sql("SELECT sum(samples) || '|' || sum(cpu_count) || '|' || sum(net_received_bytes)"
                + " FROM app.device_metric_hour WHERE device_id = '" + device + "';")).isEqualTo("2|2|4000");

        DeviceMetrics.Series day = metrics.series(reader(org), device, "24h").orElseThrow();
        assertThat(day.points()).hasSize(2);
        assertThat(day.latest().cpuAvg()).isEqualTo(40.0);
        assertThat(metrics.series(reader(org), device, "7d").orElseThrow().points()).isNotEmpty();
    }

    @Test
    void invalidValuesInactiveDevicesAndUnknownKeysAreRefused() {
        OrganizationId org = organization();
        var key = keys.p256();
        device(org, key, "pending");
        assertThat(metrics.report(sample(10, 1, 1), new java.security.cert.X509Certificate[] {key.certificate()}))
                .isInstanceOf(DeviceMetrics.Outcome.NotActive.class);
        assertThat(metrics.report(sample(10, 1, 1), new java.security.cert.X509Certificate[] {keys.p256().certificate()}))
                .isInstanceOf(DeviceMetrics.Outcome.Refused.class);
        assertThat(metrics.report(new DeviceMetrics.Sample(10, null, null, null, null, null, null, null, null, null,
                null, null), new java.security.cert.X509Certificate[] {key.certificate()})).isEqualTo(new DeviceMetrics.Outcome.Invalid("periodSeconds"));
        assertThat(metrics.report(new DeviceMetrics.Sample(300, 101.0, null, null, null, null, null, null, null, null,
                null, null), new java.security.cert.X509Certificate[] {key.certificate()})).isEqualTo(new DeviceMetrics.Outcome.Invalid("cpuAvg"));
        assertThat(metrics.report(new DeviceMetrics.Sample(300, 50.0, 40.0, null, null, null, null, null, null, null,
                null, null), new java.security.cert.X509Certificate[] {key.certificate()})).isEqualTo(new DeviceMetrics.Outcome.Invalid("cpuMax"));
        assertThat(metrics.report(new DeviceMetrics.Sample(300, null, null, 9L, 8L, null, null, null, null, null, null,
                null), new java.security.cert.X509Certificate[] {key.certificate()})).isEqualTo(new DeviceMetrics.Outcome.Invalid("memoryUsedBytes"));
    }

    @Test
    void oldSamplesAndHoursGoWhenTheDeviceReports() {
        OrganizationId org = organization();
        var key = keys.p256();
        UUID device = device(org, key, "active");
        metrics.report(sample(10, 1_000, 1_000), new java.security.cert.X509Certificate[] {key.certificate()});
        age(device, "8 days");
        sql("INSERT INTO app.device_metric_hour (organization_id, device_id, hour_start, samples) VALUES ('"
                + org.value() + "', '" + device + "', date_trunc('hour', now() - interval '91 days'), 1);");
        metrics.report(sample(10, 1_000, 1_000), new java.security.cert.X509Certificate[] {key.certificate()});
        assertThat(sql("SELECT count(*) FROM app.device_metric WHERE device_id = '" + device + "';")).isEqualTo("1");
        assertThat(sql("SELECT count(*) FROM app.device_metric_hour WHERE device_id = '" + device
                + "' AND hour_start < now() - interval '90 days';")).isEqualTo("0");
    }

    @Test
    void healthFollowsTheRulesOfD202() {
        OrganizationId org = organization();
        var key = keys.p256();
        UUID busy = device(org, key, "active");
        for (int i = 0; i < 3; i++) {
            metrics.report(new DeviceMetrics.Sample(300, 95.0, 99.0, 7_600L, 8_000L, 96_000L, 100_000L, 0L, 0L,
                    100L, 100L, i == 2), new java.security.cert.X509Certificate[] {key.certificate()});
            if (i < 2) {
                age(busy, "5 minutes");
            }
        }
        var quietKey = keys.p256();
        UUID quiet = device(org, quietKey, "active");
        metrics.report(sample(5, 1_000, 10_000), new java.security.cert.X509Certificate[] {quietKey.certificate()});
        UUID silent = device(org, keys.p256(), "active");
        UUID gone = device(org, keys.p256(), "active");
        sql("UPDATE app.device SET last_seen_at = now() - interval '2 days' WHERE id = '" + gone + "';");

        DeviceMetrics.Overview o = metrics.overview(reader(org), null, null);
        assertThat(kinds(o, busy)).containsExactlyInAnyOrder("disk_low:critical", "memory_high:warning",
                "cpu_high:warning", "rules_failing:critical", "agent_restarts:warning");
        assertThat(kinds(o, quiet)).isEmpty();
        assertThat(kinds(o, silent)).containsExactly("metrics_missing:warning");
        assertThat(kinds(o, gone)).containsExactly("offline_long:warning");
        assertThat(o.devices()).filteredOn(w -> w.device().equals(gone)).extracting(DeviceMetrics.Watched::connection)
                .containsExactly("offline");
    }

    @Test
    void aLimitedReaderAndAnotherOrganizationSeeOnlyTheirDevices() {
        OrganizationId org = organization();
        var key = keys.p256();
        UUID device = device(org, key, "active");
        metrics.report(sample(10, 1_000, 1_000), new java.security.cert.X509Certificate[] {key.certificate()});
        UUID branch = UUID.randomUUID();
        UUID room = UUID.randomUUID();
        sql("INSERT INTO app.branch (organization_id, id, name, created_at, revision) VALUES ('" + org.value() + "', '"
                + branch + "', 'B', now(), 1); INSERT INTO app.room (organization_id, id, branch_id, name, created_at,"
                + " revision) VALUES ('" + org.value() + "', '" + room + "', '" + branch + "', 'R', now(), 1);");
        ConsolePrincipal limited = new ConsolePrincipal(org, UUID.randomUUID(), "T", UUID.randomUUID(),
                Set.of("device.read"), Instant.now().plusSeconds(600), Instant.now(),
                AccessScope.limited(Set.of(), Set.of(room)));
        assertThat(metrics.series(limited, device, "24h")).isEmpty();
        assertThat(metrics.overview(limited, null, null).devices()).isEmpty();
        sql("INSERT INTO app.room_device (organization_id, device_id, room_id, added_at) VALUES ('" + org.value()
                + "', '" + device + "', '" + room + "', now());");
        assertThat(metrics.series(limited, device, "24h")).isPresent();
        assertThat(metrics.overview(limited, branch, null).devices()).hasSize(1);
        assertThat(metrics.overview(reader(org), UUID.randomUUID(), null).devices()).isEmpty();
        OrganizationId other = organization();
        assertThat(metrics.series(reader(other), device, "24h")).isEmpty();
        assertThat(metrics.overview(reader(other), null, null).devices()).isEmpty();
    }

    private static List<String> kinds(DeviceMetrics.Overview o, UUID device) {
        return o.devices().stream().filter(w -> w.device().equals(device)).findFirst().orElseThrow().issues().stream()
                .map(i -> i.kind() + ":" + i.level()).toList();
    }
}
