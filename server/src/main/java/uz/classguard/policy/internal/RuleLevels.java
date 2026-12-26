package uz.classguard.policy.internal;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.device.api.GroupReach;
import uz.classguard.device.api.RoomReach;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageException;
import uz.classguard.platform.api.StorageSession;

/**
 * Website rule sets on every level (map section 7, D-193 to D-196): the organization, a branch, a room (C-2, in
 * {@link SiteRules}), a static group with a priority, and a single device as an exception.
 * <p>
 * <b>Which set a device follows</b> (D-193, D-195): the nearest level wins, in this order: the device's own
 * exception, the group with the highest priority among the device's groups, its room, its room's branch, the
 * organization. A device exception wins also during lessons; otherwise a lesson of the room (C-3) wins while it runs.
 * Group priorities are unique in the organization (D-194), so two groups of one device never tie; a second group with
 * a priority in use is refused (409 {@code priority_taken}).
 * <p>
 * Reading needs {@code policy.read}, every change {@code policy.manage}. The organization and group levels need the
 * whole organization (D-186; their routes answer 403 {@code scope_insufficient} to a limited user); a branch needs
 * the branch in the user's scope, a device a room in the scope. Only a published set that is not archived can be
 * assigned. Every change locks the set row ({@code FOR SHARE}, so an archive waits) and the assignment row, and
 * writes {@code siterules.assignment_changed} on the set it starts and on the set it ends, in the same transaction.
 */
public class RuleLevels {

    /** The levels, nearest first. */
    public enum Level {
        DEVICE, GROUP, ROOM, BRANCH, ORGANIZATION;

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static Optional<Level> of(String key) {
            for (Level l : values()) {
                if (l.key().equals(key)) {
                    return Optional.of(l);
                }
            }
            return Optional.empty();
        }
    }

    public static final int MIN_PRIORITY = 1;
    public static final int MAX_PRIORITY = 100;

    /** A published rule set and its current version. */
    public record SetRef(UUID id, String name, int version) {

        String key() {
            return id + "/" + version;
        }
    }

    /** One assignment: the level, its target (null for the organization), the set and a group's priority. */
    public record Assignment(Level level, UUID target, String targetName, SetRef set, Integer priority) {
    }

    /** One step of the explanation of a device's rules: an assignment that reaches it and whether it wins. */
    public record Step(Assignment assignment, boolean wins, String reason) {
    }

    /** What reaches a device, nearest first; {@code winner} is null when no level has a set. */
    public record Resolution(Assignment winner, List<Step> steps, boolean lessonsApply) {
    }

    /** The levels as the console shows them. */
    public record Levels(Assignment organization, List<Assignment> branches, List<Assignment> groups,
            List<Assignment> devices) {
    }

    public sealed interface Result {
        record Done(Assignment assignment) implements Result {
        }

        record Removed() implements Result {
        }

        record Unchanged() implements Result {
        }

        record NotFound() implements Result {
        }

        /** {@code archived} or {@code not_published}. */
        record StateConflict(String reason) implements Result {
        }

        /** Another group already has this priority. */
        record PriorityTaken(String group) implements Result {
        }
    }

    private final Storage storage;
    private final AuditLog audit;
    private final AuditStorageState storageState;
    private final RoomReach rooms;
    private final GroupReach groups;
    private final Clock clock;

    public RuleLevels(Storage storage, AuditLog audit, AuditStorageState storageState, RoomReach rooms,
            GroupReach groups, Clock clock) {
        this.storage = storage;
        this.audit = audit;
        this.storageState = storageState;
        this.rooms = rooms;
        this.groups = groups;
        this.clock = clock;
    }

    // ---------------------------------------------------------------- reading

