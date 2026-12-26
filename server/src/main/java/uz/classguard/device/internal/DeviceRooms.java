package uz.classguard.device.internal;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.AccessScope;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageException;
import uz.classguard.platform.api.StorageSession;

/**
 * Branches and rooms (classroom track C-1, D-165; {@code docs/product/CLASSROOM_TRACK.md}). Reading needs
 * {@code device.read}, every change {@code group.manage}.
 * <ul>
 * <li>Names: 1 to 100 characters without control characters or surrounding spaces; a branch name is unique in the
 * organization, a room name in its branch, regardless of capital letters (409 {@code already_exists}).</li>
 * <li>Rename with the revision (409 {@code old_revision}). A branch with rooms cannot be deleted (409
 * {@code state_conflict}, field {@code rooms}). Deleting a room takes its devices out of every room.</li>
 * <li>Devices: {@code add} moves devices into the room (also out of another room), {@code remove} takes them out;
 * each list at most 500, none in both. A device that does not exist in the organization gives 404; adding a revoked
 * or retired device gives 409. Moving a device that is already there changes nothing. A device moved out of another
 * room changes that room too (its revision, and its own {@code room.changed} record). Parallel changes of the same
 * devices wait for each other; a parallel create or rename to the same name gives 409 {@code already_exists}.
 * Revoked and retired devices stay in their room but are not in {@code deviceCount}.</li>
 * <li>Every change locks the changed row and is stored with its audit record ({@code branch.created},
 * {@code branch.changed}, {@code branch.deleted}, {@code room.created}, {@code room.changed}, {@code room.deleted});
 * changes are ordinary (503 in the storage state).</li>
 * </ul>
 */
public class DeviceRooms {

    static final int MAX_DEVICE_CHANGE = 500;
    /** Branches and rooms of one organization are few; the list answers all of them, at most this many rooms. */
    static final int MAX_ROOMS = 2000;
    /**
     * The devices of room {@code r} that can still take part: revoked and retired devices stay in their room (the
     * history keeps it) but are not counted.
     */
    static final String DEVICE_COUNT = "(SELECT count(*) FROM app.room_device d JOIN app.device v"
            + " ON v.organization_id = d.organization_id AND v.id = d.device_id WHERE d.organization_id = r.organization_id"
            + " AND d.room_id = r.id AND v.state NOT IN ('revoked', 'retired')) AS device_count";

    /** A room; building, floor and department are {@code null} when not set (D-189, D-190). */
    public record Room(UUID id, UUID branchId, String name, long deviceCount, long revision, UUID buildingId,
            UUID floorId, UUID departmentId) {

        public Room(UUID id, UUID branchId, String name, long deviceCount, long revision) {
            this(id, branchId, name, deviceCount, revision, null, null, null);
        }
    }

    /** A floor of a building; {@code level} orders the floors (0 ground floor, negative below ground). */
    public record Floor(UUID id, UUID buildingId, String name, int level, long revision) {
    }

    /** A building of a branch with its floors by level, then name (D-189). */
    public record Building(UUID id, UUID branchId, String name, List<Floor> floors, long revision) {
    }

    public record Branch(UUID id, String name, List<Room> rooms, long revision, List<Building> buildings) {

        public Branch(UUID id, String name, List<Room> rooms, long revision) {
            this(id, name, rooms, revision, List.of());
        }
    }

    /** The columns of a room row {@code r} that {@link #room(Row)} reads. */
    static final String ROOM_COLUMNS = "r.id, r.branch_id, r.name, r.revision, r.building_id, r.floor_id,"
            + " (SELECT dr.department_id FROM app.department_room dr WHERE dr.organization_id = r.organization_id"
            + " AND dr.room_id = r.id) AS department_id, ";

    public sealed interface Result {
        record BranchDone(Branch branch) implements Result {
        }

        record RoomDone(Room room) implements Result {
        }

        record Deleted() implements Result {
        }

        record Devices(int affectedDevices, boolean changed) implements Result {
        }

        record NotFound() implements Result {
        }

        record NameUsed() implements Result {
        }

        record OldRevision() implements Result {
        }

        /** An added device is revoked or retired (409). */
        record DeviceEnded(UUID device) implements Result {
        }

