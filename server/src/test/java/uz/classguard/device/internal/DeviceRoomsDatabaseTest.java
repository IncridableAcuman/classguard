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
        rooms = new DeviceRooms(storage, audit, () -> false,
                (s, room, name, actor, request, address) -> java.util.Optional.empty(), Clock.systemUTC());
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

    /** Audit LOW 2: a room that a device leaves changes too (revision and its own record). */
    @Test
    void aRoomThatADeviceLeavesGetsANewRevisionAndItsOwnRecord() {
        DeviceRooms.Branch branch = branch(a, "Leaves");
        DeviceRooms.Room one = room(a, branch.id(), "From");
        DeviceRooms.Room two = room(a, branch.id(), "To");
        UUID pc = device(a, "PC-L", "active");
        rooms.devices(user(a, ADMIN), one.id(), List.of(pc), null, "r", "192.0.2.1");
        long fromBefore = rooms.room(user(a, READER), one.id()).orElseThrow().revision();

        assertThat(rooms.devices(user(a, ADMIN), two.id(), List.of(pc), null, "r", "192.0.2.1"))
                .isEqualTo(new DeviceRooms.Result.Devices(1, true));
        DeviceRooms.Room from = rooms.room(user(a, READER), one.id()).orElseThrow();
        assertThat(from.revision()).isEqualTo(fromBefore + 1);
        assertThat(from.deviceCount()).isZero();
        assertThat(sql("SELECT details->>'moved_to_other_room' || '|' || (details->>'to_room_id')"
                + " FROM audit.organization_record WHERE organization_id = '" + a.value() + "' AND action ="
                + " 'room.changed' AND target_id = '" + one.id() + "' AND details ? 'moved_to_other_room';"))
                .isEqualTo("1|" + two.id());
    }

    /** Audit LOW 3: revoked and retired devices stay in their room but are not counted. */
    @Test
    void revokedAndRetiredDevicesAreNotCounted() {
        DeviceRooms.Branch branch = branch(a, "Counts");
        DeviceRooms.Room room = room(a, branch.id(), "Lab");
        UUID first = device(a, "PC-C1", "active");
        UUID second = device(a, "PC-C2", "active");
        rooms.devices(user(a, ADMIN), room.id(), List.of(first, second), null, "r", "192.0.2.1");
        assertThat(rooms.room(user(a, READER), room.id()).orElseThrow().deviceCount()).isEqualTo(2);

        sql("UPDATE app.device SET state = 'revoked', revoked_at = now() WHERE id = '" + first + "';");
        assertThat(rooms.room(user(a, READER), room.id()).orElseThrow().deviceCount()).isEqualTo(1);
        assertThat(rooms.list(user(a, READER)).stream().flatMap(x -> x.rooms().stream())
                .filter(r -> r.id().equals(room.id())).findFirst().orElseThrow().deviceCount()).isEqualTo(1);
        assertThat(sql("SELECT count(*) FROM app.room_device WHERE room_id = '" + room.id() + "';")).isEqualTo("2");
    }

    /** Audit LOW 1: parallel creates of one name give one branch and "already exists", never a bare conflict. */
    @Test
    void parallelCreatesOfOneNameGiveOneBranchAndAlreadyExists() throws Exception {
        List<DeviceRooms.Result> results = parallel(8, i -> rooms.createBranch(user(a, ADMIN), "Race", "r",
                "192.0.2.1"));
        assertThat(results).filteredOn(DeviceRooms.Result.BranchDone.class::isInstance).hasSize(1);
        assertThat(results).filteredOn(DeviceRooms.Result.NameUsed.class::isInstance).hasSize(7);
    }

    /**
     * Audit LOW 1: parallel adds of one device to different rooms wait for each other (no bare conflict), and moves of
     * the same devices in opposite directions never deadlock; the device is in exactly one room.
     */
    @Test
    void parallelDeviceChangesWaitForEachOtherAndNeverDeadlock() throws Exception {
        DeviceRooms.Branch branch = branch(a, "Parallel");
        List<DeviceRooms.Room> targets = new java.util.ArrayList<>();
        for (int i = 0; i < 6; i++) {
            targets.add(room(a, branch.id(), "P" + i));
        }
        UUID pc = device(a, "PC-P", "active");
        List<DeviceRooms.Result> adds = parallel(6, i -> rooms.devices(user(a, ADMIN), targets.get(i).id(),
                List.of(pc), null, "r", "192.0.2.1"));
        assertThat(adds).allMatch(DeviceRooms.Result.Devices.class::isInstance);
        assertThat(sql("SELECT count(*) FROM app.room_device WHERE device_id = '" + pc + "';")).isEqualTo("1");

        UUID p = device(a, "PC-X", "active");
        UUID q = device(a, "PC-Y", "active");
        List<DeviceRooms.Result> moves = parallel(12, i -> rooms.devices(user(a, ADMIN),
                targets.get(i % 2).id(), i % 2 == 0 ? List.of(p, q) : List.of(q, p), null, "r", "192.0.2.1"));
        assertThat(moves).allMatch(DeviceRooms.Result.Devices.class::isInstance);
        assertThat(sql("SELECT count(*) || '|' || count(DISTINCT room_id) FROM app.room_device WHERE device_id IN ('"
                + p + "', '" + q + "');")).isEqualTo("2|1");
    }

    /** Runs the work n times at once (all start together); any exception fails the test. */
    private static List<DeviceRooms.Result> parallel(int n,
            java.util.function.IntFunction<DeviceRooms.Result> work) throws Exception {
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(n);
        try {
            java.util.concurrent.CyclicBarrier start = new java.util.concurrent.CyclicBarrier(n);
            List<java.util.concurrent.Future<DeviceRooms.Result>> futures = new java.util.ArrayList<>();
            for (int i = 0; i < n; i++) {
                int index = i;
                futures.add(pool.submit(() -> {
                    start.await();
                    return work.apply(index);
                }));
            }
            List<DeviceRooms.Result> results = new java.util.ArrayList<>();
            for (java.util.concurrent.Future<DeviceRooms.Result> f : futures) {
                results.add(f.get(60, java.util.concurrent.TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    /** FR-ADM-003 against the row rules: the filtered devices of the own organization with branch and room, recorded. */
    @Test
    void theDeviceExportWritesTheFilteredDevicesOfTheOwnOrganizationWithTheirRoom() {
        DeviceRooms.Branch branch = branch(a, "Export branch");
        DeviceRooms.Room room = room(a, branch.id(), "Export room");
        UUID inRoom = device(a, "=Export-PC-1", "active");
        device(a, "Export-PC-2", "pending");
        device(b, "Export-PC-other", "active");
        rooms.devices(user(a, ADMIN), room.id(), List.of(inRoom), null, "r", "192.0.2.1");
        long before = records(a, "device.exported");

        DeviceExport export = new DeviceExport(storage, audit, Clock.systemUTC());
        List<List<String>> rows = export.export(user(a, Set.of("device.read", "data.export")),
                new DeviceDirectory.Filter("export-pc", null, null, null, null, null, null, null, null), "r",
                "192.0.2.1").orElseThrow().rows();

        assertThat(rows).extracting(r -> r.get(1)).containsExactly("=Export-PC-1", "Export-PC-2");
        assertThat(rows.get(0).subList(9, 11)).containsExactly("Export branch", "Export room");
        assertThat(rows.get(1).subList(9, 11)).containsExactly(null, null);
        assertThat(records(a, "device.exported")).isEqualTo(before + 1);
        assertThat(export.export(user(a, Set.of("device.read", "data.export")),
                new DeviceDirectory.Filter("export-pc", "revoked", null, null, null, null, null, null, null), "r",
                null).orElseThrow().rows()).isEmpty();
    }
}
