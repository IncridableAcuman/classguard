package uz.classguard.device.internal;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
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
 * Departments (map item 3.10, D-190): a dimension of its own, not a location. A department has rooms (of any branch)
 * and users; a room and a user are in at most one department, and adding moves them from another one. A department
 * gives no access by itself.
 * <ul>
 * <li>Reading needs {@code device.read}; the members (user names and addresses) are answered only to a user with
 * {@code user.manage}. Creating, changing, deleting and the rooms need {@code group.manage}; the members need
 * {@code user.manage}.</li>
 * <li>Name 1 to 100 characters, unique regardless of capital letters (409 {@code already_exists}); description at most
 * 500 characters, line breaks allowed. Change with the revision (409 {@code old_revision}). Deleting a department
 * frees its rooms and users.</li>
 * <li>Rooms and members: {@code add} and {@code remove}, each at most 500, none in both; an unknown room or user, or a
 * disabled user being added, gives 404 or 409.</li>
 * <li>Every change is stored with its audit record ({@code department.created}, {@code department.changed},
 * {@code department.deleted}).</li>
 * </ul>
 */
public class DeviceDepartments {

    static final int MAX_CHANGE = 500;
    static final int MAX_DEPARTMENTS = 500;

    public record Department(UUID id, String name, String description, long roomCount, long memberCount,
            long revision) {
    }

    public record RoomRef(UUID id, String name, UUID branchId, String branchName) {
    }

    public record Member(UUID id, String name, String email) {
    }

    /** A department with its rooms and, for a reader with {@code user.manage}, its members (else {@code null}). */
    public record Details(Department department, List<RoomRef> rooms, List<Member> members) {
    }

    public sealed interface Result {
        record Done(Department department) implements Result {
        }

        record Deleted() implements Result {
        }

        record Changed(int affected, boolean changed) implements Result {
        }

        record NotFound() implements Result {
        }

        record NameUsed() implements Result {
        }

        record OldRevision() implements Result {
        }

        /** A user being added is not active (409). */
        record UserNotActive(UUID user) implements Result {
        }
    }

    private static final String COUNTS = "(SELECT count(*) FROM app.department_room x WHERE x.organization_id ="
            + " d.organization_id AND x.department_id = d.id) AS room_count, (SELECT count(*) FROM app.department_member"
            + " m WHERE m.organization_id = d.organization_id AND m.department_id = d.id) AS member_count";

    private final Storage storage;
    private final AuditLog audit;
    private final AuditStorageState storageState;
    private final Clock clock;

    public DeviceDepartments(Storage storage, AuditLog audit, AuditStorageState storageState, Clock clock) {
        this.storage = storage;
        this.audit = audit;
        this.storageState = storageState;
        this.clock = clock;
    }

    public List<Department> list(ConsolePrincipal reader) {
        OrganizationId organization = organization(reader, "device.read");
        return storage.inOrganization(organization, Access.READ_ONLY, s -> s.query("SELECT d.id, d.name,"
                + " d.description, d.revision, " + COUNTS + " FROM app.department d ORDER BY lower(d.name), d.id LIMIT ?",
                MAX_DEPARTMENTS).stream().map(DeviceDepartments::department).toList());
    }

    public Optional<Details> details(ConsolePrincipal reader, UUID id) {
        OrganizationId organization = organization(reader, "device.read");
        boolean members = reader.permissions().contains("user.manage");
        return storage.inOrganization(organization, Access.READ_ONLY, s -> {
            Optional<Department> found = find(s, id, false);
            if (found.isEmpty()) {
                return Optional.empty();
            }
            List<RoomRef> rooms = s.query("SELECT r.id, r.name, b.id AS branch_id, b.name AS branch_name"
                    + " FROM app.department_room x JOIN app.room r ON r.organization_id = x.organization_id"
                    + " AND r.id = x.room_id JOIN app.branch b ON b.organization_id = r.organization_id"
                    + " AND b.id = r.branch_id WHERE x.department_id = ? ORDER BY lower(b.name), lower(r.name), r.id",
                    id).stream().map(r -> new RoomRef(r.getUuid("id"), r.getString("name"), r.getUuid("branch_id"),
                            r.getString("branch_name"))).toList();
            List<Member> people = members ? s.query("SELECT u.id, u.name, u.email FROM app.department_member m"
                    + " JOIN app.user_account u ON u.organization_id = m.organization_id AND u.id = m.user_id"
                    + " WHERE m.department_id = ? ORDER BY lower(u.name), u.id", id).stream()
                    .map(r -> new Member(r.getUuid("id"), r.getString("name"), r.getString("email"))).toList() : null;
            return Optional.of(new Details(found.get(), rooms, people));
        });
    }

