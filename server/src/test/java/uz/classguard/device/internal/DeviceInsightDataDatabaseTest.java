package uz.classguard.device.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.security.cert.X509Certificate;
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
 * Map 23 part 2 (D-281): the network quality, the busiest programs, the updates and the error counts travel with the
 * metrics, are checked, stored and kept for their time, and explain a slow room. PostgreSQL as the application
 * account, real device keys; nothing is mocked.
 */
class DeviceInsightDataDatabaseTest {

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static AuditLog audit;
    private static DeviceKeyMaterial keys;
    private static DeviceMetrics metrics;
    private static DeviceInsights insights;

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        audit = TestAuditLogs.real();
        keys = new DeviceKeyMaterial(material.root());
        metrics = new DeviceMetrics(storage, new DeviceAgentIdentity(storage));
        insights = new DeviceInsights(storage, audit, () -> false, new DeviceTasks(storage, audit, () -> false,
                new DeviceAgentIdentity(storage), Clock.systemUTC()));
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

    private static UUID device(OrganizationId org, UUID room, DeviceKeyMaterial.Key key, String name) {
        UUID id = UUID.randomUUID();
        String fingerprint = uz.classguard.platform.api.DeviceKeys.fingerprint(key.certificate().getPublicKey());
        sql("INSERT INTO app.device (organization_id, id, name, os, state, ownership, created_at, suspected_copy,"
                + " revision, last_seen_at, activated_at) VALUES ('" + org.value() + "', '" + id + "', '" + name
                + "', 'windows', 'active', 'corporate', now(), false, 1, now(), now());"
                + " INSERT INTO app.device_credential (organization_id, id, device_id, fingerprint, key_protection,"
                + " started_at) VALUES ('" + org.value() + "', gen_random_uuid(), '" + id + "', '" + fingerprint
                + "', 'file', now());"
                + " INSERT INTO app.room_device (organization_id, device_id, room_id, added_at) VALUES ('" + org.value()
                + "', '" + id + "', '" + room + "', now());");
        return id;
    }

    private static DeviceMetrics.Sample sample(DeviceMetrics.Insight insight) {
        return new DeviceMetrics.Sample(300, 30.0, 40.0, 4_000L, 8_000L, 50_000L, 100_000L, 1_000L, 2_000L, 3_600L,
                3_600L, false, null, insight);
    }

    private static DeviceMetrics.Outcome report(DeviceKeyMaterial.Key key, DeviceMetrics.Insight insight) {
        return metrics.report(sample(insight), new X509Certificate[] {key.certificate()});
    }

    /** A slow local network, one game using the processor, one update yesterday and an unexpected restart. */
    private static DeviceMetrics.Insight slow(boolean events) {
        Instant now = Instant.now();
        return new DeviceMetrics.Insight(new DeviceMetrics.Quality(45.0, 0, 60.0, 67),
                List.of(new DeviceMetrics.BusyProgram("game.exe", 60.0, 1L << 30),
                        new DeviceMetrics.BusyProgram("chrome.exe", 5.0, 2L << 30)),
                events ? new DeviceMetrics.Events(now.minusSeconds(3600), now,
                        List.of(new DeviceMetrics.Update("KB5048667", now.minusSeconds(86_400))),
                        List.of(new DeviceMetrics.ErrorCount("Microsoft-Windows-Kernel-Power", 41, 1),
                                new DeviceMetrics.ErrorCount("Application Error", 1000, 2))) : null);
    }

