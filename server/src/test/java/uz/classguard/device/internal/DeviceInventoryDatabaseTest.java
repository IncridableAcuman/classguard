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

/**
 * Inventory against PostgreSQL as the application account with the row rules of change file 0031 (FR-INV-001,
 * FR-INV-003; device map 5.12 to 5.14).
 */
class DeviceInventoryDatabaseTest {

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static AuditLog audit;
    private static DeviceInventory inventory;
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
        keys = new DeviceKeyMaterial(material.root());
        a = organization("inv-a");
        b = organization("inv-b");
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

    @Test
    void theFirstReportIsStoredLaterOnesUpdateAndOnlyRealChangesGoToTheHistory() {
        DeviceKeyMaterial.Key key = keys.p256();
        UUID id = device(a, key, "active", false);
        Instant collected = Instant.now().minusSeconds(60);

        // "unchanged" before any report: the agent must send everything.
        assertThat(report(key, new DeviceInventory.Report(collected, true, null)))
                .isInstanceOf(DeviceInventory.Outcome.Needed.class);

        assertThat(report(key, new DeviceInventory.Report(collected, false, facts("Latitude 5420", 100L << 30))))
                .isEqualTo(new DeviceInventory.Outcome.Stored(true, java.util.List.of()));
        assertThat(events(id)).isEqualTo("inventory_received:First hardware and system inventory received.");
        DeviceInventory.Stored stored = inventory.read(reader(a), id).orElseThrow().orElseThrow();
        assertThat(stored.facts()).isEqualTo(facts("Latitude 5420", 100L << 30));
        assertThat(stored.receivedAt()).isEqualTo(stored.confirmedAt());

        // Only the free space moved: stored, no history entry.
        report(key, new DeviceInventory.Report(Instant.now(), false, facts("Latitude 5420", 90L << 30)));
        assertThat(sql("SELECT count(*) FROM app.device_event WHERE device_id = '" + id + "';")).isEqualTo("1");
        assertThat(inventory.read(reader(a), id).orElseThrow().orElseThrow().facts().diskFreeBytes())
                .isEqualTo(90L << 30);

        // Confirmation: confirmed_at moves, received_at stays.
        assertThat(report(key, new DeviceInventory.Report(Instant.now(), true, null)))
                .isInstanceOf(DeviceInventory.Outcome.Confirmed.class);
        DeviceInventory.Stored confirmed = inventory.read(reader(a), id).orElseThrow().orElseThrow();
        assertThat(confirmed.confirmedAt()).isAfter(confirmed.receivedAt());

        // The model changes and the serial number becomes unreadable: one entry naming both.
        DeviceInventory.Facts unreadable = new DeviceInventory.Facts("PC-12", "Dell Inc.", "Latitude 7440", null,
                "Intel(R) Core(TM) i5", 8, 16L << 30, 512L << 30, 90L << 30, "Windows 11 Pro", "24H2",
                "26100.2894", "amd64", Map.of("serialNumber", "access denied"));
        assertThat(report(key, new DeviceInventory.Report(Instant.now(), false, unreadable)))
                .isEqualTo(new DeviceInventory.Outcome.Stored(false, java.util.List.of("model", "serial number")));
        assertThat(sql("SELECT summary FROM app.device_event WHERE device_id = '" + id
                + "' AND type = 'inventory_changed';")).isEqualTo("Inventory changed: model, serial number.");
        assertThat(inventory.read(reader(a), id).orElseThrow().orElseThrow().facts().unknown())
                .isEqualTo(Map.of("serialNumber", "access denied"));
        // No audit record for inventory (SRS §7.4).
        assertThat(sql("SELECT count(*) FROM audit.organization_record WHERE organization_id = '" + a.value()
                + "' AND action LIKE 'device.inventory%';")).isEqualTo("0");
    }