        /** The branch still has rooms (409). */
        record HasRooms(int rooms) implements Result {
        }
    }

    private final uz.classguard.device.api.RoomRules roomRules;
    private final Storage storage;
    private final AuditLog audit;
    private final AuditStorageState storageState;
    private final Clock clock;

    public DeviceRooms(Storage storage, AuditLog audit, AuditStorageState storageState,
            uz.classguard.device.api.RoomRules roomRules, Clock clock) {
        this.roomRules = roomRules;
        this.storage = storage;
        this.audit = audit;
        this.storageState = storageState;
        this.clock = clock;
    }

    /** All branches by name, each with its rooms by name and their device counts. */
    public List<Branch> list(ConsolePrincipal reader) {
        OrganizationId organization = organization(reader, "device.read");
        return storage.inOrganization(organization, Access.READ_ONLY, s -> {
            Map<UUID, List<Room>> rooms = new HashMap<>();
            AccessScope reach = reader.scope();
            for (Row r : s.query("SELECT " + ROOM_COLUMNS + DEVICE_COUNT
                    + " FROM app.room r ORDER BY lower(r.name), r.id LIMIT ?", MAX_ROOMS)) {
                if (reach.reachesRoom(r.getUuid("id"))) {
                    rooms.computeIfAbsent(r.getUuid("branch_id"), k -> new ArrayList<>()).add(room(r));
                }
            }
            Map<UUID, List<Building>> buildings = buildings(s, null);
            List<Branch> branches = new ArrayList<>();
            for (Row b : s.query("SELECT id, name, revision FROM app.branch ORDER BY lower(name), id")) {
                // D-186: a limited reader sees a named branch whole, and of other branches only rooms it reaches.
                if (!reach.reachesBranch(b.getUuid("id")) && !rooms.containsKey(b.getUuid("id"))) {
                    continue;
                }
                if (!reach.reachesBranch(b.getUuid("id"))) {
                    buildings.remove(b.getUuid("id"));
                }
                branches.add(new Branch(b.getUuid("id"), b.getString("name"),
                        List.copyOf(rooms.getOrDefault(b.getUuid("id"), List.of())), b.getLong("revision"),
                        List.copyOf(buildings.getOrDefault(b.getUuid("id"), List.of()))));
            }
            return List.copyOf(branches);
        });
    }

    public Optional<Room> room(ConsolePrincipal reader, UUID id) {
        OrganizationId organization = organization(reader, "device.read");
        if (!reader.scope().reachesRoom(id)) {
            return Optional.empty();
        }
        return storage.inOrganization(organization, Access.READ_ONLY, s -> findRoom(s, id, false));
    }

    public Result createBranch(ConsolePrincipal admin, String name, String requestId, String address) {
        OrganizationId organization = organization(admin, "group.manage");
        String checked = DeviceGroups.name(name);
        storageState.refuseOrdinaryChange();
        Instant now = now();
        UUID id = UUID.randomUUID();
        return namesUnique(() -> storage.inOrganization(organization, Access.READ_WRITE, s -> {
            if (branchNameUsed(s, checked, null)) {
                return new Result.NameUsed();
            }
            s.update("INSERT INTO app.branch (organization_id, id, name, created_at, revision) VALUES (?, ?, ?, ?, 1)",
                    organization, id, checked, now);
            record(s, admin, requestId, address, "branch.created", "branch", id, checked, new TreeMap<>());
            return new Result.BranchDone(new Branch(id, checked, List.of(), 1));
        }));
    }

