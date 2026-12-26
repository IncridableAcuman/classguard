package uz.classguard.device.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.security.cert.X509Certificate;
import java.time.Instant;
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

/** Unwanted software (APP-01, change file 0037) against PostgreSQL as the application account. */
class UnwantedSoftwareDatabaseTest {

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static AuditLog audit;
    private static DeviceInventory inventory;
    private static UnwantedSoftware unwanted;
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
        inventory = new DeviceInventory(storage, new DeviceAgentIdentity(storage));
        unwanted = new UnwantedSoftware(storage, audit, () -> false, java.time.Clock.systemUTC());
        keys = new DeviceKeyMaterial(material.root());
        a = organization("unw-a");
        b = organization("unw-b");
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

    private static DeviceInventory.Facts facts(String model, long free) {
        return new DeviceInventory.Facts("PC-12", "Dell Inc.", model, "SN123", "Intel(R) Core(TM) i5", 8,
                16L << 30, 512L << 30, free, "Windows 11 Pro", "24H2", "26100.2894", "amd64",
                Map.of());
    }

    private static DeviceInventory.Outcome report(DeviceKeyMaterial.Key key, DeviceInventory.Report report) {
        return inventory.report(report, new X509Certificate[] {key.certificate()});
    }

    private static ConsolePrincipal reader(OrganizationId org) {
        return new ConsolePrincipal(org, UUID.randomUUID(), "Admin", UUID.randomUUID(), Set.of("device.read"),
                Instant.now().plusSeconds(600), Instant.now());
    }

    private static String events(UUID device) {
        return sql("SELECT coalesce(string_agg(type || ':' || summary, ' / ' ORDER BY occurred_at, type), '-')"
                + " FROM app.device_event WHERE device_id = '" + device + "';");
    }

    private static ConsolePrincipal admin(OrganizationId org) {
        return new ConsolePrincipal(org, UUID.randomUUID(), "Aziza Admin", UUID.randomUUID(),
                Set.of("device.read", "policy.manage"), Instant.now().plusSeconds(600), Instant.now());
    }

    private static UUID withPrograms(OrganizationId org, String state, String... names) {
        DeviceKeyMaterial.Key key = keys.p256();
        UUID id = device(org, key, "active", false);
        java.util.List<DeviceInventory.Program> list = java.util.Arrays.stream(names)
                .map(n -> new DeviceInventory.Program(n, "1.0", null)).toList();
        report(key, new DeviceInventory.Report(Instant.now(), false, facts("X", 1), list));
        if (!"active".equals(state)) {
            sql("UPDATE app.device SET state = '" + state + "', retired_at = now(), removal_confirmed = false WHERE id = '" + id + "';");
        }
        return id;
    }

    @Test
    void aPatternFindsMatchingProgramsOnReachedDevicesOnly() {
        UUID lab = withPrograms(a, "active", "Roblox Player", "Google Chrome");
        withPrograms(a, "active", "Zoom Workplace");
        withPrograms(a, "retired", "Roblox Player");
        withPrograms(b, "active", "Roblox Player");

        UnwantedSoftware.Result added = unwanted.add(admin(a), "  roblox ", "Games are not allowed", "r",
                "192.0.2.1");
        assertThat(added).isInstanceOf(UnwantedSoftware.Result.Done.class);
        UUID id = ((UnwantedSoftware.Result.Done) added).pattern().id();
        assertThat(unwanted.add(admin(a), "ROBLOX", null, "r", "192.0.2.1"))
                .isInstanceOf(UnwantedSoftware.Result.Used.class);
        assertThat(unwanted.add(admin(a), "x", null, "r", "192.0.2.1"))
                .isEqualTo(new UnwantedSoftware.Result.Invalid("pattern"));

        assertThat(unwanted.list(admin(a))).singleElement().satisfies(p -> {
            assertThat(p.pattern()).isEqualTo("roblox");
            assertThat(p.note()).isEqualTo("Games are not allowed");
            assertThat(p.devices()).isEqualTo(1);
        });
        assertThat(unwanted.findings(admin(a))).singleElement().satisfies(f -> {
            assertThat(f.deviceId()).isEqualTo(lab);
            assertThat(f.program()).isEqualTo("Roblox Player");
            assertThat(f.version()).isEqualTo("1.0");
            assertThat(f.patternId()).isEqualTo(id);
        });
        // The other organization has no pattern, so no finding, although it has the program.
        assertThat(unwanted.list(admin(b))).isEmpty();
        assertThat(unwanted.findings(admin(b))).isEmpty();
        assertThat(unwanted.remove(admin(b), id, "r", "192.0.2.1"))
                .isInstanceOf(UnwantedSoftware.Result.NotFound.class);

        assertThat(unwanted.remove(admin(a), id, "r", "192.0.2.1"))
                .isEqualTo(new UnwantedSoftware.Result.Done(null));
        assertThat(unwanted.findings(admin(a))).isEmpty();
        assertThat(sql("SELECT string_agg(action || ':' || target_name, ',' ORDER BY action)"
                + " FROM audit.organization_record WHERE organization_id = '" + a.value()
                + "' AND target_kind = 'unwanted_software';"))
                .isEqualTo("software.unwanted_added:roblox,software.unwanted_removed:roblox");
    }
}
