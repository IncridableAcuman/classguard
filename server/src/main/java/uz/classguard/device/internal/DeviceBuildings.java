package uz.classguard.device.internal;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Supplier;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageException;
import uz.classguard.platform.api.StorageSession;

/**
 * Buildings of a branch, floors of a building and the place of a room (map items 3.7 to 3.9, D-189). Every change
 * needs {@code group.manage}; reading is part of the branch list ({@link DeviceRooms#list}).
 * <ul>
 * <li>Names as for branches and rooms: unique in the parent regardless of capital letters (409
 * {@code already_exists}). A floor has a level from -10 to 200 (0 the ground floor) that orders the floors.</li>
 * <li>A building with floors or rooms, or a floor with rooms, cannot be deleted (409 {@code state_conflict}).</li>
 * <li>The place of a room: a building of the room's own branch or none, and a floor of that building or none (a floor
 * needs a building); anything else is 422 on field {@code buildingId} or {@code floorId}. The rules of the room do
 * not change (D-191).</li>
 * <li>Every change locks the changed row and is stored with its audit record ({@code building.created},
 * {@code building.changed}, {@code building.deleted}, {@code floor.created}, {@code floor.changed},
 * {@code floor.deleted}, {@code room.changed} with the place before and after).</li>
 * </ul>
 */
public class DeviceBuildings {

    public sealed interface Result {
        record BuildingDone(DeviceRooms.Building building) implements Result {
        }

        record FloorDone(DeviceRooms.Floor floor) implements Result {
        }

        record RoomDone(DeviceRooms.Room room) implements Result {
        }

        record Deleted() implements Result {
        }

        record NotFound() implements Result {
        }

        record NameUsed() implements Result {
        }

        record OldRevision() implements Result {
        }

        /** The building or floor still has rooms or floors (409); {@code what} is {@code rooms} or {@code floors}. */
        record NotEmpty(String what, long count) implements Result {
        }
    }

    private final Storage storage;
    private final AuditLog audit;
    private final AuditStorageState storageState;
    private final Clock clock;

    public DeviceBuildings(Storage storage, AuditLog audit, AuditStorageState storageState, Clock clock) {
        this.storage = storage;
        this.audit = audit;
        this.storageState = storageState;
        this.clock = clock;
    }

    public Result createBuilding(ConsolePrincipal admin, UUID branch, String name, String requestId, String address) {
        OrganizationId organization = organization(admin);
        String checked = DeviceGroups.name(name);
        storageState.refuseOrdinaryChange();
        Instant now = now();
        UUID id = UUID.randomUUID();
        return unique(() -> storage.inOrganization(organization, Access.READ_WRITE, s -> {
            if (!admin.scope().reachesBranch(branch)) {
                return new Result.NotFound();
            }
            Optional<Row> found = s.queryOne("SELECT name FROM app.branch WHERE id = ? FOR SHARE", branch);
            if (found.isEmpty()) {
                return new Result.NotFound();
            }
            if (used(s, "SELECT id FROM app.building WHERE branch_id = ? AND lower(name) = lower(?)", branch, checked,
                    null)) {
                return new Result.NameUsed();
            }
            s.update("INSERT INTO app.building (organization_id, id, branch_id, name, created_at, revision)"
                    + " VALUES (?, ?, ?, ?, ?, 1)", organization, id, branch, checked, now);
            TreeMap<String, String> details = new TreeMap<>();
            details.put("branch", found.get().getString("name"));
            record(s, admin, requestId, address, "building.created", "building", id, checked, details);
            return new Result.BuildingDone(new DeviceRooms.Building(id, branch, checked, List.of(), 1));
        }));
    }

