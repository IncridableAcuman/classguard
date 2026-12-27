package uz.classguard.device.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.cert.X509Certificate;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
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
import uz.classguard.platform.api.AccessScope;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.DeviceKeys;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.RulesSigningKey;
import uz.classguard.platform.api.Storage;
import uz.classguard.support.DeviceKeyMaterial;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/**
 * Wake-on-LAN and the screen lock against PostgreSQL with change file 0082 (map 11, D-280): the wake task goes to an
 * online computer of the target's network (else of its room) of the same organization and carries the target's
 * hardware addresses signed; the audit names the computer woken; the lock carries its minutes and notice.
 */
class DeviceWakeAndLockDatabaseTest {

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static AuditLog audit;
    private static DeviceTasks tasks;
    private static DeviceInventory inventory;
    private static DeviceKeyMaterial keys;
    private static int counter;

    @BeforeAll
    static void start() throws Exception {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        audit = TestAuditLogs.real();
        inventory = new DeviceInventory(storage, new DeviceAgentIdentity(storage));
        tasks = new DeviceTasks(storage, audit, () -> false, new DeviceAgentIdentity(storage), Clock.systemUTC(),
                signingKey());
        keys = new DeviceKeyMaterial(material.root());
    }

    @AfterAll
    static void stop() {
        testStorage.close();
        database.close();
        material.close();
    }

    private static RulesSigningKey signingKey() throws Exception {
        KeyPair pair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        return new RulesSigningKey() {
            @Override
            public boolean available() {
                return true;
            }

            @Override
            public String keyId() {
                return "0123456789abcdef";
            }

            @Override
            public byte[] publicKey() {
                byte[] e = pair.getPublic().getEncoded();
                return Arrays.copyOfRange(e, 12, e.length);
            }

            @Override
            public byte[] sign(byte[] data) {
                try {
                    java.security.Signature s = java.security.Signature.getInstance("Ed25519");
                    s.initSign(pair.getPrivate());
                    s.update(data);
                    return s.sign();
                } catch (java.security.GeneralSecurityException e) {
                    throw new IllegalStateException(e);
                }
            }
        };
    }

    private record School(OrganizationId id, ConsolePrincipal admin, UUID room, UUID otherRoom) {
    }

    private static School school() {
        String name = "wake-" + (++counter);
        OrganizationId org = ((CreationResult.Created) TestOrganizations.creation(storage, audit)
                .create(new NewOrganization("Org " + name, name, "owner@example.org", null),
                        new OperatorActor(UUID.randomUUID(), "Operator", null, "setup"))).organization();
        UUID user = UUID.randomUUID();
        UUID branch = UUID.randomUUID();
        UUID room = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        sql("INSERT INTO app.user_account (organization_id, id, email, name, role, scope, state, password_hash,"
                + " created_at, revision) VALUES ('" + org.value() + "', '" + user + "', 'it@" + name + ".test', 'IT',"
                + " 'it_administrator', 'organization', 'active', chr(36) || 'argon2id' || chr(36) || 'v=19', now(), 1);"
                + " INSERT INTO app.branch (organization_id, id, name, created_at, revision) VALUES ('" + org.value()
                + "', '" + branch + "', 'B', now(), 1);"
                + " INSERT INTO app.room (organization_id, id, branch_id, name, created_at, revision) VALUES ('"
                + org.value() + "', '" + room + "', '" + branch + "', '101', now(), 1), ('" + org.value() + "', '"
                + other + "', '" + branch + "', '102', now(), 1);");
        ConsolePrincipal admin = new ConsolePrincipal(org, user, "IT", UUID.randomUUID(),
                Set.of("device.read", "device.manage"), Instant.now().plusSeconds(600), Instant.now(),
                AccessScope.ORGANIZATION);
        return new School(org, admin, room, other);
    }