    @Test
    void theNewDataIsCheckedStoredKeptForItsTimeAndExplainsASlowRoom() {
        String name = "idata-" + UUID.randomUUID().toString().substring(0, 8);
        OrganizationId org = ((CreationResult.Created) TestOrganizations.creation(storage, audit)
                .create(new NewOrganization("Org " + name, name, "owner@example.org", null),
                        new OperatorActor(UUID.randomUUID(), "Operator", null, "setup"))).organization();
        UUID branch = UUID.randomUUID();
        UUID room = UUID.randomUUID();
        sql("INSERT INTO app.branch (organization_id, id, name, created_at, revision) VALUES ('" + org.value() + "', '"
                + branch + "', 'B', now(), 1); INSERT INTO app.room (organization_id, id, branch_id, name, created_at,"
                + " revision) VALUES ('" + org.value() + "', '" + room + "', '" + branch + "', '203', now(), 1);");
        List<DeviceKeyMaterial.Key> keyList = new ArrayList<>();
        List<UUID> devices = new ArrayList<>();
        for (int i = 1; i <= 3; i++) {
            DeviceKeyMaterial.Key key = keys.p256();
            keyList.add(key);
            devices.add(device(org, room, key, "PC-203-0" + i));
        }

        // Wrong values are refused before anything is stored.
        DeviceKeyMaterial.Key first = keyList.get(0);
        List<DeviceMetrics.BusyProgram> nine = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            nine.add(new DeviceMetrics.BusyProgram("p" + i + ".exe", 1.0, 1L));
        }
        Instant now = Instant.now();
        assertThat(report(first, new DeviceMetrics.Insight(new DeviceMetrics.Quality(1.0, 101, null, null), null, null)))
                .isEqualTo(new DeviceMetrics.Outcome.Invalid("quality"));
        assertThat(report(first, new DeviceMetrics.Insight(null, nine, null)))
                .isEqualTo(new DeviceMetrics.Outcome.Invalid("programs"));
        assertThat(report(first, new DeviceMetrics.Insight(null, List.of(new DeviceMetrics.BusyProgram("a.exe", 1.0, 1L),
                new DeviceMetrics.BusyProgram("a.exe", 2.0, 1L)), null)))
                .isEqualTo(new DeviceMetrics.Outcome.Invalid("programs[2]"));
        assertThat(report(first, new DeviceMetrics.Insight(null, null, new DeviceMetrics.Events(now, now.minusSeconds(1),
                List.of(), List.of())))).isEqualTo(new DeviceMetrics.Outcome.Invalid("events"));
        assertThat(report(first, new DeviceMetrics.Insight(null, null, new DeviceMetrics.Events(now.minusSeconds(60), now,
                List.of(), List.of(new DeviceMetrics.ErrorCount("x\u0001", 1, 1))))))
                .isEqualTo(new DeviceMetrics.Outcome.Invalid("events.errors[1]"));

        // Old rows go when the device reports.
        sql("INSERT INTO app.device_program_sample (organization_id, device_id, received_at, name, cpu, memory_bytes)"
                + " VALUES ('" + org.value() + "', '" + devices.get(0) + "', now() - interval '8 days', 'old.exe', 1, 1);"
                + " INSERT INTO app.device_error_count (organization_id, device_id, received_at, span_start, source,"
                + " event_id, count) VALUES ('" + org.value() + "', '" + devices.get(0) + "', now() - interval '31 days',"
                + " now() - interval '31 days', 'old', 1, 1);");

        // Three samples each within the last hour; the events travel with the first.
        for (int round = 0; round < 3; round++) {
            for (DeviceKeyMaterial.Key key : keyList) {
                assertThat(report(key, slow(round == 0))).isInstanceOf(DeviceMetrics.Outcome.Stored.class);
            }
            sql("UPDATE app.device_metric SET received_at = received_at - interval '5 minutes';"
                    + " UPDATE app.device_program_sample SET received_at = received_at - interval '5 minutes';");
        }
        String one = devices.get(0).toString();
        assertThat(sql("SELECT count(*) FROM app.device_metric WHERE device_id = '" + one + "' AND gateway_loss = 67"
                + " AND server_ms = 45;")).isEqualTo("3");
        assertThat(sql("SELECT count(*) FROM app.device_program_sample WHERE device_id = '" + one + "';")).isEqualTo("6");
        assertThat(sql("SELECT string_agg(name, ',') FROM app.device_update WHERE device_id = '" + one + "';"))
                .isEqualTo("KB5048667");
        assertThat(sql("SELECT sum(count) FROM app.device_error_count WHERE device_id = '" + one + "';")).isEqualTo("3");

        ConsolePrincipal admin = new ConsolePrincipal(org, UUID.randomUUID(), "IT", UUID.randomUUID(),
                Set.of("device.read", "device.manage"), Instant.now().plusSeconds(600), Instant.now(),
                AccessScope.ORGANIZATION);
        DeviceInsights.Causes causes = insights.roomCauses(admin, room).orElseThrow();
        assertThat(causes.notCollected()).isEmpty();
        assertThat(causes.checked()).contains("network_quality", "processes", "updates", "error_logs");
        assertThat(causes.causes()).extracting(InsightRules.Cause::kind).contains("room_network_local",
                "network_local", "heavy_program", "system_crashes", "recent_update", "room_heavy_program",
                "room_recent_update");
        assertThat(causes.causes().get(0).kind()).isEqualTo("room_network_local");
        InsightRules.Cause game = causes.causes().stream().filter(c -> c.kind().equals("room_heavy_program"))
                .findFirst().orElseThrow();
        assertThat(game.values()).containsEntry("program", "game.exe");
        assertThat(game.deviceIds()).containsExactlyInAnyOrderElementsOf(devices);
        InsightRules.DeviceHealth pc = insights.overview(admin, room).devices().get(0);
        InsightRules.Finding heavy = pc.findings().stream().filter(f -> f.kind().equals("heavy_program")).findFirst()
                .orElseThrow();
        assertThat(heavy.values()).containsEntry("program", "game.exe").containsEntry("cpu", 60.0);
        assertThat(pc.findings()).extracting(InsightRules.Finding::kind).doesNotContain("app_crashes");
    }
}
