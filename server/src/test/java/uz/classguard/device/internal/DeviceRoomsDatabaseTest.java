package uz.classguard.device.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import uz.classguard.organization.api.CreationResult;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.organization.api.NewOrganization;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.organization.internal.TestOrganizations;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Storage;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/**
 * Branches and rooms against PostgreSQL as the application account with its row rules, with the real audit log
 * (classroom track C-1, D-165). Nothing is mocked.
 */
class DeviceRoomsDatabaseTest {

    private static final Set<String> ADMIN = Set.of("device.read", "group.manage");
    private static final Set<String> READER = Set.of("device.read");
    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static AuditLog audit;
    private static DeviceRooms rooms;
    private static DeviceDirectory directory;
    private static OrganizationId a;
    private static OrganizationId b;

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        audit = TestAuditLogs.real();
        rooms = new DeviceRooms(storage, audit, () -> false, Clock.systemUTC());
        directory = new DeviceDirectory(storage, Clock.systemUTC());
        a = organization("rooms-a");
        b = organization("rooms-b");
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

    private static ConsolePrincipal user(OrganizationId org, Set<String> permissions) {
        return new ConsolePrincipal(org, UUID.randomUUID(), "Admin", UUID.randomUUID(), permissions,
                Instant.now().plusSeconds(600), Instant.now());
    }

    private static UUID device(OrganizationId org, String name, String state) {
        UUID id = UUID.randomUUID();
        String times = switch (state) {
            case "active" -> ", activated_at";
            case "revoked" -> ", revoked_at";
            default -> "";
        };
        sql("INSERT INTO app.device (organization_id, id, name, os, state, ownership, created_at, suspected_copy,"
                + " revision" + times + ") VALUES ('" + org.value() + "', '" + id + "', '" + name + "', 'windows', '"
                + state + "', 'corporate', now(), false, 1" + (times.isEmpty() ? "" : ", now()") + ");");
        return id;
    }

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    private static long records(OrganizationId org, String action) {
        return Long.parseLong(sql("SELECT count(*) FROM audit.organization_record WHERE organization_id = '"
                + org.value() + "' AND action = '" + action + "';"));
    }

    private static DeviceRooms.Branch branch(OrganizationId org, String name) {
        return ((DeviceRooms.Result.BranchDone) rooms.createBranch(user(org, ADMIN), name, "r", "192.0.2.1")).branch();
    }

    private static DeviceRooms.Room room(OrganizationId org, UUID branch, String name) {
        return ((DeviceRooms.Result.RoomDone) rooms.createRoom(user(org, ADMIN), branch, name, "r", "192.0.2.1"))
                .room();
    }