    /** A device; {@code online} sets the last contact now, else an hour ago; {@code address} reports an adapter. */
    private static UUID device(OrganizationId org, DeviceKeyMaterial.Key key, boolean online, UUID room,
            String mac, String address) {
        UUID id = UUID.randomUUID();
        String fingerprint = DeviceKeys.fingerprint(key.certificate().getPublicKey());
        sql("INSERT INTO app.device (organization_id, id, name, os, state, ownership, created_at, suspected_copy,"
                + " revision, activated_at, last_seen_at) VALUES ('" + org.value() + "', '" + id + "', 'PC-"
                + (++counter) + "', 'windows', 'active', 'corporate', now() - interval '2 hours', false, 1, now(), "
                + (online ? "now()" : "now() - interval '1 hour'") + ");"
                + " INSERT INTO app.device_credential (organization_id, id, device_id, fingerprint, key_protection,"
                + " started_at) VALUES ('" + org.value() + "', gen_random_uuid(), '" + id + "', '" + fingerprint
                + "', 'file', now() - interval '2 hours');"
                + (room == null ? "" : " INSERT INTO app.room_device (organization_id, device_id, room_id, added_at)"
                        + " VALUES ('" + org.value() + "', '" + id + "', '" + room + "', now());"));
        if (mac != null) {
            DeviceInventory.Facts facts = new DeviceInventory.Facts("PC", "Dell", "M", "SN", "CPU", 4, 1L << 30,
                    1L << 34, 1L << 33, "Windows 11 Pro", "24H2", "26100", "amd64", Map.of());
            assertThat(inventory.report(new DeviceInventory.Report(Instant.now().minusSeconds(5), false, facts, null,
                    null, List.of(new DeviceInventory.Adapter("Ethernet", mac, List.of(address)))),
                    new X509Certificate[] {key.certificate()})).isNotNull();
        }
        return id;
    }

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    @Test
    void wakeGoesToAnOnlineComputerOfTheSameNetworkAndIsSigned() {
        School s = school();
        DeviceKeyMaterial.Key targetKey = keys.p256();
        DeviceKeyMaterial.Key roomKey = keys.p256();
        DeviceKeyMaterial.Key netKey = keys.p256();
        UUID target = device(s.id(), targetKey, false, s.room(), "aa:bb:cc:00:00:01", "10.1.2.20");
        UUID inRoom = device(s.id(), roomKey, true, s.room(), "aa:bb:cc:00:00:02", "192.168.5.5");
        UUID sameNet = device(s.id(), netKey, true, s.otherRoom(), "aa:bb:cc:00:00:03", "10.1.2.30");
        // Another organization's online computer on the same network is never used.
        School other = school();
        device(other.id(), keys.p256(), true, null, "aa:bb:cc:00:00:09", "10.1.2.31");

        DeviceTasks.Creation c = tasks.forDevice(s.admin(), target, "wake", null, null, "r1", "127.0.0.1");
        DeviceTasks.Task task = ((DeviceTasks.Creation.Created) c).tasks().get(0);
        assertThat(task.device()).isEqualTo(sameNet);
        assertThat(task.wakeDevice()).isEqualTo(target);
        assertThat(sql("SELECT target_id::text || ' ' || (details ->> 'relay') FROM audit.organization_record"
                + " WHERE organization_id = '" + s.id().value() + "' AND action = 'device.task_created'"
                + " AND details ->> 'kind' = 'wake';")).isEqualTo(target + " " + sameNet);

        DeviceTasks.Delivery d = ((DeviceTasks.AgentAnswer.Tasks) tasks.fetch(
                new X509Certificate[] {netKey.certificate()})).tasks().get(0);
        String doc = new String(d.document(), StandardCharsets.UTF_8);
        assertThat(doc).contains("\"kind\":\"wake\"", "\"deviceId\":\"" + target + "\"",
                "\"macs\":[\"aa:bb:cc:00:00:01\"]", "\"addresses\":[\"10.1.2.20\"]");
        assertThat(tasks.report(new X509Certificate[] {netKey.certificate()}, task.id(), "succeeded",
                "wake packet sent", null)).isInstanceOf(DeviceTasks.AgentAnswer.Stored.class);
        // The computer woken lists the task too.
        assertThat(tasks.list(s.admin(), target).orElseThrow()).extracting(DeviceTasks.Task::id)
                .containsExactly(task.id());

        // Without a computer on its network the room's online computer sends it.
        sql("UPDATE app.device SET last_seen_at = now() - interval '1 hour' WHERE id = '" + sameNet + "';");
        DeviceTasks.Task viaRoom = ((DeviceTasks.Creation.Created) tasks.forDevice(s.admin(), target, "wake", null,
                null, "r2", "127.0.0.1")).tasks().get(0);
        assertThat(viaRoom.device()).isEqualTo(inRoom);

        assertThat(tasks.forDevice(s.admin(), inRoom, "wake", null, null, "r3", "127.0.0.1"))
                .isEqualTo(new DeviceTasks.Creation.Unavailable("already_online"));
        UUID unknown = device(s.id(), keys.p256(), false, s.room(), null, null);
        assertThat(tasks.forDevice(s.admin(), unknown, "wake", null, null, "r4", "127.0.0.1"))
                .isEqualTo(new DeviceTasks.Creation.Unavailable("no_hardware_address"));
        UUID alone = device(s.id(), keys.p256(), false, null, "aa:bb:cc:00:00:05", "172.16.0.5");
        assertThat(tasks.forDevice(s.admin(), alone, "wake", null, null, "r5", "127.0.0.1"))
                .isEqualTo(new DeviceTasks.Creation.Unavailable("no_relay"));
    }