    /** Every assignment outside rooms that the reader reaches (rooms are on the rule set pages). */
    public Levels list(ConsolePrincipal reader) {
        OrganizationId organization = organization(reader, "policy.read");
        return storage.inOrganization(organization, Access.READ_ONLY, s -> {
            Snapshot snap = Snapshot.load(s, groups);
            boolean whole = reader.scope().organizationWide();
            List<Assignment> branchList = new ArrayList<>();
            for (Map.Entry<UUID, String> b : rooms.branches(s).entrySet()) {
                if (!reader.scope().reachesBranch(b.getKey())) {
                    continue;
                }
                SetRef set = snap.branch.get(b.getKey());
                branchList.add(new Assignment(Level.BRANCH, b.getKey(), b.getValue(), set, null));
            }
            List<Assignment> groupList = new ArrayList<>();
            if (whole) {
                Map<UUID, String> names = groups.names(s, snap.group.keySet());
                for (Map.Entry<UUID, GroupSet> g : snap.group.entrySet()) {
                    groupList.add(new Assignment(Level.GROUP, g.getKey(), names.get(g.getKey()), g.getValue().set(),
                            g.getValue().priority()));
                }
                groupList.sort(Comparator.comparing(Assignment::priority).reversed());
            }
            List<Assignment> deviceList = new ArrayList<>();
            for (Map.Entry<UUID, SetRef> d : snap.device.entrySet()) {
                Optional<RoomReach.Placement> p = rooms.placement(s, d.getKey());
                if (p.isEmpty() || !reaches(reader, p.get())) {
                    continue;
                }
                deviceList.add(new Assignment(Level.DEVICE, d.getKey(), p.get().deviceName(), d.getValue(), null));
            }
            deviceList.sort(Comparator.comparing((Assignment a) -> a.targetName().toLowerCase(Locale.ROOT))
                    .thenComparing(Assignment::target));
            Assignment org = snap.organization() == null ? null
                    : new Assignment(Level.ORGANIZATION, null, "organization", snap.organization(), null);
            return new Levels(org, List.copyOf(branchList), List.copyOf(groupList),
                    List.copyOf(deviceList));
        });
    }

    /** Where a rule set is used outside rooms (rooms are in its details), as far as the reader reaches. */
    public List<Assignment> usages(ConsolePrincipal reader, UUID set) {
        Levels all = list(reader);
        List<Assignment> found = new ArrayList<>();
        if (all.organization() != null && all.organization().set().id().equals(set)) {
            found.add(all.organization());
        }
        for (List<Assignment> level : List.of(all.branches(), all.groups(), all.devices())) {
            level.stream().filter(a -> a.set() != null && a.set().id().equals(set)).forEach(found::add);
        }
        return List.copyOf(found);
    }

    // ---------------------------------------------------------------- changing

    /**
     * Sets (or with {@code set} null, ends) the rule set of one target. {@code target} is null for the organization;
     * {@code priority} is required for a group and refused elsewhere.
     */
    public Result assign(ConsolePrincipal admin, Level level, UUID target, UUID set, Integer priority,
            String requestId, String address) {
        OrganizationId organization = organization(admin, "policy.manage");
        if (level == Level.ROOM) {
            throw new IllegalArgumentException("rooms are assigned on the rule set (SiteRules.assign)");
        }
        if ((level == Level.ORGANIZATION) != (target == null)) {
            throw new IllegalArgumentException("target");
        }
        if (level == Level.GROUP && set != null) {
            if (priority == null || priority < MIN_PRIORITY || priority > MAX_PRIORITY) {
                throw new PolicyInvalid("priority");
            }
        } else if (priority != null) {
            throw new PolicyInvalid("priority");
        }
        boolean whole = admin.scope().organizationWide();
        if ((level == Level.ORGANIZATION || level == Level.GROUP) && !whole) {
            throw new IllegalStateException("rule levels: the " + level.key() + " level needs the whole organization");
        }
        if (level == Level.BRANCH && !admin.scope().reachesBranch(target)) {
            return new Result.NotFound();
        }
        storageState.refuseOrdinaryChange();
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        try {
            return storage.inOrganization(organization, Access.READ_WRITE,
                    s -> assignIn(s, admin, organization, level, target, set, priority, now, requestId, address));
        } catch (StorageException.Conflict e) {
            // Two groups given the same priority at the same moment: the unique key refuses the second.
            if ("23505".equals(e.sqlState()) && level == Level.GROUP) {
                return new Result.PriorityTaken(null);
            }
            throw e;
        }
    }

