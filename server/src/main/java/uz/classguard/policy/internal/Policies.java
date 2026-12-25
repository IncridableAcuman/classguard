package uz.classguard.policy.internal;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.regex.Pattern;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.device.api.GroupReach;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;

/**
 * Policies of one organization (FR-POL-001, FR-POL-002, SRS §6.3):
 * <ul>
 * <li>A policy has one draft. Changing the draft needs the revision (409 {@code old_revision} for the second of two
 * editors). A name is unique among the policies that are not archived, regardless of capital letters.</li>
 * <li>Publishing turns the draft into the next version, which can never be changed (the database account may only
 * insert versions). Restoring version k publishes a new version with the content of k and makes it the draft
 * (criterion 3). An empty draft cannot be published (422); a draft equal to the current version is not published
 * again (409 {@code state_conflict}).</li>
 * <li>Assignment replaces the set of groups of a policy that has a published version (409 otherwise). The preview
 * counts the devices that can still receive settings, per system, and changes nothing. An assignment says that the
 * devices of these groups are meant to receive the policy; delivery and results need the agent (B-11).</li>
 * <li>Archiving needs a policy without assignments (409); history remains readable.</li>
 * </ul>
 * Every change writes one audit record in the same transaction (D-150; SRS §7.4 policy events) and is refused in the
 * storage state; changes lock the policy row first.
 */
public class Policies {

    public static final int DEFAULT_PAGE = 50;
    public static final int MAX_PAGE = 200;
    public static final int MAX_GROUPS = 100;
    private static final Pattern CURSOR = Pattern.compile("[A-Za-z0-9_-]{1,600}");

    public record GroupRef(UUID id, String name) {
    }

    public record Listed(UUID id, String name, Integer currentVersion, List<GroupRef> groups) {
    }

    public record Version(int version, Settings settings, Instant publishedAt, UUID publishedBy,
            String publishedByName, Integer restoredFrom, List<Settings.Change> changes) {
    }

    public record Details(UUID id, String name, String state, Settings draft, Instant draftChangedAt,
            String draftChangedByName, Integer currentVersion, boolean draftPublished, List<Version> versions,
            List<GroupRef> groups, Instant createdAt, Instant archivedAt, long revision) {
    }

    public record Page<T>(List<T> items, String nextCursor) {
    }

    public sealed interface Result {
        record Done(Details policy) implements Result {
        }

        record Published(int version, long revision) implements Result {
        }

        record Assignment(Map<String, Long> affectedDevices, long totalDevices, List<GroupRef> groups,
                boolean changed) implements Result {
        }

        record Archived() implements Result {
        }

        record NotFound() implements Result {
        }

        record NameUsed() implements Result {
        }

        record OldRevision() implements Result {
        }

        /** 409 {@code state_conflict}: archived, still assigned, no published version, or nothing to publish. */
        record StateConflict(String reason) implements Result {
        }
    }

    private final Storage storage;
    private final AuditLog audit;
    private final AuditStorageState storageState;
    private final GroupReach groups;
    private final Clock clock;

    public Policies(Storage storage, AuditLog audit, AuditStorageState storageState, GroupReach groups, Clock clock) {
        this.storage = storage;
        this.audit = audit;
        this.storageState = storageState;
        this.groups = groups;
        this.clock = clock;
    }

    // ---------------------------------------------------------------- reading

