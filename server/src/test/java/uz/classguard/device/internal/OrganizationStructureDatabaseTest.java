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
 * Buildings, floors, the place of a room and departments (map section 3, D-189, D-190) against PostgreSQL as the
 * application account with its row rules and the real audit log. Nothing is mocked.
 */
class OrganizationStructureDatabaseTest {

    private static final Set<String> ADMIN = Set.of("device.read", "group.manage");
    private static final Set<String> OWNER = Set.of("device.read", "group.manage", "user.manage");
    private static final Set<String> READER = Set.of("device.read");
    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static AuditLog audit;
    private static DeviceRooms rooms;
    private static DeviceBuildings buildings;
    private static DeviceDepartments departments;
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
        buildings = new DeviceBuildings(storage, audit, () -> false, Clock.systemUTC());
        departments = new DeviceDepartments(storage, audit, () -> false, Clock.systemUTC());
        a = organization("structure-a");
        b = organization("structure-b");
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

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    private static long records(OrganizationId org, String action) {
        return Long.parseLong(sql("SELECT count(*) FROM audit.organization_record WHERE organization_id = '"
                + org.value() + "' AND action = '" + action + "';"));
    }

    private static UUID person(OrganizationId org, String email, String state) {
        UUID id = UUID.randomUUID();
        sql("INSERT INTO app.user_account (organization_id, id, email, name, role, state, password_hash, created_at,"
                + " revision" + (state.equals("disabled") ? ", disabled_at" : "") + ") VALUES ('" + org.value() + "', '"
                + id + "', '" + email + "', 'Person " + email + "', 'read_only', '" + state + "', '$argon2id$x', now(), 1"
                + (state.equals("disabled") ? ", now()" : "") + ");");
        return id;
    }

    private static DeviceRooms.Branch branch(OrganizationId org, String name) {
        return ((DeviceRooms.Result.BranchDone) rooms.createBranch(user(org, ADMIN), name, "r", "192.0.2.1")).branch();
    }

    private static DeviceRooms.Room room(OrganizationId org, UUID branch, String name) {
        return ((DeviceRooms.Result.RoomDone) rooms.createRoom(user(org, ADMIN), branch, name, "r", "192.0.2.1"))
                .room();
    }

    private static DeviceRooms.Building building(OrganizationId org, UUID branch, String name) {
        return ((DeviceBuildings.Result.BuildingDone) buildings.createBuilding(user(org, ADMIN), branch, name, "r",
                "192.0.2.1")).building();
    }

    private static DeviceRooms.Floor floor(OrganizationId org, UUID building, String name, int level) {
        return ((DeviceBuildings.Result.FloorDone) buildings.createFloor(user(org, ADMIN), building, name, level, "r",
                "192.0.2.1")).floor();
    }

    private static DeviceDepartments.Department department(OrganizationId org, String name) {
        return ((DeviceDepartments.Result.Done) departments.create(user(org, ADMIN), name, "", "r", "192.0.2.1"))
                .department();
    }

    @Test
    void buildingsAndFloorsAreListedWithTheirBranchAndARoomTakesAPlaceInThem() {
        DeviceRooms.Branch branch = branch(a, "Campus");
        DeviceRooms.Building main = building(a, branch.id(), "Main");
        building(a, branch.id(), "Annex");
        DeviceRooms.Floor second = floor(a, main.id(), "Second", 2);
        floor(a, main.id(), "Ground", 0);
        floor(a, main.id(), "Basement", -1);
        DeviceRooms.Room lab = room(a, branch.id(), "Lab");

        DeviceRooms.Branch listed = rooms.list(user(a, READER)).stream().filter(x -> x.id().equals(branch.id()))
                .findFirst().orElseThrow();
        assertThat(listed.buildings()).extracting(DeviceRooms.Building::name).containsExactly("Annex", "Main");
        assertThat(listed.buildings().get(1).floors()).extracting(DeviceRooms.Floor::name)
                .containsExactly("Basement", "Ground", "Second");
        assertThat(listed.rooms().get(0).buildingId()).isNull();

        DeviceBuildings.Result placed = buildings.place(user(a, ADMIN), lab.id(), main.id(), second.id(),
                lab.revision(), "r", "192.0.2.1");
        DeviceRooms.Room room = ((DeviceBuildings.Result.RoomDone) placed).room();
        assertThat(room.buildingId()).isEqualTo(main.id());
        assertThat(room.floorId()).isEqualTo(second.id());
        assertThat(room.revision()).isEqualTo(lab.revision() + 1);
        assertThat(rooms.room(user(a, READER), lab.id()).orElseThrow().floorId()).isEqualTo(second.id());
        // The same place again changes nothing; an old revision is refused.
        assertThat(buildings.place(user(a, ADMIN), lab.id(), main.id(), second.id(), room.revision(), "r", "192.0.2.1"))
                .isEqualTo(new DeviceBuildings.Result.RoomDone(room));
        assertThat(buildings.place(user(a, ADMIN), lab.id(), null, null, lab.revision(), "r", "192.0.2.1"))
                .isEqualTo(new DeviceBuildings.Result.OldRevision());
        // Taken out again.
        DeviceRooms.Room out = ((DeviceBuildings.Result.RoomDone) buildings.place(user(a, ADMIN), lab.id(), null,
                null, room.revision(), "r", "192.0.2.1")).room();
        assertThat(out.buildingId()).isNull();
        assertThat(out.floorId()).isNull();
        assertThat(records(a, "building.created")).isGreaterThanOrEqualTo(2);
        assertThat(records(a, "floor.created")).isGreaterThanOrEqualTo(3);
    }