    private Result assignIn(StorageSession s, ConsolePrincipal admin, OrganizationId organization, Level level,
            UUID target, UUID set, Integer priority, Instant now, String requestId, String address) {
        String targetName;
        switch (level) {
            case ORGANIZATION -> targetName = "organization";
            case BRANCH -> {
                Optional<String> name = rooms.lockBranch(s, target);
                if (name.isEmpty()) {
                    return new Result.NotFound();
                }
                targetName = name.get();
            }
            case GROUP -> {
                Map<UUID, String> found = groups.lockExisting(s, List.of(target));
                if (found.isEmpty()) {
                    return new Result.NotFound();
                }
                targetName = found.get(target);
            }
            case DEVICE -> {
                Optional<RoomReach.Placement> p = rooms.placement(s, target);
                if (p.isEmpty() || !reaches(admin, p.get())) {
                    return new Result.NotFound();
                }
                targetName = p.get().deviceName();
            }
            default -> throw new IllegalStateException();
        }
        SetRef next = null;
        if (set != null) {
            Optional<Row> found = s.queryOne("SELECT name, current_version, archived_at FROM app.site_rule_set"
                    + " WHERE id = ? FOR SHARE", set);
            if (found.isEmpty()) {
                return new Result.NotFound();
            }
            if (found.get().getInstant("archived_at") != null) {
                return new Result.StateConflict("archived");
            }
            if (found.get().getInteger("current_version") == null) {
                return new Result.StateConflict("not_published");
            }
            next = new SetRef(set, found.get().getString("name"), found.get().getInteger("current_version"));
        }
        Table table = Table.of(level);
        Optional<Row> current = s.queryOne("SELECT x.rule_set_id, s.name" + (level == Level.GROUP ? ", x.priority" : "")
                + " FROM app." + table.name + " x JOIN app.site_rule_set s ON s.organization_id = x.organization_id"
                + " AND s.id = x.rule_set_id" + table.where("x") + " FOR UPDATE OF x", table.args(target));
        UUID before = current.map(r -> r.getUuid("rule_set_id")).orElse(null);
        String beforeName = current.map(r -> r.getString("name")).orElse(null);
        Integer beforePriority = level == Level.GROUP ? current.map(r -> r.getInteger("priority")).orElse(null) : null;
        if (next == null && before == null) {
            return new Result.Unchanged();
        }
        if (next != null && next.id().equals(before) && java.util.Objects.equals(priority, beforePriority)) {
            return new Result.Unchanged();
        }
        if (level == Level.GROUP && next != null) {
            Optional<Row> taken = s.queryOne("SELECT group_id FROM app.group_site_rules WHERE priority = ?"
                    + " AND group_id <> ?", priority, target);
            if (taken.isPresent()) {
                UUID other = taken.get().getUuid("group_id");
                return new Result.PriorityTaken(groups.names(s, List.of(other)).get(other));
            }
        }
        if (next == null) {
            s.update("DELETE FROM app." + table.name + table.where(null), table.args(target));
        } else if (before == null) {
            insert(s, organization, level, target, next.id(), priority, now);
        } else {
            if (level == Level.GROUP) {
                s.update("UPDATE app.group_site_rules SET rule_set_id = ?, priority = ?, assigned_at = ?"
                        + " WHERE group_id = ?", next.id(), priority, now, target);
            } else {
                List<Object> args = new ArrayList<>(List.of(next.id(), now));
                args.addAll(List.of(table.args(target)));
                s.update("UPDATE app." + table.name + " SET rule_set_id = ?, assigned_at = ?" + table.where(null),
                        args.toArray());
            }
        }
        // Records: on the set that starts (or changes priority), and on the set that ends when it is another one.
        if (next != null) {
            TreeMap<String, String> details = details(level, targetName);
            if (priority != null) {
                details.put("priority", Integer.toString(priority));
                if (beforePriority != null && !priority.equals(beforePriority) && next.id().equals(before)) {
                    details.put("priority_before", Integer.toString(beforePriority));
                }
            }
            details.put("change", next.id().equals(before) ? "priority_changed" : "assigned");
            if (before != null && !next.id().equals(before)) {
                details.put("replaced", beforeName);
            }
            touch(s, next.id());
            record(s, admin, requestId, address, next.id(), next.name(), details);
        }
        if (before != null && (next == null || !next.id().equals(before))) {
            TreeMap<String, String> details = details(level, targetName);
            details.put("change", "ended");
            if (next != null) {
                details.put("moved_to", next.name());
            }
            touch(s, before);
            record(s, admin, requestId, address, before, beforeName, details);
        }
        if (next == null) {
            return new Result.Removed();
        }
        return new Result.Done(new Assignment(level, target, targetName, next, priority));
    }

