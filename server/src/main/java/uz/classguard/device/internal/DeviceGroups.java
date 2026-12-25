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
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.device.api.GroupPolicies;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;

/**
 * Static groups (FR-DEV-007, SRS §6.3). Reading needs {@code device.read}, every change {@code group.manage}.
 * <ul>
 * <li>Names: 1 to 100 characters without control characters or surrounding spaces; unique in the organization
 * regardless of capital letters (409 {@code already_exists}; the table enforces it as well).</li>
 * <li>Rename with the revision (409 {@code old_revision}). Delete locks the group, then reads its policies: with an
 * assigned policy and without {@code confirm} it is 409 {@code state_conflict} (field {@code confirm}, "409
 * confirmation missing") and nothing changes; with {@code confirm} the assignments end first, each with its
 * {@code policy.assignment_changed} record, then the memberships and the group (FR-DEV-007 alternative flow). An
 * assignment locks its groups FOR SHARE, so it waits for the delete and then finds no group (404), or the delete
 * waits for it and then sees the new assignment.</li>
 * <li>Members: {@code add} and {@code remove} (each at most 500 device identities, none in both). A device that does
 * not exist in the organization, also one of another organization, gives 404 (criterion 3, FR-ORG-004/2); adding a
 * revoked or retired device gives 409. Adding a member twice changes nothing. {@code previewOnly} answers the number
 * of affected devices without a change. {@code affectedPolicies} names the policies assigned to the group (AC-09.2).</li>
 * <li>Every change locks the group row and is stored with its audit record ({@code group.created},
 * {@code group.changed}, {@code group.deleted}); changes are ordinary (503 in the storage state).</li>
 * </ul>
 * The policies of groups come from {@link GroupPolicies}, which the policy module implements (device never uses
 * policy).
 */
public class DeviceGroups {

    static final int MAX_MEMBER_CHANGE = 500;

    public record Group(UUID id, String name, long deviceCount, List<String> policies, long revision) {
    }

    public sealed interface Result {
        record Done(Group group) implements Result {
        }

        record Deleted() implements Result {
        }

        record Members(List<String> affectedPolicies, int affectedDevices, boolean changed) implements Result {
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

        /** The group has assigned policies and {@code confirm} was not given (409, FR-DEV-007). */
        record ConfirmationMissing(List<String> policies) implements Result {
        }
    }

    private final Storage storage;
    private final AuditLog audit;
    private final AuditStorageState storageState;
    private final GroupPolicies policies;
    private final Clock clock;

    public DeviceGroups(Storage storage, AuditLog audit, AuditStorageState storageState, GroupPolicies policies,
            Clock clock) {
        this.storage = storage;
        this.audit = audit;
        this.storageState = storageState;
        this.policies = policies;
        this.clock = clock;
    }

    public DeviceDirectory.Page<Group> list(ConsolePrincipal reader, String cursor, Integer limit) {
        OrganizationId organization = organization(reader, "device.read");
        int size = DeviceInput.limit(limit, DeviceDirectory.DEFAULT_PAGE, DeviceDirectory.MAX_PAGE);
        StringBuilder sql = new StringBuilder("SELECT g.id, g.name, lower(g.name) AS name_key, g.revision,"
                + " (SELECT count(*) FROM app.device_group_member m WHERE m.organization_id = g.organization_id"
                + " AND m.group_id = g.id) AS device_count FROM app.device_group g WHERE true");
        List<Object> values = new ArrayList<>();
        if (cursor != null) {
            String[] parts = DeviceInput.parts(DeviceInput.decode(cursor));
            if (!parts[0].equals("g")) {
                throw new InvalidInput("cursor");
            }
            sql.append(" AND (lower(g.name), g.id) > (?, ?)");
            values.add(parts[1]);
            values.add(DeviceInput.uuid(parts[2], "cursor"));
        }
        sql.append(" ORDER BY lower(g.name), g.id LIMIT ?");
        values.add(size + 1);
        return storage.inOrganization(organization, Access.READ_ONLY, s -> {
            List<Row> rows = s.query(sql.toString(), values.toArray());
            List<Row> shown = rows.subList(0, Math.min(size, rows.size()));
            Map<UUID, List<String>> assigned = policies.assigned(s, shown.stream().map(r -> r.getUuid("id"))
                    .toList());
            List<Group> items = new ArrayList<>();
            for (Row r : shown) {
                items.add(new Group(r.getUuid("id"), r.getString("name"), r.getLong("device_count"),
                        assigned.getOrDefault(r.getUuid("id"), List.of()), r.getLong("revision")));
            }
            String next = null;
            if (rows.size() > size) {
                Row last = rows.get(size - 1);
                next = DeviceInput.encode("g|" + last.getString("name_key") + "|" + last.getUuid("id"));
            }
            return new DeviceDirectory.Page<>(List.copyOf(items), next);
        });
    }