    @Test
    void aRoomTakesOnlyABuildingOfItsBranchAndAFloorOfThatBuilding() {
        DeviceRooms.Branch one = branch(a, "One branch");
        DeviceRooms.Branch two = branch(a, "Two branch");
        DeviceRooms.Building here = building(a, one.id(), "Here");
        DeviceRooms.Building there = building(a, two.id(), "There");
        DeviceRooms.Building other = building(a, one.id(), "Other");
        DeviceRooms.Floor otherFloor = floor(a, other.id(), "First", 1);
        DeviceRooms.Room room = room(a, one.id(), "Room");

        assertThatThrownBy(() -> buildings.place(user(a, ADMIN), room.id(), there.id(), null, room.revision(), "r",
                "192.0.2.1")).isInstanceOf(InvalidInput.class).extracting("field").isEqualTo("buildingId");
        assertThatThrownBy(() -> buildings.place(user(a, ADMIN), room.id(), here.id(), otherFloor.id(),
                room.revision(), "r", "192.0.2.1")).isInstanceOf(InvalidInput.class).extracting("field").isEqualTo("floorId");
        assertThatThrownBy(() -> buildings.place(user(a, ADMIN), room.id(), null, otherFloor.id(), room.revision(),
                "r", "192.0.2.1")).isInstanceOf(InvalidInput.class).extracting("field").isEqualTo("buildingId");
        // Even past the service, the database keeps the chain: a building of another branch is refused.
        assertThatThrownBy(() -> sql("UPDATE app.room SET building_id = '" + there.id() + "' WHERE id = '"
                + room.id() + "';")).hasMessageContaining("room_building_of_branch");
        assertThatThrownBy(() -> sql("UPDATE app.room SET floor_id = '" + otherFloor.id() + "' WHERE id = '"
                + room.id() + "';")).hasMessageContaining("room_floor_needs_building");
    }

    @Test
    void namesAreUniqueInTheirParentAndFullBuildingsAndFloorsAreNotDeleted() {
        DeviceRooms.Branch branch = branch(a, "Unique");
        DeviceRooms.Branch otherBranch = branch(a, "Unique other");
        DeviceRooms.Building block = building(a, branch.id(), "Block A");
        assertThat(buildings.createBuilding(user(a, ADMIN), branch.id(), "block a", "r", "192.0.2.1"))
                .isEqualTo(new DeviceBuildings.Result.NameUsed());
        assertThat(buildings.createBuilding(user(a, ADMIN), otherBranch.id(), "Block A", "r", "192.0.2.1"))
                .isInstanceOf(DeviceBuildings.Result.BuildingDone.class);
        DeviceRooms.Floor first = floor(a, block.id(), "1", 1);
        assertThat(buildings.createFloor(user(a, ADMIN), block.id(), "1", 3, "r", "192.0.2.1"))
                .isEqualTo(new DeviceBuildings.Result.NameUsed());
        assertThatThrownBy(() -> buildings.createFloor(user(a, ADMIN), block.id(), "Sky", 201, "r", "192.0.2.1"))
                .isInstanceOf(InvalidInput.class).extracting("field").isEqualTo("level");

        DeviceRooms.Room room = room(a, branch.id(), "Inside");
        buildings.place(user(a, ADMIN), room.id(), block.id(), first.id(), room.revision(), "r", "192.0.2.1");
        assertThat(buildings.deleteFloor(user(a, ADMIN), first.id(), "r", "192.0.2.1"))
                .isEqualTo(new DeviceBuildings.Result.NotEmpty("rooms", 1));
        assertThat(buildings.deleteBuilding(user(a, ADMIN), block.id(), "r", "192.0.2.1"))
                .isEqualTo(new DeviceBuildings.Result.NotEmpty("rooms", 1));
        rooms.deleteRoom(user(a, ADMIN), room.id(), "r", "192.0.2.1");
        assertThat(buildings.deleteBuilding(user(a, ADMIN), block.id(), "r", "192.0.2.1"))
                .isEqualTo(new DeviceBuildings.Result.NotEmpty("floors", 1));
        assertThat(buildings.deleteFloor(user(a, ADMIN), first.id(), "r", "192.0.2.1"))
                .isEqualTo(new DeviceBuildings.Result.Deleted());
        assertThat(buildings.deleteBuilding(user(a, ADMIN), block.id(), "r", "192.0.2.1"))
                .isEqualTo(new DeviceBuildings.Result.Deleted());
        assertThat(records(a, "building.deleted")).isGreaterThanOrEqualTo(1);
        assertThat(records(a, "floor.deleted")).isGreaterThanOrEqualTo(1);
    }