    private static void insert(StorageSession s, OrganizationId organization, Level level, UUID target, UUID set,
            Integer priority, Instant now) {
        switch (level) {
            case ORGANIZATION -> s.update("INSERT INTO app.organization_site_rules (organization_id, rule_set_id,"
                    + " assigned_at) VALUES (?, ?, ?)", organization, set, now);
            case BRANCH -> s.update("INSERT INTO app.branch_site_rules (organization_id, branch_id, rule_set_id,"
                    + " assigned_at) VALUES (?, ?, ?, ?)", organization, target, set, now);
            case GROUP -> s.update("INSERT INTO app.group_site_rules (organization_id, group_id, rule_set_id, priority,"
                    + " assigned_at) VALUES (?, ?, ?, ?, ?)", organization, target, set, priority, now);
            case DEVICE -> s.update("INSERT INTO app.device_site_rules (organization_id, device_id, rule_set_id,"
                    + " assigned_at) VALUES (?, ?, ?, ?)", organization, target, set, now);
            default -> throw new IllegalStateException();
        }
    }

    /** The assignment table of a level and how its row is named. */
    private record Table(String name, String key) {

        static Table of(Level level) {
            return switch (level) {
                case ORGANIZATION -> new Table("organization_site_rules", null);
                case BRANCH -> new Table("branch_site_rules", "branch_id");
                case GROUP -> new Table("group_site_rules", "group_id");
                case DEVICE -> new Table("device_site_rules", "device_id");
                default -> throw new IllegalStateException();
            };
        }

        /** The row rules leave one organization row; the other tables name their target. */
        String where(String alias) {
            return key == null ? "" : " WHERE " + (alias == null ? "" : alias + ".") + key + " = ?";
        }

        Object[] args(UUID target) {
            return key == null ? new Object[0] : new Object[] {target};
        }
    }

    // ---------------------------------------------------------------- resolving

    /** A group's set and priority. */
    record GroupSet(SetRef set, int priority) {
    }

    /**
     * Every assignment of the organization, read once per transaction (the tables hold at most one row per branch,
     * room, group and device), and the lessons of the rooms as they are needed.
     */
    static final class Snapshot {
        final SetRef organization;
        final Map<UUID, SetRef> branch;
        final Map<UUID, SetRef> room;
        final Map<UUID, GroupSet> group;
        final Map<UUID, SetRef> device;
        final GroupReach groupReach;
        final Map<UUID, String> groupNames;

        private Snapshot(SetRef organization, Map<UUID, SetRef> branch, Map<UUID, SetRef> room,
                Map<UUID, GroupSet> group, Map<UUID, SetRef> device, GroupReach groupReach,
                Map<UUID, String> groupNames) {
            this.organization = organization;
            this.branch = branch;
            this.room = room;
            this.group = group;
            this.device = device;
            this.groupReach = groupReach;
            this.groupNames = groupNames;
        }

        SetRef organization() {
            return organization;
        }

        static Snapshot load(StorageSession s, GroupReach groupReach) {
            String join = " x JOIN app.site_rule_set s ON s.organization_id = x.organization_id AND s.id = x.rule_set_id"
                    + " WHERE s.current_version IS NOT NULL";
            String columns = "x.rule_set_id, s.name, s.current_version";
            SetRef organization = s.queryOne("SELECT " + columns + " FROM app.organization_site_rules" + join)
                    .map(Snapshot::set).orElse(null);
            Map<UUID, SetRef> branch = keyed(s, "SELECT x.branch_id AS target, " + columns
                    + " FROM app.branch_site_rules" + join);
            Map<UUID, SetRef> room = keyed(s, "SELECT x.room_id AS target, " + columns + " FROM app.room_site_rules"
                    + join);
            Map<UUID, SetRef> device = keyed(s, "SELECT x.device_id AS target, " + columns
                    + " FROM app.device_site_rules" + join);
            Map<UUID, GroupSet> group = new LinkedHashMap<>();
            for (Row r : s.query("SELECT x.group_id AS target, x.priority, " + columns + " FROM app.group_site_rules"
                    + join + " ORDER BY x.priority DESC")) {
                group.put(r.getUuid("target"), new GroupSet(set(r), r.getInteger("priority")));
            }
            Map<UUID, String> names = group.isEmpty() ? Map.of() : groupReach.names(s, group.keySet());
            return new Snapshot(organization, branch, room, Collections.unmodifiableMap(group), device, groupReach,
                    names);
        }