    @Test
    void onlyAnActiveDeviceThatIsNotASuspectedCopyMayReport() {
        DeviceKeyMaterial.Key pending = keys.p256();
        device(a, pending, "pending", false);
        DeviceKeyMaterial.Key copy = keys.p256();
        device(a, copy, "active", true);
        DeviceKeyMaterial.Key revoked = keys.p256();
        device(a, revoked, "revoked", false);
        DeviceInventory.Report report = new DeviceInventory.Report(Instant.now(), false, facts("X", 1));

        assertThat(report(pending, report)).isInstanceOf(DeviceInventory.Outcome.NotActive.class);
        assertThat(report(copy, report)).isInstanceOf(DeviceInventory.Outcome.NotActive.class);
        assertThat(report(revoked, report)).isInstanceOf(DeviceInventory.Outcome.Refused.class);
        assertThat(report(keys.p256(), report)).isInstanceOf(DeviceInventory.Outcome.Refused.class);
        assertThat(inventory.report(report, null)).isInstanceOf(DeviceInventory.Outcome.Refused.class);
    }

    @Test
    void aClockFarAheadIsRefusedAndALittleAheadIsStoredAsServerTime() {
        DeviceKeyMaterial.Key key = keys.p256();
        UUID id = device(a, key, "active", false);
        assertThat(report(key, new DeviceInventory.Report(Instant.now().plusSeconds(3600), false, facts("X", 1))))
                .isEqualTo(new DeviceInventory.Outcome.Invalid("collectedAt"));
        report(key, new DeviceInventory.Report(Instant.now().plusSeconds(120), false, facts("X", 1)));
        assertThat(sql("SELECT collected_at = received_at FROM app.device_inventory WHERE device_id = '" + id + "';"))
                .isEqualTo("t");
    }

    @Test
    void anotherOrganizationSeesNoInventory() {
        DeviceKeyMaterial.Key key = keys.p256();
        UUID id = device(a, key, "active", false);
        report(key, new DeviceInventory.Report(Instant.now(), false, facts("X", 1)));

        assertThat(inventory.read(reader(b), id)).isEmpty();
        assertThat(inventory.read(reader(b), UUID.randomUUID())).isEmpty();
        // A device without inventory: found, nothing stored.
        UUID bare = device(b, keys.p256(), "active", false);
        assertThat(inventory.read(reader(b), bare)).contains(java.util.Optional.empty());
    }

    @Test
    void theSoftwareListIsReplacedByEachReportThatCarriesItAndChangesGoToTheHistory() {
        DeviceKeyMaterial.Key key = keys.p256();
        UUID id = device(a, key, "active", false);
        // Facts without a list: no software yet.
        report(key, new DeviceInventory.Report(Instant.now(), false, facts("X", 1)));
        assertThat(inventory.software(reader(a), id, null)).contains(java.util.Optional.empty());

        report(key, new DeviceInventory.Report(Instant.now(), false, facts("X", 1), java.util.List.of(
                new DeviceInventory.Program("Google Chrome", "130.0", "Google LLC"),
                new DeviceInventory.Program("Roblox Player", null, null))));
        DeviceInventory.Software first = inventory.software(reader(a), id, null).orElseThrow().orElseThrow();
        assertThat(first.total()).isEqualTo(2);
        assertThat(first.items()).containsExactly(new DeviceInventory.Program("Google Chrome", "130.0", "Google LLC"),
                new DeviceInventory.Program("Roblox Player", "", null));
        assertThat(sql("SELECT summary FROM app.device_event WHERE device_id = '" + id
                + "' AND type = 'software_received';")).isEqualTo("Installed software received: 2 programs.");

        // A report without a list keeps it; "unchanged" too.
        report(key, new DeviceInventory.Report(Instant.now(), false, facts("X", 1)));
        report(key, new DeviceInventory.Report(Instant.now(), true, null));
        assertThat(inventory.software(reader(a), id, null).orElseThrow().orElseThrow().total()).isEqualTo(2);

        report(key, new DeviceInventory.Report(Instant.now(), false, facts("X", 1), java.util.List.of(
                new DeviceInventory.Program("Google Chrome", "131.0", "Google LLC"))));
        assertThat(sql("SELECT summary FROM app.device_event WHERE device_id = '" + id
                + "' AND type = 'software_changed';"))
                .isEqualTo("Software changed: updated Google Chrome 130.0 → 131.0; removed Roblox Player.");
        assertThat(inventory.software(reader(a), id, "CHROME").orElseThrow().orElseThrow().items())
                .extracting(DeviceInventory.Program::version).containsExactly("131.0");
        assertThat(inventory.software(reader(a), id, "roblox").orElseThrow().orElseThrow().items()).isEmpty();
        assertThat(inventory.software(reader(b), id, null)).isEmpty();
    }