    public Result create(ConsolePrincipal admin, String name, String requestId, String address) {
        OrganizationId organization = organization(admin, "group.manage");
        String checked = name(name);
        storageState.refuseOrdinaryChange();
        Instant now = now();
        UUID id = UUID.randomUUID();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            if (nameUsed(s, checked, null)) {
                return new Result.NameUsed();
            }
            s.update("INSERT INTO app.device_group (organization_id, id, name, created_at, revision)"
                    + " VALUES (?, ?, ?, ?, 1)", organization, id, checked, now);
            record(s, admin, requestId, address, "group.created", id, checked, new TreeMap<>());
            return new Result.Done(new Group(id, checked, 0, List.of(), 1));
        });
    }

    public Result rename(ConsolePrincipal admin, UUID id, String name, Long revision, String requestId,
            String address) {
        OrganizationId organization = organization(admin, "group.manage");
        String checked = name(name);
        if (revision == null || revision < 1) {
            throw new InvalidInput("revision");
        }
        storageState.refuseOrdinaryChange();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Optional<Row> found = lock(s, id);
            if (found.isEmpty()) {
                return new Result.NotFound();
            }
            if (found.get().getLong("revision") != revision.longValue()) {
                return new Result.OldRevision();
            }
            String before = found.get().getString("name");
            if (nameUsed(s, checked, id)) {
                return new Result.NameUsed();
            }
            long after = revision + 1;
            if (!before.equals(checked)) {
                s.update("UPDATE app.device_group SET name = ?, revision = ? WHERE id = ?", checked, after, id);
                TreeMap<String, String> details = new TreeMap<>();
                details.put("name_before", before);
                details.put("name_after", checked);
                record(s, admin, requestId, address, "group.changed", id, checked, details);
            } else {
                after = revision;
            }
            return new Result.Done(new Group(id, checked, count(s, id), policiesOf(s, id), after));
        });
    }

    public Result delete(ConsolePrincipal admin, UUID id, boolean confirm, String requestId, String address) {
        OrganizationId organization = organization(admin, "group.manage");
        storageState.refuseOrdinaryChange();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Optional<Row> found = lock(s, id);
            if (found.isEmpty()) {
                return new Result.NotFound();
            }
            String name = found.get().getString("name");
            List<String> assigned = policiesOf(s, id);
            if (!assigned.isEmpty() && !confirm) {
                return new Result.ConfirmationMissing(assigned);
            }
            List<String> ended = assigned.isEmpty() ? List.of()
                    : policies.endForDeletedGroup(s, id, name, admin, requestId, address);
            int members = s.update("DELETE FROM app.device_group_member WHERE group_id = ?", id);
            if (s.update("DELETE FROM app.device_group WHERE id = ?", id) != 1) {
                throw new IllegalStateException("group delete: group not deleted");
            }
            TreeMap<String, String> details = new TreeMap<>();
            details.put("members_removed", Integer.toString(members));
            details.put("policy_assignments_ended", Integer.toString(ended.size()));
            record(s, admin, requestId, address, "group.deleted", id, name, details);
            return new Result.Deleted();
        });
    }

    public Result members(ConsolePrincipal admin, UUID id, List<UUID> add, List<UUID> remove, boolean previewOnly,
            String requestId, String address) {
        OrganizationId organization = organization(admin, "group.manage");
        Set<UUID> adding = distinct(add, "add");
        Set<UUID> removing = distinct(remove, "remove");
        if (!Collections.disjoint(adding, removing)) {
            throw new InvalidInput("remove");
        }
        if (adding.isEmpty() && removing.isEmpty()) {
            throw new InvalidInput("add");
        }
        if (!previewOnly) {
            storageState.refuseOrdinaryChange();
        }
        Instant now = now();
        return storage.inOrganization(organization, previewOnly ? Access.READ_ONLY : Access.READ_WRITE, s -> {
            Optional<Row> group = previewOnly ? s.queryOne("SELECT name, revision FROM app.device_group WHERE id = ?",
                    id) : lock(s, id);
            if (group.isEmpty()) {
                return new Result.NotFound();
            }
            Set<UUID> all = new LinkedHashSet<>(adding);
            all.addAll(removing);
            Map<UUID, String> states = new HashMap<>();
            for (Row r : s.query("SELECT id, state FROM app.device WHERE id IN (" + placeholders(all.size()) + ")"
                    + (previewOnly ? "" : " FOR SHARE"), all.toArray())) {
                states.put(r.getUuid("id"), r.getString("state"));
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
            Set<UUID> members = new java.util.HashSet<>();
            for (Row r : s.query("SELECT device_id FROM app.device_group_member WHERE group_id = ? AND device_id IN ("
                    + placeholders(all.size()) + ")", prepend(id, all))) {
                members.add(r.getUuid("device_id"));
            }
            List<UUID> toAdd = adding.stream().filter(d -> !members.contains(d)).toList();
            List<UUID> toRemove = removing.stream().filter(members::contains).toList();
            int affected = toAdd.size() + toRemove.size();
            List<String> affectedPolicies = policiesOf(s, id);
            if (previewOnly || affected == 0) {
                return new Result.Members(affectedPolicies, affected, false);
            }
            for (UUID device : toAdd) {
                s.update("INSERT INTO app.device_group_member (organization_id, group_id, device_id, added_at)"
                        + " VALUES (?, ?, ?, ?)", organization, id, device, now);
            }
            if (!toRemove.isEmpty()) {
                s.update("DELETE FROM app.device_group_member WHERE group_id = ? AND device_id IN ("
                        + placeholders(toRemove.size()) + ")", prepend(id, toRemove));
            }
            s.update("UPDATE app.device_group SET revision = revision + 1 WHERE id = ?", id);
            TreeMap<String, String> details = new TreeMap<>();
            details.put("added", Integer.toString(toAdd.size()));
            details.put("removed", Integer.toString(toRemove.size()));
            record(s, admin, requestId, address, "group.changed", id, group.get().getString("name"), details);
            return new Result.Members(affectedPolicies, affected, true);
        });
    }

    // ---------------------------------------------------------------- helpers

    static String name(String value) {
        String checked = DeviceInput.text(value, 100, "name");
        if (!checked.equals(checked.strip())) {
            throw new InvalidInput("name");
        }
        return checked;
    }

    private static Set<UUID> distinct(List<UUID> values, String field) {
        if (values == null) {
            return Set.of();
        }
        if (values.size() > MAX_MEMBER_CHANGE) {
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

    private static Object[] prepend(Object first, java.util.Collection<UUID> rest) {
        List<Object> values = new ArrayList<>();
        values.add(first);
        values.addAll(rest);
        return values.toArray();
    }

    private static boolean nameUsed(StorageSession s, String name, UUID except) {
        return s.query("SELECT id FROM app.device_group WHERE lower(name) = lower(?)", name).stream()
                .anyMatch(r -> !r.getUuid("id").equals(except));
    }

    private static Optional<Row> lock(StorageSession s, UUID id) {
        return s.queryOne("SELECT name, revision FROM app.device_group WHERE id = ? FOR UPDATE", id);
    }

    private static long count(StorageSession s, UUID id) {
        return s.queryOne("SELECT count(*) AS n FROM app.device_group_member WHERE group_id = ?", id)
                .map(r -> r.getLong("n")).orElse(0L);
    }

    private List<String> policiesOf(StorageSession s, UUID group) {
        return policies.assigned(s, List.of(group)).getOrDefault(group, List.of());
    }

    private void record(StorageSession s, ConsolePrincipal admin, String requestId, String address, String action,
            UUID group, String name, TreeMap<String, String> details) {
        audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, admin.actor(), admin.actorName(),
                address, action, AuditResult.SUCCESS, "group", group, name, details));
    }

    private static OrganizationId organization(ConsolePrincipal p, String permission) {
        if (p == null || p.organization() == null || !p.permissions().contains(permission)) {
            throw new IllegalStateException("device groups: not a user with " + permission);
        }
        return p.organization();
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
