package uz.classguard.device.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.security.cert.X509Certificate;
import java.time.Instant;
import java.util.List;
import java.util.Map;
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
import uz.classguard.platform.api.DeviceKeys;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Storage;
import uz.classguard.support.DeviceKeyMaterial;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/**
 * Results of the managed device settings against PostgreSQL as the application account with the row rules of change
 * file 0057 (FR-POL-004, FR-POL-005, D-240).
 */
class DeviceSettingResultsDatabaseTest {

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static AuditLog audit;
    private static DeviceSettingResults results;
    private static DeviceKeyMaterial keys;
    private static OrganizationId a;
    private static OrganizationId b;

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        audit = TestAuditLogs.real();
        results = new DeviceSettingResults(storage, new DeviceAgentIdentity(storage));
        keys = new DeviceKeyMaterial(material.root());
        a = organization("dsr-a");
        b = organization("dsr-b");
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

    private static UUID device(OrganizationId org, DeviceKeyMaterial.Key key, String state, boolean copy) {
        UUID id = UUID.randomUUID();
        String fingerprint = DeviceKeys.fingerprint(key.certificate().getPublicKey());
        String lifecycle = switch (state) {
            case "active" -> ", activated_at";
            case "revoked" -> ", revoked_at";
            default -> "";
        };
        sql("INSERT INTO app.device (organization_id, id, name, os, state, ownership, created_at, suspected_copy,"
                + " revision" + lifecycle + ") VALUES ('" + org.value() + "', '" + id + "', 'PC', 'windows', '"
                + state + "', 'corporate', now() - interval '1 hour', " + copy + ", 1"
                + (lifecycle.isEmpty() ? "" : ", now()") + ");"
                + " INSERT INTO app.device_credential (organization_id, id, device_id, fingerprint, key_protection,"
                + " started_at) VALUES ('" + org.value() + "', gen_random_uuid(), '" + id + "', '" + fingerprint
                + "', 'file', now() - interval '1 hour');");
        return id;
    }

    private static final String SUM = "a".repeat(64);

    private static DeviceSettingResults.Outcome report(DeviceKeyMaterial.Key key, DeviceSettingResults.Reported... r) {
        return results.report(new X509Certificate[] {key.certificate()}, SUM, List.of(r));
    }

    private static DeviceSettingResults.Reported result(String setting, String result, String reason, Instant time) {
        return new DeviceSettingResults.Reported(setting, result, reason, POLICY, 3, time);
    }

    private static final UUID POLICY = UUID.randomUUID();

    private static ConsolePrincipal reader(OrganizationId org) {
        return new ConsolePrincipal(org, UUID.randomUUID(), "Admin", UUID.randomUUID(), Set.of("device.read"),
                Instant.now().plusSeconds(600), Instant.now());
    }

    private static String events(UUID device) {
        return sql("SELECT coalesce(string_agg(summary, ' / ' ORDER BY occurred_at, summary), '-')"
                + " FROM app.device_event WHERE device_id = '" + device + "' AND type = 'setting_result';");
    }

    @Test
    void theLatestResultPerSettingIsKeptAndOnlyChangesGoToTheHistory() {
        DeviceKeyMaterial.Key key = keys.p256();
        UUID device = device(a, key, "active", false);
        Instant t = Instant.now().minusSeconds(60).truncatedTo(java.time.temporal.ChronoUnit.SECONDS);

        assertThat(report(key, result("firewall", "applied", null, t), result("screenLockMinutes", "failed",
                "failed: managed by another tool", t))).isEqualTo(new DeviceSettingResults.Outcome.Saved(2));
        assertThat(report(key, result("firewall", "applied", null, t.plusSeconds(5))))
                .isEqualTo(new DeviceSettingResults.Outcome.Saved(0));
        // An older result than the stored one changes nothing.
        assertThat(report(key, result("firewall", "failed", "x", t.minusSeconds(30))))
                .isEqualTo(new DeviceSettingResults.Outcome.Saved(0));

        List<DeviceSettingResults.Stored> stored = results.read(reader(a), device).orElseThrow();
        assertThat(stored).extracting(DeviceSettingResults.Stored::setting, DeviceSettingResults.Stored::result,
                DeviceSettingResults.Stored::policyVersion).containsExactly(
                        org.assertj.core.groups.Tuple.tuple("firewall", "applied", 3),
                        org.assertj.core.groups.Tuple.tuple("screenLockMinutes", "failed", 3));
        assertThat(stored.get(0).reportedAt()).isEqualTo(t.plusSeconds(5));
        assertThat(events(device)).isEqualTo("Firewall: applied (policy version 3). / Screen lock: failed (policy"
                + " version 3) — failed: managed by another tool.");

        assertThat(report(key, new DeviceSettingResults.Reported("firewall", "released", null, null, null,
                t.plusSeconds(10)))).isEqualTo(new DeviceSettingResults.Outcome.Saved(1));
        assertThat(results.read(reader(a), device).orElseThrow()).extracting(DeviceSettingResults.Stored::setting)
                .containsExactly("screenLockMinutes");
        assertThat(events(device)).contains("Firewall is no longer managed; the original value is back.");
        // Another organization does not see the device.
        assertThat(results.read(reader(b), device)).isEmpty();
    }

    @Test
    void wrongReportsAndInactiveDevicesAreRefused() {
        DeviceKeyMaterial.Key pending = keys.p256();
        device(a, pending, "pending", false);
        DeviceKeyMaterial.Key copy = keys.p256();
        device(a, copy, "active", true);
        DeviceKeyMaterial.Key key = keys.p256();
        device(a, key, "active", false);
        Instant now = Instant.now();

        assertThat(report(pending, result("firewall", "applied", null, now)))
                .isInstanceOf(DeviceSettingResults.Outcome.NotActive.class);
        assertThat(report(copy, result("firewall", "applied", null, now)))
                .isInstanceOf(DeviceSettingResults.Outcome.NotActive.class);
        assertThat(report(keys.p256(), result("firewall", "applied", null, now)))
                .isInstanceOf(DeviceSettingResults.Outcome.Refused.class);
        assertThat(report(key, result("firewall", "applied", null, now.plusSeconds(3600))))
                .isEqualTo(new DeviceSettingResults.Outcome.Invalid("results[1].time"));
        assertThat(report(key, result("firewall", "failed", null, now)))
                .isEqualTo(new DeviceSettingResults.Outcome.Invalid("results[1].reason"));
        assertThat(report(key, result("usb", "applied", null, now)))
                .isEqualTo(new DeviceSettingResults.Outcome.Invalid("results[1].setting"));
        assertThat(report(key, result("firewall", "applied", null, now), result("firewall", "applied", null, now)))
                .isEqualTo(new DeviceSettingResults.Outcome.Invalid("results[2].setting"));
        assertThat(results.report(new X509Certificate[] {key.certificate()}, "nope",
                List.of(result("firewall", "applied", null, now))))
                .isEqualTo(new DeviceSettingResults.Outcome.Invalid("policyChecksum"));
    }
}