    @Test
    void theSameHardwareEnrolledAgainLinksToTheEarlierRecordAsAHint() {
        DeviceKeyMaterial.Key oldKey = keys.p256();
        UUID old = device(a, oldKey, "active", false);
        DeviceKeyMaterial.Key newKey = keys.p256();
        UUID renewed = device(a, newKey, "active", false);
        DeviceKeyMaterial.Key otherKey = keys.p256();
        UUID other = device(a, otherKey, "active", false);
        sql("UPDATE app.device SET created_at = now() - interval '30 days' WHERE id = '" + old + "';");
        String serial = "SN-" + UUID.randomUUID();
        java.util.function.Function<String, DeviceInventory.Facts> facts = sn -> new DeviceInventory.Facts("PC-1",
                "Lenovo", "ThinkCentre M70", sn, null, null, null, null, null, null, null, null, null, Map.of());
        report(oldKey, new DeviceInventory.Report(Instant.now(), false, facts.apply(serial)));
        report(newKey, new DeviceInventory.Report(Instant.now(), false, facts.apply(serial)));
        report(otherKey, new DeviceInventory.Report(Instant.now(), false, facts.apply(serial + "-x")));

        DeviceDirectory directory = new DeviceDirectory(storage, java.time.Clock.systemUTC());
        assertThat(directory.details(reader(a), renewed).orElseThrow().possibleEarlierDevice()).isEqualTo(old);
        // The older record does not point to the newer one; other hardware is not linked.
        assertThat(directory.details(reader(a), old).orElseThrow().possibleEarlierDevice()).isNull();
        assertThat(directory.details(reader(a), other).orElseThrow().possibleEarlierDevice()).isNull();
        // A hint only: the new record inherits nothing and is not marked.
        assertThat(sql("SELECT suspected_copy::text || '|' || (earlier_device_id IS NULL) FROM app.device"
                + " WHERE id = '" + renewed + "';")).isEqualTo("false|true");
    }

    /** FR-INV-002, FR-INV-004 (D-239): the protection part is stored, kept when absent, and changes go to history. */
    @Test
    void theProtectionStateIsStoredKeptWhenAbsentAndItsChangesGoToTheHistory() {
        DeviceKeyMaterial.Key key = keys.p256();
        UUID id = device(a, key, "active", false);
        Instant at = Instant.now().minusSeconds(60).truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        report(key, new DeviceInventory.Report(at, false, facts("X", 1), null));
        assertThat(inventory.read(reader(a), id).orElseThrow().orElseThrow().protection()).isNull();

        DeviceInventory.Protection first = new DeviceInventory.Protection("on", "on", null, 3, at.minusSeconds(30),
                java.util.Map.of("screenLock", "can be changed by the user"));
        report(key, new DeviceInventory.Report(at, false, facts("X", 1), null, first));
        DeviceInventory.Stored stored = inventory.read(reader(a), id).orElseThrow().orElseThrow();
        assertThat(stored.protection()).isEqualTo(first);
        assertThat(stored.protectionAt()).isNotNull();

        // Absent: the stored state stays and nothing is written.
        report(key, new DeviceInventory.Report(Instant.now(), false, facts("X", 1), null));
        assertThat(inventory.read(reader(a), id).orElseThrow().orElseThrow().protection()).isEqualTo(first);

        report(key, new DeviceInventory.Report(Instant.now(), false, facts("X", 1), null,
                new DeviceInventory.Protection("on", "off", null, 0, Instant.now().minusSeconds(5),
                        java.util.Map.of())));
        assertThat(events(id)).contains("protection_received:Protection state received: disk encryption on,"
                + " firewall on, screen lock unknown, missing updates 3.")
                .endsWith("protection_changed:Protection changed: firewall on → off, missing updates 3 → 0.");
    }

    /** FR-INV-001 on request (D-239): the database accepts a task of kind inventory. */
    @Test
    void theTaskKindInventoryIsAllowed() {
        assertThat(sql("SELECT pg_get_constraintdef(oid) FROM pg_constraint WHERE conname = 'device_task_kind_check';"))
                .contains("'inventory'::text", "'command'::text");
    }
}
