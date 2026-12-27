package uz.classguard.device.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.security.cert.X509Certificate;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.device.api.DeviceRegistration;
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
 * Network adapters of the inventory and the device list compared with Guardo (map 5.17, D-273), against PostgreSQL as
 * the application account with its row rules: adapters stored and checked, the list shows room, signed-in account and
 * addresses, and its search finds a device by name, account or the start of an IP address; never another
 * organization's device.
 */
class DeviceNetworksDatabaseTest {

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static AuditLog audit;
    private static DeviceInventory inventory;
    private static DeviceDirectory directory;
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
        directory = new DeviceDirectory(storage, Clock.systemUTC());
        keys = new DeviceKeyMaterial(material.root());
        a = organization("net-a");
        b = organization("net-b");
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

    private static UUID device(OrganizationId org, DeviceKeyMaterial.Key key, String name, String account) {
        UUID id = UUID.randomUUID();
        String fingerprint = DeviceKeys.fingerprint(key.certificate().getPublicKey());
        sql("INSERT INTO app.device (organization_id, id, name, os, state, ownership, created_at, suspected_copy,"
                + " revision, activated_at, last_seen_at, session_account, session_account_admin) VALUES ('"
                + org.value() + "', '" + id + "', '" + name + "', 'windows', 'active', 'corporate', now() - interval"
                + " '1 hour', false, 1, now(), now(), " + (account == null ? "NULL, NULL" : "'" + account + "', true")
                + ");"
                + " INSERT INTO app.device_credential (organization_id, id, device_id, fingerprint, key_protection,"
                + " started_at) VALUES ('" + org.value() + "', gen_random_uuid(), '" + id + "', '" + fingerprint
                + "', 'file', now() - interval '1 hour');");
        return id;
    }

    private static DeviceInventory.Facts facts() {
        return new DeviceInventory.Facts("PC-12", "Dell Inc.", "Latitude", "SN123", "Intel(R) Core(TM) i5", 8,
                16L << 30, 512L << 30, 100L << 30, "Windows 11 Pro", "24H2", "26100.2894", "amd64", Map.of());
    }

    private static DeviceInventory.Outcome report(DeviceKeyMaterial.Key key, List<DeviceInventory.Adapter> networks) {
        return inventory.report(new DeviceInventory.Report(Instant.now().minusSeconds(5), false, facts(), null, null,
                networks), new X509Certificate[] {key.certificate()});
    }

    private static ConsolePrincipal reader(OrganizationId org) {
        return new ConsolePrincipal(org, UUID.randomUUID(), "Admin", UUID.randomUUID(), Set.of("device.read"),
                Instant.now().plusSeconds(600), Instant.now());
    }

    private static List<String> search(OrganizationId org, String text) {
        return directory.list(reader(org), new DeviceDirectory.Filter(text, null, null, null, null, null, null, null,
                null, null)).items().stream().map(DeviceDirectory.Listed::name).sorted().toList();
    }

    @Test
    void adaptersAreStoredReadBackAndSearchableTogetherWithTheSignedInAccount() {
        DeviceKeyMaterial.Key key = keys.p256();
        UUID pc = device(a, key, "LAB-PC-07", "LAB-PC-07\\student");
        device(a, keys.p256(), "LAB-PC-08", null);
        device(b, keys.p256(), "OTHER-PC", "LAB-PC-07\\student");
        List<DeviceInventory.Adapter> nets = List.of(
                new DeviceInventory.Adapter("Ethernet", "00:1a:2b:3c:4d:5e", List.of("192.168.10.27")),
                new DeviceInventory.Adapter("Wi-Fi", "00:1a:2b:3c:4d:5f", List.of()));
        assertThat(report(key, nets)).isInstanceOf(DeviceInventory.Outcome.Stored.class);
        assertThat(inventory.read(reader(a), pc).orElseThrow().orElseThrow().networks()).isEqualTo(nets);

        assertThat(search(a, "192.168.10")).containsExactly("LAB-PC-07");
        assertThat(search(a, "168.10")).isEmpty(); // the start of an address only
        assertThat(search(a, "student")).containsExactly("LAB-PC-07");
        assertThat(search(a, "pc-0")).containsExactly("LAB-PC-07", "LAB-PC-08");
        assertThat(search(b, "192.168.10")).isEmpty();

        // A later report without adapters leaves the stored ones.
        assertThat(report(key, null)).isInstanceOf(DeviceInventory.Outcome.Stored.class);
        assertThat(search(a, "192.168.10.27")).containsExactly("LAB-PC-07");
    }

    @Test
    void theListShowsRoomBranchAccountAndAddresses() {
        DeviceKeyMaterial.Key key = keys.p256();
        UUID pc = device(a, key, "ROOM-PC", "ROOM-PC\\teacher");
        UUID branch = UUID.randomUUID();
        UUID room = UUID.randomUUID();
        sql("INSERT INTO app.branch (organization_id, id, name, created_at, revision) VALUES ('" + a.value() + "', '"
                + branch + "', 'Markaz', now(), 1); INSERT INTO app.room (organization_id, id, branch_id, name,"
                + " created_at, revision) VALUES ('" + a.value() + "', '" + room + "', '" + branch + "', 'IT2', now(),"
                + " 1); INSERT INTO app.room_device (organization_id, device_id, room_id, added_at) VALUES ('"
                + a.value() + "', '" + pc + "', '" + room + "', now());");
        report(key, List.of(new DeviceInventory.Adapter("Ethernet", "00:1a:2b:3c:4d:60", List.of("10.1.2.3"))));
        DeviceDirectory.Listed listed = directory.list(reader(a), new DeviceDirectory.Filter("ROOM-PC", null, null,
                null, null, null, null, null, null, null)).items().get(0);
        assertThat(listed.seen()).isEqualTo(new DeviceDirectory.Seen(new DeviceDirectory.RoomRef(room, "IT2", branch,
                "Markaz"), "ROOM-PC\\teacher", true, List.of("10.1.2.3")));
    }

    @Test
    void wrongAdaptersAreRefused() {
        assertThatThrownBy(() -> DeviceInventory.adapters(List.of(new DeviceInventory.Adapter("Eth", "00-1A-2B-3C-4D-5E",
                List.of()))))
                .isInstanceOf(DeviceRegistration.InvalidFact.class);
        assertThatThrownBy(() -> DeviceInventory.adapters(List.of(new DeviceInventory.Adapter("Eth",
                "00:1a:2b:3c:4d:5e", List.of("300.1.1.1")))))
                .isInstanceOf(DeviceRegistration.InvalidFact.class);
        assertThatThrownBy(() -> DeviceInventory.adapters(List.of(new DeviceInventory.Adapter("Eth\n",
                "00:1a:2b:3c:4d:5e", List.of()))))
                .isInstanceOf(DeviceRegistration.InvalidFact.class);
        List<DeviceInventory.Adapter> nine = java.util.stream.IntStream.range(0, 9).mapToObj(i ->
                new DeviceInventory.Adapter("e" + i, "00:1a:2b:3c:4d:5e", List.of())).toList();
        assertThatThrownBy(() -> DeviceInventory.adapters(nine)).isInstanceOf(DeviceRegistration.InvalidFact.class);
        assertThat(DeviceInventory.adapters(List.of(new DeviceInventory.Adapter(" Wi-Fi ", "00:1a:2b:3c:4d:5e",
                List.of("10.0.0.1"))))).containsExactly(new DeviceInventory.Adapter("Wi-Fi", "00:1a:2b:3c:4d:5e",
                List.of("10.0.0.1")));
    }
}