    @Test
    void anEmptyBranchGoesWithItsBuildingsAndFloors() {
        DeviceRooms.Branch branch = branch(a, "Gone");
        DeviceRooms.Building building = building(a, branch.id(), "Gone building");
        floor(a, building.id(), "Gone floor", 0);
        assertThat(rooms.deleteBranch(user(a, ADMIN), branch.id(), "r", "192.0.2.1"))
                .isEqualTo(new DeviceRooms.Result.Deleted());
        assertThat(sql("SELECT count(*) FROM app.building WHERE id = '" + building.id() + "';")).isEqualTo("0");
    }

    @Test
    void floorsAreRenamedAndMovedWithTheRevision() {
        DeviceRooms.Branch branch = branch(a, "Levels");
        DeviceRooms.Building building = building(a, branch.id(), "Tower");
        DeviceRooms.Floor floor = floor(a, building.id(), "Top", 5);
        DeviceRooms.Floor changed = ((DeviceBuildings.Result.FloorDone) buildings.changeFloor(user(a, ADMIN),
                floor.id(), "Roof", 6, floor.revision(), "r", "192.0.2.1")).floor();
        assertThat(changed).isEqualTo(new DeviceRooms.Floor(floor.id(), building.id(), "Roof", 6, 2));
        assertThat(buildings.changeFloor(user(a, ADMIN), floor.id(), "Roof", 7, floor.revision(), "r", "192.0.2.1"))
                .isEqualTo(new DeviceBuildings.Result.OldRevision());
        DeviceRooms.Building renamed = ((DeviceBuildings.Result.BuildingDone) buildings.renameBuilding(user(a, ADMIN),
                building.id(), "Tower B", building.revision(), "r", "192.0.2.1")).building();
        assertThat(renamed.floors()).containsExactly(changed);
        assertThat(renamed.revision()).isEqualTo(2);
    }

    @Test
    void departmentsHaveRoomsOfSeveralBranchesAndUsersAndAddingMovesThem() {
        DeviceRooms.Room north = room(a, branch(a, "North").id(), "N1");
        DeviceRooms.Room south = room(a, branch(a, "South").id(), "S1");
        UUID teacher = person(a, "teacher@example.org", "active");
        UUID gone = person(a, "gone@example.org", "disabled");
        DeviceDepartments.Department it = department(a, "Informatika");
        DeviceDepartments.Department math = department(a, "Matematika");
        assertThat(departments.create(user(a, ADMIN), "informatika", "", "r", "192.0.2.1"))
                .isEqualTo(new DeviceDepartments.Result.NameUsed());

        assertThat(departments.rooms(user(a, ADMIN), it.id(), List.of(north.id(), south.id()), null, "r", "192.0.2.1"))
                .isEqualTo(new DeviceDepartments.Result.Changed(2, true));
        assertThat(departments.members(user(a, OWNER), it.id(), List.of(teacher), null, "r", "192.0.2.1"))
                .isEqualTo(new DeviceDepartments.Result.Changed(1, true));
        assertThat(departments.members(user(a, OWNER), it.id(), List.of(gone), null, "r", "192.0.2.1"))
                .isEqualTo(new DeviceDepartments.Result.UserNotActive(gone));
        assertThat(rooms.room(user(a, READER), north.id()).orElseThrow().departmentId()).isEqualTo(it.id());

        DeviceDepartments.Details seen = departments.details(user(a, OWNER), it.id()).orElseThrow();
        assertThat(seen.rooms()).extracting(DeviceDepartments.RoomRef::name).containsExactly("N1", "S1");
        assertThat(seen.members()).extracting(DeviceDepartments.Member::email).containsExactly("teacher@example.org");
        assertThat(seen.department().roomCount()).isEqualTo(2);
        // Without user.manage the members are not answered.
        assertThat(departments.details(user(a, READER), it.id()).orElseThrow().members()).isNull();

        // Adding to another department moves the room.
        assertThat(departments.rooms(user(a, ADMIN), math.id(), List.of(north.id()), null, "r", "192.0.2.1"))
                .isEqualTo(new DeviceDepartments.Result.Changed(1, true));
        assertThat(departments.details(user(a, READER), it.id()).orElseThrow().rooms())
                .extracting(DeviceDepartments.RoomRef::name).containsExactly("S1");
        // Deleting a department frees its rooms and users.
        assertThat(departments.delete(user(a, ADMIN), it.id(), "r", "192.0.2.1"))
                .isEqualTo(new DeviceDepartments.Result.Deleted());
        assertThat(rooms.room(user(a, READER), south.id()).orElseThrow().departmentId()).isNull();
        assertThat(sql("SELECT count(*) FROM app.department_member WHERE user_id = '" + teacher + "';"))
                .isEqualTo("0");
        assertThat(records(a, "department.deleted")).isGreaterThanOrEqualTo(1);
    }