        private static Map<UUID, SetRef> keyed(StorageSession s, String sql) {
            Map<UUID, SetRef> found = new HashMap<>();
            for (Row r : s.query(sql)) {
                found.put(r.getUuid("target"), set(r));
            }
            return Collections.unmodifiableMap(found);
        }

        private static SetRef set(Row r) {
            return new SetRef(r.getUuid("rule_set_id"), r.getString("name"), r.getInteger("current_version"));
        }

        /** The groups of a device, read on demand when no membership map is given. */
        Resolution resolve(StorageSession s, RoomReach.Placement p) {
            Set<UUID> member = group.isEmpty() ? Set.of() : groupReach.groupsOf(s, p.device());
            return resolve(p, member);
        }

        /** D-193 to D-195: the nearest level wins; every level that reaches the device is listed, nearest first. */
        Resolution resolve(RoomReach.Placement p, Set<UUID> memberOf) {
            List<Assignment> reaching = new ArrayList<>();
            SetRef own = device.get(p.device());
            if (own != null) {
                reaching.add(new Assignment(Level.DEVICE, p.device(), p.deviceName(), own, null));
            }
            // group is ordered by priority, highest first.
            for (Map.Entry<UUID, GroupSet> g : group.entrySet()) {
                if (memberOf.contains(g.getKey())) {
                    reaching.add(new Assignment(Level.GROUP, g.getKey(), groupNames.get(g.getKey()),
                            g.getValue().set(), g.getValue().priority()));
                }
            }
            if (p.room() != null && room.containsKey(p.room())) {
                reaching.add(new Assignment(Level.ROOM, p.room(), p.roomName(), room.get(p.room()), null));
            }
            if (p.branch() != null && branch.containsKey(p.branch())) {
                reaching.add(new Assignment(Level.BRANCH, p.branch(), p.branchName(), branch.get(p.branch()), null));
            }
            if (organization != null) {
                reaching.add(new Assignment(Level.ORGANIZATION, null, "organization", organization, null));
            }
            Assignment winner = reaching.isEmpty() ? null : reaching.get(0);
            List<Step> steps = new ArrayList<>();
            for (Assignment a : reaching) {
                boolean wins = a == winner;
                String reason;
                if (wins) {
                    reason = "nearest";
                } else if (a.level() == Level.GROUP && winner.level() == Level.GROUP) {
                    reason = "lower_priority";
                } else {
                    reason = "overridden_by_" + winner.level().key();
                }
                steps.add(new Step(a, wins, reason));
            }
            return new Resolution(winner, List.copyOf(steps), own == null && p.room() != null);
        }
    }

    /** The resolution for one device, inside the caller's transaction. */
    Resolution resolve(StorageSession s, RoomReach.Placement p) {
        return Snapshot.load(s, groups).resolve(s, p);
    }

    // ---------------------------------------------------------------- helpers

    /** D-186: a limited user reaches a device only while it is in a room of its scope. */
    static boolean reaches(ConsolePrincipal user, RoomReach.Placement p) {
        return user.scope().organizationWide() || (p.room() != null && user.scope().reachesRoom(p.room()));
    }

    private static TreeMap<String, String> details(Level level, String targetName) {
        TreeMap<String, String> details = new TreeMap<>();
        details.put("level", level.key());
        details.put("target", targetName == null ? "unknown" : targetName);
        return details;
    }

    private static void touch(StorageSession s, UUID set) {
        s.update("UPDATE app.site_rule_set SET revision = revision + 1 WHERE id = ?", set);
    }

    private void record(StorageSession s, ConsolePrincipal admin, String requestId, String address, UUID id,
            String name, TreeMap<String, String> details) {
        audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, admin.actor(), admin.actorName(),
                address, "siterules.assignment_changed", AuditResult.SUCCESS, "site_rules", id, name, details));
    }

    private static OrganizationId organization(ConsolePrincipal p, String permission) {
        if (p == null || p.organization() == null || !p.permissions().contains(permission)) {
            throw new IllegalStateException("rule levels: not a user with " + permission);
        }
        return p.organization();
    }
}