    public Page<Listed> list(ConsolePrincipal reader, String cursor, Integer limit) {
        OrganizationId organization = organization(reader, "policy.read");
        int size = limit == null ? DEFAULT_PAGE : limit;
        if (size < 1 || size > MAX_PAGE) {
            throw new PolicyInvalid("limit");
        }
        StringBuilder sql = new StringBuilder("SELECT id, name, lower(name) AS name_key, current_version"
                + " FROM app.policy WHERE archived_at IS NULL");
        List<Object> values = new ArrayList<>();
        if (cursor != null) {
            String[] parts = cursor(cursor);
            sql.append(" AND (lower(name), id) > (?, ?)");
            values.add(parts[0]);
            values.add(UUID.fromString(parts[1]));
        }
        sql.append(" ORDER BY lower(name), id LIMIT ?");
        values.add(size + 1);
        return storage.inOrganization(organization, Access.READ_ONLY, s -> {
            List<Row> rows = s.query(sql.toString(), values.toArray());
            List<Row> shown = rows.subList(0, Math.min(size, rows.size()));
            Map<UUID, List<GroupRef>> assigned = assignedGroups(s, shown.stream().map(r -> r.getUuid("id")).toList());
            List<Listed> items = new ArrayList<>();
            for (Row r : shown) {
                UUID id = r.getUuid("id");
                items.add(new Listed(id, r.getString("name"), r.getInteger("current_version"),
                        assigned.getOrDefault(id, List.of())));
            }
            String next = null;
            if (rows.size() > size) {
                Row last = rows.get(size - 1);
                next = encode(last.getString("name_key") + "|" + last.getUuid("id"));
            }
            return new Page<>(List.copyOf(items), next);
        });
    }

    public Optional<Details> details(ConsolePrincipal reader, UUID id) {
        OrganizationId organization = organization(reader, "policy.read");
        return storage.inOrganization(organization, Access.READ_ONLY, s -> Optional.ofNullable(load(s, id, false)));
    }

    // ---------------------------------------------------------------- changing