    @Test
    void departmentsAreChangedWithTheRevisionAndTheDescriptionIsChecked() {
        DeviceDepartments.Department d = department(a, "Tarix");
        DeviceDepartments.Department changed = ((DeviceDepartments.Result.Done) departments.change(user(a, ADMIN),
                d.id(), "Tarix kafedrasi", "Ikkinchi qavat\nxonalari", d.revision(), "r", "192.0.2.1")).department();
        assertThat(changed.revision()).isEqualTo(2);
        assertThat(departments.change(user(a, ADMIN), d.id(), "X", "", d.revision(), "r", "192.0.2.1"))
                .isEqualTo(new DeviceDepartments.Result.OldRevision());
        assertThatThrownBy(() -> departments.change(user(a, ADMIN), d.id(), "X", "bad\u0007", 2L, "r", "192.0.2.1"))
                .isInstanceOf(InvalidInput.class).extracting("field").isEqualTo("description");
        assertThat(departments.list(user(a, READER))).extracting(DeviceDepartments.Department::name)
                .contains("Tarix kafedrasi");
    }

    @Test
    void anotherOrganizationSeesAndChangesNoneOfIt() {
        DeviceRooms.Branch branch = branch(a, "Hidden");
        DeviceRooms.Building building = building(a, branch.id(), "Hidden building");
        DeviceRooms.Floor floor = floor(a, building.id(), "Hidden floor", 0);
        DeviceRooms.Room room = room(a, branch.id(), "Hidden room");
        DeviceDepartments.Department department = department(a, "Hidden department");
        UUID stranger = person(b, "stranger@example.org", "active");

        assertThat(rooms.list(user(b, READER))).noneMatch(x -> x.id().equals(branch.id()));
        assertThat(departments.list(user(b, READER))).noneMatch(x -> x.id().equals(department.id()));
        assertThat(departments.details(user(b, READER), department.id())).isEmpty();
        assertThat(buildings.createBuilding(user(b, ADMIN), branch.id(), "Mine", "r", "192.0.2.1"))
                .isEqualTo(new DeviceBuildings.Result.NotFound());
        assertThat(buildings.createFloor(user(b, ADMIN), building.id(), "Mine", 0, "r", "192.0.2.1"))
                .isEqualTo(new DeviceBuildings.Result.NotFound());
        assertThat(buildings.deleteFloor(user(b, ADMIN), floor.id(), "r", "192.0.2.1"))
                .isEqualTo(new DeviceBuildings.Result.NotFound());
        assertThat(buildings.place(user(b, ADMIN), room.id(), null, null, 1L, "r", "192.0.2.1"))
                .isEqualTo(new DeviceBuildings.Result.NotFound());
        assertThat(departments.rooms(user(b, ADMIN), department.id(), List.of(room.id()), null, "r", "192.0.2.1"))
                .isEqualTo(new DeviceDepartments.Result.NotFound());
        // A's department does not take B's user, nor A's own room into B's department.
        assertThat(departments.members(user(a, OWNER), department.id(), List.of(stranger), null, "r", "192.0.2.1"))
                .isEqualTo(new DeviceDepartments.Result.NotFound());
    }
}