    public Result renameBuilding(ConsolePrincipal admin, UUID id, String name, Long revision, String requestId,
            String address) {
        OrganizationId organization = organization(admin);
        String checked = DeviceGroups.name(name);
        revision(revision);
        storageState.refuseOrdinaryChange();
        return unique(() -> storage.inOrganization(organization, Access.READ_WRITE, s -> {
            if (!reachesBuilding(s, admin, id)) {
                return new Result.NotFound();
            }
            Optional<Row> found = s.queryOne("SELECT branch_id, name, revision FROM app.building WHERE id = ?"
                    + " FOR UPDATE", id);
            if (found.isEmpty()) {
                return new Result.NotFound();
            }
            UUID branch = found.get().getUuid("branch_id");
            if (found.get().getLong("revision") != revision.longValue()) {
                return new Result.OldRevision();
            }
            if (used(s, "SELECT id FROM app.building WHERE branch_id = ? AND lower(name) = lower(?)", branch, checked,
                    id)) {
                return new Result.NameUsed();
            }
            String before = found.get().getString("name");
            long after = revision;
            if (!before.equals(checked)) {
                after = revision + 1;
                s.update("UPDATE app.building SET name = ?, revision = ? WHERE id = ?", checked, after, id);
                record(s, admin, requestId, address, "building.changed", "building", id, checked,
                        changed("name", before, checked));
            }
            List<DeviceRooms.Floor> floors = s.query("SELECT id, building_id, name, level, revision FROM app.floor"
                    + " WHERE building_id = ? ORDER BY level, lower(name), id", id).stream().map(DeviceRooms::floor)
                    .toList();
            return new Result.BuildingDone(new DeviceRooms.Building(id, branch, checked, floors, after));
        }));
    }