    public Result create(ConsolePrincipal admin, String name, Map<String, Object> settings, String requestId,
            String address) {
        OrganizationId organization = organization(admin, "policy.manage");
        String checked = name(name);
        Settings draft = Settings.parse(settings);
        storageState.refuseOrdinaryChange();
        Instant now = now();
        UUID id = UUID.randomUUID();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            if (nameUsed(s, checked, null)) {
                return new Result.NameUsed();
            }
            s.update("INSERT INTO app.policy (organization_id, id, name, draft_firewall, draft_screen_lock_minutes,"
                    + " draft_changed_at, draft_changed_by_name, created_at, revision)"
                    + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, 1)", organization, id, checked, draft.firewall(),
                    draft.screenLockMinutes(), now, actorName(admin), now);
            TreeMap<String, String> details = new TreeMap<>();
            details.put("settings", draft.describe());
            record(s, admin, requestId, address, "policy.draft_created", id, checked, details);
            return new Result.Done(load(s, id, false));
        });
    }

    /** Changes name and draft settings; {@code settings} null keeps the draft settings. */
    public Result change(ConsolePrincipal admin, UUID id, String name, Map<String, Object> settings, Long revision,
            String requestId, String address) {
        OrganizationId organization = organization(admin, "policy.manage");
        if (revision == null) {
            throw new PolicyInvalid("revision");
        }
        String checked = name == null ? null : name(name);
        Settings draft = settings == null ? null : Settings.parse(settings);
        if (checked == null && draft == null) {
            throw new PolicyInvalid("name");
        }
        storageState.refuseOrdinaryChange();
        Instant now = now();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Details before = load(s, id, true);
            if (before == null) {
                return new Result.NotFound();
            }
            if (before.archivedAt() != null) {
                return new Result.StateConflict("archived");
            }
            if (before.revision() != revision) {
                return new Result.OldRevision();
            }
            String newName = checked == null ? before.name() : checked;
            Settings newDraft = draft == null ? before.draft() : draft;
            if (newName.equals(before.name()) && newDraft.equals(before.draft())) {
                return new Result.Done(before);
            }
            if (!newName.equalsIgnoreCase(before.name()) && nameUsed(s, newName, id)) {
                return new Result.NameUsed();
            }
            s.update("UPDATE app.policy SET name = ?, draft_firewall = ?, draft_screen_lock_minutes = ?,"
                    + " draft_changed_at = ?, draft_changed_by_name = ?, revision = ? WHERE id = ?", newName,
                    newDraft.firewall(), newDraft.screenLockMinutes(), now, actorName(admin), before.revision() + 1,
                    id);
            TreeMap<String, String> details = new TreeMap<>();
            if (!newName.equals(before.name())) {
                details.put("name_before", before.name());
                details.put("name_after", newName);
            }
            if (!newDraft.equals(before.draft())) {
                details.put("settings_before", before.draft().describe());
                details.put("settings_after", newDraft.describe());
            }
            record(s, admin, requestId, address, "policy.draft_changed", id, newName, details);
            return new Result.Done(load(s, id, false));
        });
    }

    /**
     * Publishes the draft ({@code restoreVersion} null, needs the revision) or restores version k as a new version
     * (FR-POL-001/2, /3). The route needs verification "V" (SRS §6.3).
     */
    public Result publish(ConsolePrincipal admin, UUID id, Long revision, Integer restoreVersion, String requestId,
            String address) {
        OrganizationId organization = organization(admin, "policy.manage");
        if (restoreVersion == null && revision == null) {
            throw new PolicyInvalid("revision");
        }
        if (restoreVersion != null && restoreVersion < 1) {
            throw new PolicyInvalid("restoreVersion");
        }
        storageState.refuseOrdinaryChange();
        Instant now = now();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Details before = load(s, id, true);
            if (before == null) {
                return new Result.NotFound();
            }
            if (before.archivedAt() != null) {
                return new Result.StateConflict("archived");
            }
            if (revision != null && before.revision() != revision) {
                return new Result.OldRevision();
            }
            Settings content;
            if (restoreVersion != null) {
                Version earlier = before.versions().stream().filter(v -> v.version() == restoreVersion).findFirst()
                        .orElse(null);
                if (earlier == null) {
                    throw new PolicyInvalid("restoreVersion");
                }
                content = earlier.settings();
            } else {
                content = before.draft();
                if (content.isEmpty()) {
                    throw new PolicyInvalid("settings");
                }
            }
            Settings current = currentSettings(before);
            if (content.equals(current)) {
                return new Result.StateConflict("unchanged");
            }
            int version = before.currentVersion() == null ? 1 : before.currentVersion() + 1;
            long nextRevision = before.revision() + 1;
            s.update("INSERT INTO app.policy_version (organization_id, policy_id, version, firewall,"
                    + " screen_lock_minutes, published_at, published_by, published_by_name, restored_from)"
                    + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)", organization, id, version, content.firewall(),
                    content.screenLockMinutes(), now, admin.actor(), actorName(admin), restoreVersion);
            s.update("UPDATE app.policy SET current_version = ?, draft_firewall = ?, draft_screen_lock_minutes = ?,"
                    + " revision = ? WHERE id = ?", version, content.firewall(), content.screenLockMinutes(),
                    nextRevision, id);
            TreeMap<String, String> details = new TreeMap<>();
            details.put("version", Integer.toString(version));
            details.put("settings", content.describe());
            if (current != null) {
                details.put("settings_before", current.describe());
            }
            if (restoreVersion != null) {
                details.put("restored_from", Integer.toString(restoreVersion));
            }
            record(s, admin, requestId, address,
                    restoreVersion == null ? "policy.version_published" : "policy.version_restored", id,
                    before.name(), details);
            return new Result.Published(version, nextRevision);
        });
    }

    /**
     * Replaces the groups of a policy (FR-POL-002). Unknown or foreign groups give 404, so their existence is not
     * revealed. The preview changes nothing and records nothing.
     */
    public Result assign(ConsolePrincipal admin, UUID id, List<UUID> groupIds, boolean previewOnly,
            String requestId, String address) {
        OrganizationId organization = organization(admin, "policy.manage");
        if (groupIds == null || groupIds.size() > MAX_GROUPS || groupIds.stream().anyMatch(g -> g == null)) {
            throw new PolicyInvalid("groupIds");
        }
        Set<UUID> wanted = new LinkedHashSet<>(groupIds);
        if (wanted.size() != groupIds.size()) {
            throw new PolicyInvalid("groupIds");
        }
        if (!previewOnly) {
            storageState.refuseOrdinaryChange();
        }
        Instant now = now();
        return storage.inOrganization(organization, previewOnly ? Access.READ_ONLY : Access.READ_WRITE, s -> {
            Details before = load(s, id, !previewOnly);
            if (before == null) {
                return new Result.NotFound();
            }
            if (before.archivedAt() != null) {
                return new Result.StateConflict("archived");
            }
            if (before.currentVersion() == null) {
                return new Result.StateConflict("no_published_version");
            }
            Map<UUID, String> found = previewOnly ? groups.names(s, wanted) : groups.lockExisting(s, wanted);
            if (found.size() != wanted.size()) {
                return new Result.NotFound();
            }
            Map<String, Long> reach = groups.reachBySystem(s, wanted);
            long total = reach.values().stream().mapToLong(Long::longValue).sum();
            List<GroupRef> refs = new ArrayList<>();
            for (UUID g : wanted) {
                refs.add(new GroupRef(g, found.get(g)));
            }
            Set<UUID> present = new LinkedHashSet<>();
            for (GroupRef g : before.groups()) {
                present.add(g.id());
            }
            boolean differs = !present.equals(wanted);
            if (previewOnly || !differs) {
                return new Result.Assignment(reach, total, List.copyOf(refs), false);
            }
            int removed = 0;
            for (UUID g : present) {
                if (!wanted.contains(g)) {
                    removed += s.update("DELETE FROM app.policy_assignment WHERE policy_id = ? AND group_id = ?", id,
                            g);
                }
            }
            int added = 0;
            for (UUID g : wanted) {
                if (!present.contains(g)) {
                    added += s.update("INSERT INTO app.policy_assignment (organization_id, policy_id, group_id,"
                            + " assigned_at) VALUES (?, ?, ?, ?)", organization, id, g, now);
                }
            }
            s.update("UPDATE app.policy SET revision = ? WHERE id = ?", before.revision() + 1, id);
            TreeMap<String, String> details = new TreeMap<>();
            details.put("groups_added", Integer.toString(added));
            details.put("groups_removed", Integer.toString(removed));
            details.put("groups", Integer.toString(wanted.size()));
            details.put("devices", Long.toString(total));
            record(s, admin, requestId, address, "policy.assignment_changed", id, before.name(), details);
            return new Result.Assignment(reach, total, List.copyOf(refs), true);
        });
    }

    /** Archives a policy without assignments (SRS §6.3 DELETE: archived, history remains). */
    public Result archive(ConsolePrincipal admin, UUID id, String requestId, String address) {
        OrganizationId organization = organization(admin, "policy.manage");
        storageState.refuseOrdinaryChange();
        Instant now = now();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Details before = load(s, id, true);
            if (before == null) {
                return new Result.NotFound();
            }
            if (before.archivedAt() != null) {
                return new Result.StateConflict("archived");
            }
            if (!before.groups().isEmpty()) {
                return new Result.StateConflict("still_assigned");
            }
            s.update("UPDATE app.policy SET archived_at = ?, revision = ? WHERE id = ?", now, before.revision() + 1,
                    id);
            TreeMap<String, String> details = new TreeMap<>();
            details.put("current_version", before.currentVersion() == null ? "none"
                    : Integer.toString(before.currentVersion()));
            record(s, admin, requestId, address, "policy.archived", id, before.name(), details);
            return new Result.Archived();
        });
    }

    // ---------------------------------------------------------------- helpers

    private Details load(StorageSession s, UUID id, boolean lock) {
        Optional<Row> found = s.queryOne("SELECT id, name, draft_firewall, draft_screen_lock_minutes,"
                + " draft_changed_at, draft_changed_by_name, current_version, created_at, archived_at, revision"
                + " FROM app.policy WHERE id = ?" + (lock ? " FOR UPDATE" : ""), id);
        if (found.isEmpty()) {
            return null;
        }
        Row p = found.get();
        List<Row> rows = s.query("SELECT version, firewall, screen_lock_minutes, published_at, published_by,"
                + " published_by_name, restored_from FROM app.policy_version WHERE policy_id = ?"
                + " ORDER BY version", id);
        List<Version> versions = new ArrayList<>();
        Settings previous = null;
        for (Row v : rows) {
            Settings settings = new Settings(v.getBoolean("firewall"), v.getInteger("screen_lock_minutes"));
            versions.add(new Version(v.getInteger("version"), settings, v.getInstant("published_at"),
                    v.getUuid("published_by"), v.getString("published_by_name"), v.getInteger("restored_from"),
                    Settings.changes(previous, settings)));
            previous = settings;
        }
        List<Version> newestFirst = new ArrayList<>(versions);
        java.util.Collections.reverse(newestFirst);
        Settings draft = new Settings(p.getBoolean("draft_firewall"), p.getInteger("draft_screen_lock_minutes"));
        Integer current = p.getInteger("current_version");
        boolean published = previous != null && previous.equals(draft);
        return new Details(p.getUuid("id"), p.getString("name"), p.getInstant("archived_at") == null ? "active"
                : "archived", draft, p.getInstant("draft_changed_at"), p.getString("draft_changed_by_name"), current,
                published, List.copyOf(newestFirst), assignedGroups(s, List.of(id)).getOrDefault(id, List.of()),
                p.getInstant("created_at"), p.getInstant("archived_at"), p.getLong("revision"));
    }

    private static Settings currentSettings(Details policy) {
        return policy.versions().isEmpty() ? null : policy.versions().get(0).settings();
    }

    private Map<UUID, List<GroupRef>> assignedGroups(StorageSession s, List<UUID> policies) {
        if (policies.isEmpty()) {
            return Map.of();
        }
        List<Row> rows = s.query("SELECT policy_id, group_id FROM app.policy_assignment WHERE policy_id IN ("
                + String.join(", ", java.util.Collections.nCopies(policies.size(), "?")) + ") ORDER BY group_id",
                policies.toArray());
        Set<UUID> groupIds = new LinkedHashSet<>();
        for (Row r : rows) {
            groupIds.add(r.getUuid("group_id"));
        }
        Map<UUID, String> names = groups.names(s, groupIds);
        Map<UUID, List<GroupRef>> result = new LinkedHashMap<>();
        for (Row r : rows) {
            UUID group = r.getUuid("group_id");
            result.computeIfAbsent(r.getUuid("policy_id"), k -> new ArrayList<>())
                    .add(new GroupRef(group, names.get(group)));
        }
        result.replaceAll((k, v) -> {
            v.sort(java.util.Comparator.comparing(g -> g.name() == null ? "" : g.name().toLowerCase(
                    java.util.Locale.ROOT)));
            return List.copyOf(v);
        });
        return result;
    }

    private static boolean nameUsed(StorageSession s, String name, UUID except) {
        for (Row r : s.query("SELECT id FROM app.policy WHERE archived_at IS NULL AND lower(name) = lower(?)",
                name)) {
            if (!r.getUuid("id").equals(except)) {
                return true;
            }
        }
        return false;
    }

    static String name(String name) {
        if (name == null || name.isEmpty() || name.length() > 100 || !name.strip().equals(name)
                || name.chars().anyMatch(c -> c < 0x20 || c == 0x7f)) {
            throw new PolicyInvalid("name");
        }
        return name;
    }

    static String encode(String plain) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(plain.getBytes(StandardCharsets.UTF_8));
    }

    /** Name key and identity of a cursor; the name key may contain the separator, the identity never does. */
    static String[] cursor(String cursor) {
        if (!CURSOR.matcher(cursor).matches()) {
            throw new PolicyInvalid("cursor");
        }
        try {
            String plain = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
            int last = plain.lastIndexOf('|');
            if (last < 0) {
                throw new PolicyInvalid("cursor");
            }
            String id = plain.substring(last + 1);
            UUID.fromString(id);
            return new String[] {plain.substring(0, last), id};
        } catch (IllegalArgumentException e) {
            throw new PolicyInvalid("cursor");
        }
    }

    private void record(StorageSession s, ConsolePrincipal admin, String requestId, String address, String action,
            UUID policy, String name, TreeMap<String, String> details) {
        String target = name.length() > 200 ? name.substring(0, 200) : name;
        audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, admin.actor(), admin.actorName(),
                address, action, AuditResult.SUCCESS, "policy", policy, target, details));
    }

    private static String actorName(ConsolePrincipal admin) {
        String name = admin.actorName() == null || admin.actorName().isBlank() ? "unknown" : admin.actorName();
        return name.length() > 200 ? name.substring(0, 200) : name;
    }

    private static OrganizationId organization(ConsolePrincipal p, String permission) {
        if (p == null || p.organization() == null || !p.permissions().contains(permission)) {
            throw new IllegalStateException("policies: not a user with " + permission);
        }
        return p.organization();
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