    public Result renameBranch(ConsolePrincipal admin, UUID id, String name, Long revision, String requestId,
            String address) {
        OrganizationId organization = organization(admin, "group.manage");
        String checked = DeviceGroups.name(name);
        revision(revision);
        if (!admin.scope().reachesBranch(id)) {
            return new Result.NotFound();
        }
        storageState.refuseOrdinaryChange();
        return namesUnique(() -> storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Optional<Row> found = s.queryOne("SELECT name, revision FROM app.branch WHERE id = ? FOR UPDATE", id);
            if (found.isEmpty()) {
                return new Result.NotFound();
            }
            if (found.get().getLong("revision") != revision.longValue()) {
                return new Result.OldRevision();
            }
            if (branchNameUsed(s, checked, id)) {
                return new Result.NameUsed();
            }
            String before = found.get().getString("name");
            long after = revision;
            if (!before.equals(checked)) {
                after = revision + 1;
                s.update("UPDATE app.branch SET name = ?, revision = ? WHERE id = ?", checked, after, id);
                record(s, admin, requestId, address, "branch.changed", "branch", id, checked, renamed(before, checked));
            }
            List<Room> rooms = new ArrayList<>();
            for (Row r : s.query("SELECT " + ROOM_COLUMNS + DEVICE_COUNT
                    + " FROM app.room r WHERE r.branch_id = ? ORDER BY lower(r.name), r.id", id)) {
                rooms.add(room(r));
            }
            return new Result.BranchDone(new Branch(id, checked, List.copyOf(rooms), after,
                    List.copyOf(buildings(s, id).getOrDefault(id, List.of()))));
        }));
    }

    public Result deleteBranch(ConsolePrincipal admin, UUID id, String requestId, String address) {
        OrganizationId organization = organization(admin, "group.manage");
        storageState.refuseOrdinaryChange();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Optional<Row> found = s.queryOne("SELECT name FROM app.branch WHERE id = ? FOR UPDATE", id);
            if (found.isEmpty()) {
                return new Result.NotFound();
            }
            long rooms = s.queryOne("SELECT count(*) AS n FROM app.room WHERE branch_id = ?", id)
                    .map(r -> r.getLong("n")).orElse(0L);
            if (rooms > 0) {
                return new Result.HasRooms((int) rooms);
            }
            roomRules.endForDeletedBranch(s, id, found.get().getString("name"), admin, requestId, address);
            // D-189: buildings without rooms go with their branch, with their floors.
            s.update("DELETE FROM app.floor WHERE building_id IN (SELECT id FROM app.building WHERE branch_id = ?)", id);
            s.update("DELETE FROM app.building WHERE branch_id = ?", id);
            if (s.update("DELETE FROM app.branch WHERE id = ?", id) != 1) {
                throw new IllegalStateException("branch delete: branch not deleted");
            }
            record(s, admin, requestId, address, "branch.deleted", "branch", id, found.get().getString("name"),
                    new TreeMap<>());
            return new Result.Deleted();
        });
    }

    public Result createRoom(ConsolePrincipal admin, UUID branch, String name, String requestId, String address) {
        OrganizationId organization = organization(admin, "group.manage");
        String checked = DeviceGroups.name(name);
        if (!admin.scope().reachesBranch(branch)) {
            return new Result.NotFound();
        }
        storageState.refuseOrdinaryChange();
        Instant now = now();
        UUID id = UUID.randomUUID();
        return namesUnique(() -> storage.inOrganization(organization, Access.READ_WRITE, s -> {
            // The branch row is locked FOR SHARE: a parallel delete of the branch waits, or this finds no branch.
            Optional<Row> found = s.queryOne("SELECT name FROM app.branch WHERE id = ? FOR SHARE", branch);
            if (found.isEmpty()) {
                return new Result.NotFound();
            }
            if (roomNameUsed(s, branch, checked, null)) {
                return new Result.NameUsed();
            }
            s.update("INSERT INTO app.room (organization_id, id, branch_id, name, created_at, revision)"
                    + " VALUES (?, ?, ?, ?, ?, 1)", organization, id, branch, checked, now);
            TreeMap<String, String> details = new TreeMap<>();
            details.put("branch", found.get().getString("name"));
            record(s, admin, requestId, address, "room.created", "room", id, checked, details);
            return new Result.RoomDone(new Room(id, branch, checked, 0, 1));
        }));
    }

    public Result renameRoom(ConsolePrincipal admin, UUID id, String name, Long revision, String requestId,
            String address) {
        OrganizationId organization = organization(admin, "group.manage");
        String checked = DeviceGroups.name(name);
        revision(revision);
        if (!admin.scope().reachesRoom(id)) {
            return new Result.NotFound();
        }
        storageState.refuseOrdinaryChange();
        return namesUnique(() -> storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Optional<Room> found = findRoom(s, id, true);
            if (found.isEmpty()) {
                return new Result.NotFound();
            }
            Room room = found.get();
            if (room.revision() != revision.longValue()) {
                return new Result.OldRevision();
            }
            if (roomNameUsed(s, room.branchId(), checked, id)) {
                return new Result.NameUsed();
            }
            if (room.name().equals(checked)) {
                return new Result.RoomDone(room);
            }
            long after = revision + 1;
            s.update("UPDATE app.room SET name = ?, revision = ? WHERE id = ?", checked, after, id);
            record(s, admin, requestId, address, "room.changed", "room", id, checked, renamed(room.name(), checked));
            return new Result.RoomDone(new Room(id, room.branchId(), checked, room.deviceCount(), after,
                    room.buildingId(), room.floorId(), room.departmentId()));
        }));
    }

    public Result deleteRoom(ConsolePrincipal admin, UUID id, String requestId, String address) {
        OrganizationId organization = organization(admin, "group.manage");
        storageState.refuseOrdinaryChange();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Optional<Room> found = findRoom(s, id, true);
            // D-186: deleting a room needs its whole branch; a user with only the room may not delete it.
            if (found.isEmpty() || !admin.scope().reachesBranch(found.get().branchId())) {
                return new Result.NotFound();
            }
            int devices = s.update("DELETE FROM app.room_device WHERE room_id = ?", id);
            Optional<String> siteRules = roomRules.endForDeletedRoom(s, id, found.get().name(), admin, requestId,
                    address);
            // The timetable goes with the room (ON DELETE CASCADE); the record names its lessons.
            List<String> lessons = roomRules.lessonsOfDeletedRoom(s, id);
            if (s.update("DELETE FROM app.room WHERE id = ?", id) != 1) {
                throw new IllegalStateException("room delete: room not deleted");
            }
            TreeMap<String, String> details = new TreeMap<>();
            details.put("devices_removed", Integer.toString(devices));
            siteRules.ifPresent(name -> details.put("site_rules_ended", name.length() > 500 ? name.substring(0, 500) : name));
            if (!lessons.isEmpty()) {
                String all = String.join(", ", lessons);
                details.put("lessons_ended", Integer.toString(lessons.size()));
                details.put("lessons", all.length() > 500 ? all.substring(0, 497) + "..." : all);
            }
            record(s, admin, requestId, address, "room.deleted", "room", id, found.get().name(), details);
            return new Result.Deleted();
        });
    }

    public Result devices(ConsolePrincipal admin, UUID id, List<UUID> add, List<UUID> remove, String requestId,
            String address) {
        OrganizationId organization = organization(admin, "group.manage");
        Set<UUID> adding = distinct(add, "add");
        Set<UUID> removing = distinct(remove, "remove");
        if (!Collections.disjoint(adding, removing)) {
            throw new InvalidInput("remove");
        }
        if (adding.isEmpty() && removing.isEmpty()) {
            throw new InvalidInput("add");
        }
        if (!admin.scope().reachesRoom(id)) {
            return new Result.NotFound();
        }
        storageState.refuseOrdinaryChange();
        Instant now = now();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            // D-186: a limited admin moves only devices it reaches (a device in no room needs the whole organization).
            for (UUID device : adding) {
                if (!DeviceScope.reaches(s, admin, device)) {
                    return new Result.NotFound();
                }
            }
            for (UUID device : removing) {
                if (!DeviceScope.reaches(s, admin, device)) {
                    return new Result.NotFound();
                }
            }
            return changeDevices(s, admin, organization, id, adding, removing, now, requestId, address);
        });
    }

    /**
     * The change of {@link #devices} in one transaction. Lock order: the devices in the order of their identity, then
     * the rooms (the target and every room a device leaves) in theirs, then the devices' room rows. A parallel change
     * of the same devices waits for the device locks and then sees the rooms as they are; changes of other devices
     * lock shared rooms in one order; a room is deleted only under its own lock. No deadlock and no retry.
     */
    private Result changeDevices(StorageSession s, ConsolePrincipal admin, OrganizationId organization, UUID id,
            Set<UUID> adding, Set<UUID> removing, Instant now, String requestId, String address) {
        Set<UUID> all = new LinkedHashSet<>(adding);
        all.addAll(removing);
        Map<UUID, String> states = new HashMap<>();
        for (Row r : s.query("SELECT id, state FROM app.device WHERE id IN (" + placeholders(all.size())
                + ") ORDER BY id FOR UPDATE", all.toArray())) {
            states.put(r.getUuid("id"), r.getString("state"));
        }
        Set<UUID> involved = new LinkedHashSet<>();
        involved.add(id);
        for (Row r : s.query("SELECT room_id FROM app.room_device WHERE device_id IN (" + placeholders(all.size())
                + ")", all.toArray())) {
            involved.add(r.getUuid("room_id"));
        }
        Map<UUID, String> locked = new LinkedHashMap<>();
        for (Row r : s.query("SELECT id, name FROM app.room WHERE id IN (" + placeholders(involved.size())
                + ") ORDER BY id FOR UPDATE", involved.toArray())) {
            locked.put(r.getUuid("id"), r.getString("name"));
        }
        if (!locked.containsKey(id)) {
            return new Result.NotFound();
        }
        for (UUID device : all) {
            if (!states.containsKey(device)) {
                return new Result.NotFound();
            }
        }
        for (UUID device : adding) {
            String state = states.get(device);
            if (state.equals("revoked") || state.equals("retired")) {
                return new Result.DeviceEnded(device);
            }
        }
        Map<UUID, UUID> current = new LinkedHashMap<>();
        for (Row r : s.query("SELECT device_id, room_id FROM app.room_device WHERE device_id IN ("
                + placeholders(all.size()) + ") FOR UPDATE", all.toArray())) {
            UUID room = r.getUuid("room_id");
            if (!locked.containsKey(room)) {
                // Only a change holding these device locks can put a device into another room.
                throw new IllegalStateException("rooms: a locked device entered a room that is not locked");
            }
            current.put(r.getUuid("device_id"), room);
        }
        int moved = 0;
        int added = 0;
        int removed = 0;
        Map<UUID, Integer> left = new TreeMap<>();
        for (UUID device : adding) {
            UUID before = current.get(device);
            if (before == null) {
                s.update("INSERT INTO app.room_device (organization_id, device_id, room_id, added_at)"
                        + " VALUES (?, ?, ?, ?)", organization, device, id, now);
                added++;
            } else if (!before.equals(id)) {
                s.update("UPDATE app.room_device SET room_id = ?, added_at = ? WHERE device_id = ?", id, now,
                        device);
                left.merge(before, 1, Integer::sum);
                moved++;
            }
        }
        for (UUID device : removing) {
            if (id.equals(current.get(device))) {
                s.update("DELETE FROM app.room_device WHERE device_id = ?", device);
                removed++;
            }
        }
        int affected = added + moved + removed;
        if (affected == 0) {
            return new Result.Devices(0, false);
        }
        s.update("UPDATE app.room SET revision = revision + 1 WHERE id = ?", id);
        TreeMap<String, String> details = new TreeMap<>();
        details.put("added", Integer.toString(added));
        details.put("moved_from_other_room", Integer.toString(moved));
        details.put("removed", Integer.toString(removed));
        record(s, admin, requestId, address, "room.changed", "room", id, locked.get(id), details);
        // A room that devices left has changed as well: its revision and its own record name the move.
        for (Map.Entry<UUID, Integer> source : left.entrySet()) {
            s.update("UPDATE app.room SET revision = revision + 1 WHERE id = ?", source.getKey());
            TreeMap<String, String> out = new TreeMap<>();
            out.put("moved_to_other_room", Integer.toString(source.getValue()));
            out.put("to_room_id", id.toString());
            record(s, admin, requestId, address, "room.changed", "room", source.getKey(), locked.get(source.getKey()),
                    out);
        }
        return new Result.Devices(affected, true);
    }

    /** A parallel change took the same name first: the unique index answers 23505, the change is "already exists". */
    private static Result namesUnique(java.util.function.Supplier<Result> change) {
        try {
            return change.get();
        } catch (StorageException.Conflict e) {
            if ("23505".equals(e.sqlState())) {
                return new Result.NameUsed();
            }
            throw e;
        }
    }

    // ---------------------------------------------------------------- helpers

    private static Optional<Room> findRoom(StorageSession s, UUID id, boolean lock) {
        return s.queryOne("SELECT " + ROOM_COLUMNS + DEVICE_COUNT
                + " FROM app.room r WHERE r.id = ?" + (lock ? " FOR UPDATE OF r" : ""), id).map(DeviceRooms::room);
    }

    static Optional<Room> findRoomIn(StorageSession s, UUID id, boolean lock) {
        return findRoom(s, id, lock);
    }

    static Room room(Row r) {
        return new Room(r.getUuid("id"), r.getUuid("branch_id"), r.getString("name"), r.getLong("device_count"),
                r.getLong("revision"), r.getUuid("building_id"), r.getUuid("floor_id"), r.getUuid("department_id"));
    }

    /** Buildings with their floors, by branch; of one branch, or of all when {@code branch} is {@code null}. */
    static Map<UUID, List<Building>> buildings(StorageSession s, UUID branch) {
        Map<UUID, List<Floor>> floors = new HashMap<>();
        for (Row f : s.query("SELECT f.id, f.building_id, f.name, f.level, f.revision FROM app.floor f"
                + (branch == null ? "" : " JOIN app.building b ON b.organization_id = f.organization_id"
                        + " AND b.id = f.building_id WHERE b.branch_id = ?")
                + " ORDER BY f.level, lower(f.name), f.id", branch == null ? new Object[0] : new Object[] {branch})) {
            floors.computeIfAbsent(f.getUuid("building_id"), k -> new ArrayList<>()).add(floor(f));
        }
        Map<UUID, List<Building>> result = new HashMap<>();
        for (Row b : s.query("SELECT id, branch_id, name, revision FROM app.building"
                + (branch == null ? "" : " WHERE branch_id = ?") + " ORDER BY lower(name), id",
                branch == null ? new Object[0] : new Object[] {branch})) {
            result.computeIfAbsent(b.getUuid("branch_id"), k -> new ArrayList<>()).add(new Building(b.getUuid("id"),
                    b.getUuid("branch_id"), b.getString("name"),
                    List.copyOf(floors.getOrDefault(b.getUuid("id"), List.of())), b.getLong("revision")));
        }
        return result;
    }

    static Floor floor(Row f) {
        return new Floor(f.getUuid("id"), f.getUuid("building_id"), f.getString("name"), f.getInteger("level"),
                f.getLong("revision"));
    }

    private static boolean branchNameUsed(StorageSession s, String name, UUID except) {
        return s.query("SELECT id FROM app.branch WHERE lower(name) = lower(?)", name).stream()
                .anyMatch(r -> !r.getUuid("id").equals(except));
    }

    private static boolean roomNameUsed(StorageSession s, UUID branch, String name, UUID except) {
        return s.query("SELECT id FROM app.room WHERE branch_id = ? AND lower(name) = lower(?)", branch, name)
                .stream().anyMatch(r -> !r.getUuid("id").equals(except));
    }

    private static void revision(Long revision) {
        if (revision == null || revision < 1) {
            throw new InvalidInput("revision");
        }
    }

    private static TreeMap<String, String> renamed(String before, String after) {
        TreeMap<String, String> details = new TreeMap<>();
        details.put("name_before", before);
        details.put("name_after", after);
        return details;
    }

    private static Set<UUID> distinct(List<UUID> values, String field) {
        if (values == null) {
            return Set.of();
        }
        if (values.size() > MAX_DEVICE_CHANGE) {
            throw new InvalidInput(field);
        }
        for (UUID value : values) {
            if (value == null) {
                throw new InvalidInput(field);
            }
        }
        return new LinkedHashSet<>(values);
    }

    private static String placeholders(int n) {
        return String.join(", ", Collections.nCopies(n, "?"));
    }

    private void record(StorageSession s, ConsolePrincipal admin, String requestId, String address, String action,
            String type, UUID id, String name, TreeMap<String, String> details) {
        audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, admin.actor(), admin.actorName(),
                address, action, AuditResult.SUCCESS, type, id, name, details));
    }

    private static OrganizationId organization(ConsolePrincipal p, String permission) {
        if (p == null || p.organization() == null || !p.permissions().contains(permission)) {
            throw new IllegalStateException("rooms: not a user with " + permission);
        }
        return p.organization();
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