    public Result create(ConsolePrincipal admin, String name, String description, String requestId, String address) {
        OrganizationId organization = organization(admin, "group.manage");
        String checkedName = DeviceGroups.name(name);
        String checkedDescription = description(description);
        storageState.refuseOrdinaryChange();
        Instant now = now();
        UUID id = UUID.randomUUID();
        return unique(() -> storage.inOrganization(organization, Access.READ_WRITE, s -> {
            if (nameUsed(s, checkedName, null)) {
                return new Result.NameUsed();
            }
            s.update("INSERT INTO app.department (organization_id, id, name, description, created_at, revision)"
                    + " VALUES (?, ?, ?, ?, ?, 1)", organization, id, checkedName, checkedDescription, now);
            record(s, admin, requestId, address, "department.created", id, checkedName, new TreeMap<>());
            return new Result.Done(new Department(id, checkedName, checkedDescription, 0, 0, 1));
        }));
    }

    public Result change(ConsolePrincipal admin, UUID id, String name, String description, Long revision,
            String requestId, String address) {
        OrganizationId organization = organization(admin, "group.manage");
        String checkedName = DeviceGroups.name(name);
        String checkedDescription = description(description);
        if (revision == null || revision < 1) {
            throw new InvalidInput("revision");
        }
        storageState.refuseOrdinaryChange();
        return unique(() -> storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Optional<Department> found = find(s, id, true);
            if (found.isEmpty()) {
                return new Result.NotFound();
            }
            Department d = found.get();
            if (d.revision() != revision.longValue()) {
                return new Result.OldRevision();
            }
            if (nameUsed(s, checkedName, id)) {
                return new Result.NameUsed();
            }
            if (d.name().equals(checkedName) && d.description().equals(checkedDescription)) {
                return new Result.Done(d);
            }
            long after = revision + 1;
            s.update("UPDATE app.department SET name = ?, description = ?, revision = ? WHERE id = ?", checkedName,
                    checkedDescription, after, id);
            TreeMap<String, String> details = new TreeMap<>();
            if (!d.name().equals(checkedName)) {
                details.put("name_before", d.name());
                details.put("name_after", checkedName);
            }
            if (!d.description().equals(checkedDescription)) {
                details.put("description_changed", "true");
            }
            record(s, admin, requestId, address, "department.changed", id, checkedName, details);
            return new Result.Done(new Department(id, checkedName, checkedDescription, d.roomCount(), d.memberCount(),
                    after));
        }));
    }

    public Result delete(ConsolePrincipal admin, UUID id, String requestId, String address) {
        OrganizationId organization = organization(admin, "group.manage");
        storageState.refuseOrdinaryChange();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Optional<Department> found = find(s, id, true);
            if (found.isEmpty()) {
                return new Result.NotFound();
            }
            if (s.update("DELETE FROM app.department WHERE id = ?", id) != 1) {
                throw new IllegalStateException("department delete: not deleted");
            }
            TreeMap<String, String> details = new TreeMap<>();
            details.put("rooms_freed", Long.toString(found.get().roomCount()));
            details.put("members_freed", Long.toString(found.get().memberCount()));
            record(s, admin, requestId, address, "department.deleted", id, found.get().name(), details);
            return new Result.Deleted();
        });
    }

    public Result rooms(ConsolePrincipal admin, UUID id, List<UUID> add, List<UUID> remove, String requestId,
            String address) {
        OrganizationId organization = organization(admin, "group.manage");
        return members(organization, admin, id, add, remove, requestId, address, "room");
    }

    public Result members(ConsolePrincipal admin, UUID id, List<UUID> add, List<UUID> remove, String requestId,
            String address) {
        OrganizationId organization = organization(admin, "user.manage");
        return members(organization, admin, id, add, remove, requestId, address, "user");
    }

    /** Rooms ({@code kind} room) or users ({@code kind} user) into or out of a department, in one transaction. */
    private Result members(OrganizationId organization, ConsolePrincipal admin, UUID id, List<UUID> add,
            List<UUID> remove, String requestId, String address, String kind) {
        Set<UUID> adding = distinct(add, "add");
        Set<UUID> removing = distinct(remove, "remove");
        if (!Collections.disjoint(adding, removing)) {
            throw new InvalidInput("remove");
        }
        if (adding.isEmpty() && removing.isEmpty()) {
            throw new InvalidInput("add");
        }
        storageState.refuseOrdinaryChange();
        boolean rooms = kind.equals("room");
        String table = rooms ? "app.department_room" : "app.department_member";
        String column = rooms ? "room_id" : "user_id";
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Optional<Department> found = find(s, id, true);
            if (found.isEmpty()) {
                return new Result.NotFound();
            }
            Set<UUID> all = new LinkedHashSet<>(adding);
            all.addAll(removing);
            Map<UUID, String> states = new HashMap<>();
            String source = rooms ? "SELECT id, 'active' AS state FROM app.room" : "SELECT id, state FROM app.user_account";
            for (Row r : s.query(source + " WHERE id IN (" + placeholders(all.size()) + ") ORDER BY id FOR SHARE",
                    all.toArray())) {
                states.put(r.getUuid("id"), r.getString("state"));
            }
            for (UUID member : all) {
                if (!states.containsKey(member)) {
                    return new Result.NotFound();
                }
            }
            if (!rooms) {
                for (UUID member : adding) {
                    if (!"active".equals(states.get(member))) {
                        return new Result.UserNotActive(member);
                    }
                }
            }
            Map<UUID, UUID> current = new HashMap<>();
            for (Row r : s.query("SELECT " + column + " AS member, department_id FROM " + table + " WHERE " + column
                    + " IN (" + placeholders(all.size()) + ") FOR UPDATE", all.toArray())) {
                current.put(r.getUuid("member"), r.getUuid("department_id"));
            }
            int added = 0;
            int moved = 0;
            int removed = 0;
            for (UUID member : adding) {
                UUID before = current.get(member);
                if (before == null) {
                    s.update("INSERT INTO " + table + " (organization_id, " + column + ", department_id) VALUES (?, ?, ?)",
                            organization, member, id);
                    added++;
                } else if (!before.equals(id)) {
                    s.update("UPDATE " + table + " SET department_id = ? WHERE " + column + " = ?", id, member);
                    moved++;
                }
            }
            for (UUID member : removing) {
                if (id.equals(current.get(member))) {
                    s.update("DELETE FROM " + table + " WHERE " + column + " = ?", member);
                    removed++;
                }
            }
            int affected = added + moved + removed;
            if (affected == 0) {
                return new Result.Changed(0, false);
            }
            s.update("UPDATE app.department SET revision = revision + 1 WHERE id = ?", id);
            TreeMap<String, String> details = new TreeMap<>();
            details.put(kind + "s_added", Integer.toString(added));
            details.put(kind + "s_moved_from_other_department", Integer.toString(moved));
            details.put(kind + "s_removed", Integer.toString(removed));
            record(s, admin, requestId, address, "department.changed", id, found.get().name(), details);
            return new Result.Changed(affected, true);
        });
    }

    // ---------------------------------------------------------------- helpers

    private static Optional<Department> find(StorageSession s, UUID id, boolean lock) {
        return s.queryOne("SELECT d.id, d.name, d.description, d.revision, " + COUNTS
                + " FROM app.department d WHERE d.id = ?" + (lock ? " FOR UPDATE OF d" : ""), id)
                .map(DeviceDepartments::department);
    }

    private static Department department(Row r) {
        return new Department(r.getUuid("id"), r.getString("name"), r.getString("description"),
                r.getLong("room_count"), r.getLong("member_count"), r.getLong("revision"));
    }

    private static boolean nameUsed(StorageSession s, String name, UUID except) {
        return s.query("SELECT id FROM app.department WHERE lower(name) = lower(?)", name).stream()
                .anyMatch(r -> !r.getUuid("id").equals(except));
    }

    static String description(String value) {
        if (value == null) {
            return "";
        }
        if (value.length() > 500 || !value.equals(value.strip())) {
            throw new InvalidInput("description");
        }
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if ((c < 0x20 && c != '\n' && c != '\t') || c == 0x7f) {
                throw new InvalidInput("description");
            }
        }
        return value;
    }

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

    private static Set<UUID> distinct(List<UUID> values, String field) {
        if (values == null) {
            return Set.of();
        }
        if (values.size() > MAX_CHANGE) {
            throw new InvalidInput(field);
        }
        List<UUID> copy = new ArrayList<>();
        for (UUID value : values) {
            if (value == null) {
                throw new InvalidInput(field);
            }
            copy.add(value);
        }
        return new LinkedHashSet<>(copy);
    }

    private static String placeholders(int n) {
        return String.join(", ", Collections.nCopies(n, "?"));
    }

    private void record(StorageSession s, ConsolePrincipal admin, String requestId, String address, String action,
            UUID id, String name, TreeMap<String, String> details) {
        audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, admin.actor(), admin.actorName(),
                address, action, AuditResult.SUCCESS, "department", id, name, details));
    }

    private static OrganizationId organization(ConsolePrincipal p, String permission) {
        if (p == null || p.organization() == null || !p.permissions().contains(permission)) {
            throw new IllegalStateException("departments: not a user with " + permission);
        }
        return p.organization();
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