    @Test
    void branchesAndRoomsAreListedByNameWithTheirDeviceCounts() {
        DeviceRooms.Branch yangiariq = branch(a, "Yangiariq");
        DeviceRooms.Branch urganch = branch(a, "Urganch");
        DeviceRooms.Room three = room(a, yangiariq.id(), "Room 3");
        room(a, yangiariq.id(), "Room 10");
        room(a, urganch.id(), "Room 3");
        UUID pc1 = device(a, "PC-01", "active");
        UUID pc2 = device(a, "PC-02", "pending");
        assertThat(rooms.devices(user(a, ADMIN), three.id(), List.of(pc1, pc2), null, "r", "192.0.2.1"))
                .isEqualTo(new DeviceRooms.Result.Devices(2, true));

        // Other tests add branches to the same organization: only the order of these two is checked.
        List<DeviceRooms.Branch> list = rooms.list(user(a, READER)).stream()
                .filter(x -> x.name().equals("Urganch") || x.name().equals("Yangiariq")).toList();
        assertThat(list).extracting(DeviceRooms.Branch::name).containsExactly("Urganch", "Yangiariq");
        assertThat(list.get(1).rooms()).extracting(DeviceRooms.Room::name, DeviceRooms.Room::deviceCount)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("Room 10", 0L),
                        org.assertj.core.groups.Tuple.tuple("Room 3", 2L));
        // The devices of a room, and the room on the device page.
        assertThat(directory.list(user(a, READER), new DeviceDirectory.Filter(null, null, null, null, null,
                three.id(), null, null, null)).items()).extracting(DeviceDirectory.Listed::name)
                .containsExactly("PC-01", "PC-02");
        assertThat(directory.details(user(a, READER), pc1).orElseThrow().room())
                .isEqualTo(new DeviceDirectory.RoomRef(three.id(), "Room 3", yangiariq.id(), "Yangiariq"));
        assertThat(records(a, "branch.created")).isGreaterThanOrEqualTo(2);
        assertThat(records(a, "room.created")).isGreaterThanOrEqualTo(3);
    }

    @Test
    void namesAreUniqueRegardlessOfCapitalsAndRevisionsProtectRenames() {
        DeviceRooms.Branch main = branch(a, "Markaz");
        assertThat(rooms.createBranch(user(a, ADMIN), "MARKAZ", "r", "192.0.2.1"))
                .isInstanceOf(DeviceRooms.Result.NameUsed.class);
        // The same name in another organization is fine (tenant isolation).
        assertThat(rooms.createBranch(user(b, ADMIN), "Markaz", "r", "192.0.2.1"))
                .isInstanceOf(DeviceRooms.Result.BranchDone.class);
        DeviceRooms.Room lab = room(a, main.id(), "Lab");
        assertThat(rooms.createRoom(user(a, ADMIN), main.id(), "lab", "r", "192.0.2.1"))
                .isInstanceOf(DeviceRooms.Result.NameUsed.class);
        assertThat(rooms.renameRoom(user(a, ADMIN), lab.id(), "Lab A", 1L, "r", "192.0.2.1"))
                .isEqualTo(new DeviceRooms.Result.RoomDone(new DeviceRooms.Room(lab.id(), main.id(), "Lab A", 0, 2)));
        assertThat(rooms.renameRoom(user(a, ADMIN), lab.id(), "Lab B", 1L, "r", "192.0.2.1"))
                .isInstanceOf(DeviceRooms.Result.OldRevision.class);
        assertThatThrownBy(() -> rooms.createBranch(user(a, ADMIN), " padded", "r", "192.0.2.1"))
                .isInstanceOf(InvalidInput.class);
        assertThat(sql("SELECT count(*) FROM audit.organization_record WHERE action = 'room.changed' AND target_id = '"
                + lab.id() + "';")).isEqualTo("1");
    }

    @Test
    void aDeviceIsInOneRoomAndMovesWhenAddedToAnother() {
        DeviceRooms.Branch branch = branch(a, "Moves");
        DeviceRooms.Room one = room(a, branch.id(), "One");
        DeviceRooms.Room two = room(a, branch.id(), "Two");
        UUID pc = device(a, "PC-M", "active");
        rooms.devices(user(a, ADMIN), one.id(), List.of(pc), null, "r", "192.0.2.1");
        assertThat(rooms.devices(user(a, ADMIN), one.id(), List.of(pc), null, "r", "192.0.2.1"))
                .isEqualTo(new DeviceRooms.Result.Devices(0, false));
        assertThat(rooms.devices(user(a, ADMIN), two.id(), List.of(pc), null, "r", "192.0.2.1"))
                .isEqualTo(new DeviceRooms.Result.Devices(1, true));
        assertThat(sql("SELECT count(*) || '|' || min(room_id::text) FROM app.room_device WHERE device_id = '" + pc
                + "';")).isEqualTo("1|" + two.id());
        // Removing it from the room it is not in changes nothing.
        assertThat(rooms.devices(user(a, ADMIN), one.id(), null, List.of(pc), "r", "192.0.2.1"))
                .isEqualTo(new DeviceRooms.Result.Devices(0, false));
        assertThat(rooms.devices(user(a, ADMIN), two.id(), null, List.of(pc), "r", "192.0.2.1"))
                .isEqualTo(new DeviceRooms.Result.Devices(1, true));
        // A revoked device cannot be added; a device of another organization is not found.
        UUID revoked = device(a, "PC-R", "revoked");
        assertThat(rooms.devices(user(a, ADMIN), one.id(), List.of(revoked), null, "r", "192.0.2.1"))
                .isEqualTo(new DeviceRooms.Result.DeviceEnded(revoked));
        UUID foreign = device(b, "PC-B", "active");
        assertThat(rooms.devices(user(a, ADMIN), one.id(), List.of(foreign), null, "r", "192.0.2.1"))
                .isInstanceOf(DeviceRooms.Result.NotFound.class);
    }

    @Test
    void aBranchWithRoomsStaysAndDeletingARoomFreesItsDevices() {
        DeviceRooms.Branch branch = branch(a, "Deletes");
        DeviceRooms.Room room = room(a, branch.id(), "Old room");
        UUID pc = device(a, "PC-D", "active");
        rooms.devices(user(a, ADMIN), room.id(), List.of(pc), null, "r", "192.0.2.1");
        assertThat(rooms.deleteBranch(user(a, ADMIN), branch.id(), "r", "192.0.2.1"))
                .isEqualTo(new DeviceRooms.Result.HasRooms(1));
        assertThat(rooms.deleteRoom(user(a, ADMIN), room.id(), "r", "192.0.2.1"))
                .isInstanceOf(DeviceRooms.Result.Deleted.class);
        assertThat(directory.details(user(a, READER), pc).orElseThrow().room()).isNull();
        assertThat(rooms.deleteBranch(user(a, ADMIN), branch.id(), "r", "192.0.2.1"))
                .isInstanceOf(DeviceRooms.Result.Deleted.class);
        assertThat(sql("SELECT details->>'devices_removed' FROM audit.organization_record WHERE organization_id = '"
                + a.value() + "' AND action = 'room.deleted' AND target_id = '" + room.id() + "';")).isEqualTo("1");
    }

    @Test
    void anotherOrganizationNeitherSeesNorChangesTheRooms() {
        DeviceRooms.Branch branch = branch(a, "Private");
        DeviceRooms.Room room = room(a, branch.id(), "Secret room");
        assertThat(rooms.list(user(b, READER))).extracting(DeviceRooms.Branch::name).doesNotContain("Private");
        assertThat(rooms.room(user(b, READER), room.id())).isEmpty();
        assertThat(rooms.renameRoom(user(b, ADMIN), room.id(), "Taken", 1L, "r", "192.0.2.1"))
                .isInstanceOf(DeviceRooms.Result.NotFound.class);
        assertThat(rooms.createRoom(user(b, ADMIN), branch.id(), "Inside", "r", "192.0.2.1"))
                .isInstanceOf(DeviceRooms.Result.NotFound.class);
        assertThat(rooms.deleteBranch(user(b, ADMIN), branch.id(), "r", "192.0.2.1"))
                .isInstanceOf(DeviceRooms.Result.NotFound.class);
    }
}