    @Test
    void aRoomWakesOnlyItsComputersThatAreOff() {
        School s = school();
        UUID off = device(s.id(), keys.p256(), false, s.room(), "aa:bb:cc:00:01:01", "10.9.9.20");
        UUID on = device(s.id(), keys.p256(), true, s.room(), "aa:bb:cc:00:01:02", "10.9.9.21");
        DeviceTasks.Creation.Created c = (DeviceTasks.Creation.Created) tasks.forRoom(s.admin(), s.room(), "wake",
                null, "r1", "127.0.0.1");
        assertThat(c.tasks()).hasSize(1);
        assertThat(c.tasks().get(0).wakeDevice()).isEqualTo(off);
        assertThat(c.tasks().get(0).device()).isEqualTo(on);
        assertThat(c.skipped()).isEqualTo(1);
        assertThat(tasks.forRoom(s.admin(), s.otherRoom(), "wake", null, "r2", "127.0.0.1"))
                .isEqualTo(new DeviceTasks.Creation.NoActiveDevice());
    }

    @Test
    void theScreenLockCarriesItsMinutesAndNotice() {
        School s = school();
        DeviceKeyMaterial.Key key = keys.p256();
        UUID pc = device(s.id(), key, true, s.room(), null, null);
        DeviceTasks.Task lock = ((DeviceTasks.Creation.Created) tasks.forDevice(s.admin(), pc, "screen_lock", null,
                new DeviceTasks.LockOptions(30, " Diqqat, doskaga qarang "), "r1", "127.0.0.1")).tasks().get(0);
        assertThat(lock.lockMinutes()).isEqualTo(30);
        DeviceTasks.Task standard = ((DeviceTasks.Creation.Created) tasks.forRoom(s.admin(), s.room(), "screen_lock",
                DeviceTasks.LockOptions.NONE, "r2", "127.0.0.1")).tasks().get(0);
        assertThat(standard.lockMinutes()).isEqualTo(DeviceTasks.LOCK_DEFAULT_MINUTES);
        tasks.forDevice(s.admin(), pc, "screen_unlock", null, null, "r3", "127.0.0.1");
        List<String> docs = ((DeviceTasks.AgentAnswer.Tasks) tasks.fetch(new X509Certificate[] {key.certificate()}))
                .tasks().stream().map(t -> new String(t.document(), StandardCharsets.UTF_8)).toList();
        assertThat(docs).hasSize(3);
        assertThat(docs.get(0)).contains("\"lockMinutes\":30", "\"lockMessage\":\"Diqqat, doskaga qarang\"");
        assertThat(docs.get(1)).contains("\"lockMinutes\":45", "\"lockMessage\":null");
        assertThat(docs.get(2)).contains("\"kind\":\"screen_unlock\"").doesNotContain("lockMinutes");

        assertThat(tasks.forDevice(s.admin(), pc, "screen_lock", null, new DeviceTasks.LockOptions(0, null), "r",
                "127.0.0.1")).isEqualTo(new DeviceTasks.Creation.Invalid("minutes"));
        assertThat(tasks.forDevice(s.admin(), pc, "screen_lock", null, new DeviceTasks.LockOptions(241, null), "r",
                "127.0.0.1")).isEqualTo(new DeviceTasks.Creation.Invalid("minutes"));
        assertThat(tasks.forDevice(s.admin(), pc, "screen_lock", null,
                new DeviceTasks.LockOptions(5, "x".repeat(201)), "r", "127.0.0.1"))
                .isEqualTo(new DeviceTasks.Creation.Invalid("message"));
        assertThat(tasks.forDevice(s.admin(), pc, "lock", null, new DeviceTasks.LockOptions(5, null), "r",
                "127.0.0.1")).isEqualTo(new DeviceTasks.Creation.Invalid("minutes"));
    }
}