    public Result deleteBuilding(ConsolePrincipal admin, UUID id, String requestId, String address) {
        OrganizationId organization = organization(admin);
        storageState.refuseOrdinaryChange();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            if (!reachesBuilding(s, admin, id)) {
                return new Result.NotFound();
            }
            Optional<Row> found = s.queryOne("SELECT name FROM app.building WHERE id = ? FOR UPDATE", id);
            if (found.isEmpty()) {
                return new Result.NotFound();
            }
            long rooms = count(s, "SELECT count(*) AS n FROM app.room WHERE building_id = ?", id);
            if (rooms > 0) {
                return new Result.NotEmpty("rooms", rooms);
            }
            long floors = count(s, "SELECT count(*) AS n FROM app.floor WHERE building_id = ?", id);
            if (floors > 0) {
                return new Result.NotEmpty("floors", floors);
            }
            if (s.update("DELETE FROM app.building WHERE id = ?", id) != 1) {
                throw new IllegalStateException("building delete: building not deleted");
            }
            record(s, admin, requestId, address, "building.deleted", "building", id, found.get().getString("name"),
                    new TreeMap<>());
            return new Result.Deleted();
        });
    }

    public Result createFloor(ConsolePrincipal admin, UUID building, String name, Integer level, String requestId,
            String address) {
        OrganizationId organization = organization(admin);
        String checked = DeviceGroups.name(name);
        int checkedLevel = level(level);
        storageState.refuseOrdinaryChange();
        Instant now = now();
        UUID id = UUID.randomUUID();
        return unique(() -> storage.inOrganization(organization, Access.READ_WRITE, s -> {
            if (!reachesBuilding(s, admin, building)) {
                return new Result.NotFound();
            }
            Optional<Row> found = s.queryOne("SELECT name FROM app.building WHERE id = ? FOR SHARE", building);
            if (found.isEmpty()) {
                return new Result.NotFound();
            }
            if (used(s, "SELECT id FROM app.floor WHERE building_id = ? AND lower(name) = lower(?)", building, checked,
                    null)) {
                return new Result.NameUsed();
            }
            s.update("INSERT INTO app.floor (organization_id, id, building_id, name, level, created_at, revision)"
                    + " VALUES (?, ?, ?, ?, ?, ?, 1)", organization, id, building, checked, checkedLevel, now);
            TreeMap<String, String> details = new TreeMap<>();
            details.put("building", found.get().getString("name"));
            details.put("level", Integer.toString(checkedLevel));
            record(s, admin, requestId, address, "floor.created", "floor", id, checked, details);
            return new Result.FloorDone(new DeviceRooms.Floor(id, building, checked, checkedLevel, 1));
        }));
    }

    public Result changeFloor(ConsolePrincipal admin, UUID id, String name, Integer level, Long revision,
            String requestId, String address) {
        OrganizationId organization = organization(admin);
        String checked = DeviceGroups.name(name);
        int checkedLevel = level(level);
        revision(revision);
        storageState.refuseOrdinaryChange();
        return unique(() -> storage.inOrganization(organization, Access.READ_WRITE, s -> {
            if (!reachesFloor(s, admin, id)) {
                return new Result.NotFound();
            }
            Optional<Row> found = s.queryOne("SELECT id, building_id, name, level, revision FROM app.floor"
                    + " WHERE id = ? FOR UPDATE", id);
            if (found.isEmpty()) {
                return new Result.NotFound();
            }
            DeviceRooms.Floor floor = DeviceRooms.floor(found.get());
            if (floor.revision() != revision.longValue()) {
                return new Result.OldRevision();
            }
            if (used(s, "SELECT id FROM app.floor WHERE building_id = ? AND lower(name) = lower(?)",
                    floor.buildingId(), checked, id)) {
                return new Result.NameUsed();
            }
            if (floor.name().equals(checked) && floor.level() == checkedLevel) {
                return new Result.FloorDone(floor);
            }
            long after = revision + 1;
            s.update("UPDATE app.floor SET name = ?, level = ?, revision = ? WHERE id = ?", checked, checkedLevel,
                    after, id);
            TreeMap<String, String> details = new TreeMap<>();
            if (!floor.name().equals(checked)) {
                details.putAll(changed("name", floor.name(), checked));
            }
            if (floor.level() != checkedLevel) {
                details.putAll(changed("level", Integer.toString(floor.level()), Integer.toString(checkedLevel)));
            }
            record(s, admin, requestId, address, "floor.changed", "floor", id, checked, details);
            return new Result.FloorDone(new DeviceRooms.Floor(id, floor.buildingId(), checked, checkedLevel, after));
        }));
    }

    public Result deleteFloor(ConsolePrincipal admin, UUID id, String requestId, String address) {
        OrganizationId organization = organization(admin);
        storageState.refuseOrdinaryChange();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            if (!reachesFloor(s, admin, id)) {
                return new Result.NotFound();
            }
            Optional<Row> found = s.queryOne("SELECT name FROM app.floor WHERE id = ? FOR UPDATE", id);
            if (found.isEmpty()) {
                return new Result.NotFound();
            }
            long rooms = count(s, "SELECT count(*) AS n FROM app.room WHERE floor_id = ?", id);
            if (rooms > 0) {
                return new Result.NotEmpty("rooms", rooms);
            }
            if (s.update("DELETE FROM app.floor WHERE id = ?", id) != 1) {
                throw new IllegalStateException("floor delete: floor not deleted");
            }
            record(s, admin, requestId, address, "floor.deleted", "floor", id, found.get().getString("name"),
                    new TreeMap<>());
            return new Result.Deleted();
        });
    }

    /**
     * Puts a room into a building and floor of its branch, or takes it out ({@code null}). The building and floor rows
     * are locked FOR SHARE, so a parallel delete waits or the place is refused.
     */
    public Result place(ConsolePrincipal admin, UUID room, UUID building, UUID floor, Long revision, String requestId,
            String address) {
        OrganizationId organization = organization(admin);
        revision(revision);
        if (floor != null && building == null) {
            throw new InvalidInput("buildingId");
        }
        storageState.refuseOrdinaryChange();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            if (!admin.scope().reachesRoom(room)) {
                return new Result.NotFound();
            }
            Optional<DeviceRooms.Room> found = DeviceRooms.findRoomIn(s, room, true);
            if (found.isEmpty()) {
                return new Result.NotFound();
            }
            DeviceRooms.Room current = found.get();
            if (current.revision() != revision.longValue()) {
                return new Result.OldRevision();
            }
            String buildingName = null;
            if (building != null) {
                Optional<Row> b = s.queryOne("SELECT name FROM app.building WHERE id = ? AND branch_id = ? FOR SHARE",
                        building, current.branchId());
                if (b.isEmpty()) {
                    throw new InvalidInput("buildingId");
                }
                buildingName = b.get().getString("name");
            }
            String floorName = null;
            if (floor != null) {
                Optional<Row> f = s.queryOne("SELECT name FROM app.floor WHERE id = ? AND building_id = ? FOR SHARE",
                        floor, building);
                if (f.isEmpty()) {
                    throw new InvalidInput("floorId");
                }
                floorName = f.get().getString("name");
            }
            if (Objects.equals(current.buildingId(), building) && Objects.equals(current.floorId(), floor)) {
                return new Result.RoomDone(current);
            }
            long after = revision + 1;
            s.update("UPDATE app.room SET building_id = ?, floor_id = ?, revision = ? WHERE id = ?", building, floor,
                    after, room);
            TreeMap<String, String> details = new TreeMap<>();
            details.put("building_after", buildingName == null ? "" : buildingName);
            details.put("floor_after", floorName == null ? "" : floorName);
            record(s, admin, requestId, address, "room.changed", "room", room, current.name(), details);
            return new Result.RoomDone(new DeviceRooms.Room(room, current.branchId(), current.name(),
                    current.deviceCount(), after, building, floor, current.departmentId()));
        });
    }

    // ---------------------------------------------------------------- helpers

    private static Result unique(Supplier<Result> change) {
        try {
            return change.get();
        } catch (StorageException.Conflict e) {
            if ("23505".equals(e.sqlState())) {
                return new Result.NameUsed();
            }
            throw e;
        }
    }

    private static boolean used(StorageSession s, String sql, UUID parent, String name, UUID except) {
        return s.query(sql, parent, name).stream().anyMatch(r -> !r.getUuid("id").equals(except));
    }

    private static long count(StorageSession s, String sql, UUID id) {
        return s.queryOne(sql, id).map(r -> r.getLong("n")).orElse(0L);
    }

    private static int level(Integer level) {
        if (level == null || level < -10 || level > 200) {
            throw new InvalidInput("level");
        }
        return level;
    }

    private static void revision(Long revision) {
        if (revision == null || revision < 1) {
            throw new InvalidInput("revision");
        }
    }

    private static TreeMap<String, String> changed(String field, String before, String after) {
        TreeMap<String, String> details = new TreeMap<>();
        details.put(field + "_before", before);
        details.put(field + "_after", after);
        return details;
    }

    private void record(StorageSession s, ConsolePrincipal admin, String requestId, String address, String action,
            String type, UUID id, String name, TreeMap<String, String> details) {
        audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, admin.actor(), admin.actorName(),
                address, action, AuditResult.SUCCESS, type, id, name, details));
    }

    private static OrganizationId organization(ConsolePrincipal p) {
        if (p == null || p.organization() == null || !p.permissions().contains("group.manage")) {
            throw new IllegalStateException("buildings: not a user with group.manage");
        }
        return p.organization();
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    /** D-186: buildings and floors follow the reach of their branch. */
    private static boolean reachesBuilding(StorageSession s, ConsolePrincipal admin, UUID building) {
        if (admin.scope().organizationWide()) {
            return true;
        }
        return s.queryOne("SELECT branch_id FROM app.building WHERE id = ?", building)
                .map(r -> admin.scope().reachesBranch(r.getUuid("branch_id"))).orElse(false);
    }

    private static boolean reachesFloor(StorageSession s, ConsolePrincipal admin, UUID floor) {
        if (admin.scope().organizationWide()) {
            return true;
        }
        return s.queryOne("SELECT b.branch_id FROM app.floor f JOIN app.building b ON b.organization_id ="
                + " f.organization_id AND b.id = f.building_id WHERE f.id = ?", floor)
                .map(r -> admin.scope().reachesBranch(r.getUuid("branch_id"))).orElse(false);
    }

}
