package uz.classguard.policy.internal;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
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
import uz.classguard.device.api.RoomReach;
import uz.classguard.device.api.RoomRules;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;

/**
 * Website rules (classroom track C-2, D-165; {@code docs/product/CLASSROOM_TRACK.md}). Reading needs
 * {@code policy.read}, every change {@code policy.manage}; publishing also a recent verification (route "V").
 * <ul>
 * <li>A rule set has one draft: a mode ({@code block}: the listed sites are blocked, everything else is open;
 * {@code allow_only}: only the listed sites open), domains and pages ({@link SiteEntries}). Changing the draft needs
 * the revision (409 {@code old_revision}); a name is unique among rule sets that are not archived.</li>
 * <li>Publishing turns the draft into the next version, which can never be changed. A draft without any entry
 * cannot be published (422 {@code entries}): an empty "allow only" set would close the whole internet by mistake. A
 * draft equal to the current version is not published again (409 {@code state_conflict}).</li>
 * <li>Rooms: a room has at most one rule set. Assigning replaces the rooms of the set; a room of another set moves
 * to this one. Only a set with a published version can be assigned (409). Assigning says that the computers of these
 * rooms are meant to follow the current version; delivery needs the agent (C-4, C-5).</li>
 * <li>Archiving needs a set without rooms (409); its history stays readable.</li>
 * <li><b>Programs</b> (map 9.2 to 9.4, D-257): a set also has a program mode ({@code off}; {@code block}: the listed
 * programs are stopped; {@code allow_only}: only the listed programs run in the user's session) and program entries
 * ({@link AppEntries}). A set may block only programs and no sites (site mode {@code block} without entries); a set
 * whose sites are "allow only" still needs a site; a program mode other than {@code off} needs a program (422
 * {@code apps}).</li>
 * </ul>
 * Every change locks the rule set row and writes one audit record in the same transaction; changes are refused in
 * the storage state.
 */
public class SiteRules implements RoomRules {

    public static final int MAX_ROOMS = 200;
    static final String MODE_BLOCK = "block";
    static final String MODE_ALLOW_ONLY = "allow_only";

    public record RoomRef(UUID id, String name) {
    }

    public record Content(String mode, List<String> domains, List<String> pages, String appMode, List<String> apps,
            List<String> categories) {

        /** Website content without program rules. */
        public Content(String mode, List<String> domains, List<String> pages) {
            this(mode, domains, pages, AppEntries.MODE_OFF, List.of());
        }

        /** Content without site categories. */
        public Content(String mode, List<String> domains, List<String> pages, String appMode, List<String> apps) {
            this(mode, domains, pages, appMode, apps, List.of());
        }

        boolean isEmpty() {
            return domains.isEmpty() && pages.isEmpty() && categories.isEmpty();
        }

        /** Why this content cannot be published, or {@code null}: the field of 422 (D-257, D-263). */
        String unpublishable() {
            if (!categories.isEmpty() && MODE_ALLOW_ONLY.equals(mode)) {
                return "categories";
            }
            if (!AppEntries.MODE_OFF.equals(appMode) && apps.isEmpty()) {
                return "apps";
            }
            if (isEmpty() && (MODE_ALLOW_ONLY.equals(mode) || AppEntries.MODE_OFF.equals(appMode))) {
                return "entries";
            }
            return null;
        }

        String describe() {
            String sites = mode + ", " + domains.size() + " domain(s), " + pages.size() + " page(s)"
                    + (categories.isEmpty() ? "" : ", categories " + String.join(" ", categories));
            return AppEntries.MODE_OFF.equals(appMode) ? sites
                    : sites + ", programs " + appMode + " " + apps.size();
        }
    }

    public record Version(int version, Content content, Instant publishedAt, UUID publishedBy,
            String publishedByName) {
    }

    public record Listed(UUID id, String name, String mode, int entries, Integer currentVersion, List<RoomRef> rooms) {
    }

    public record Details(UUID id, String name, Content draft, boolean draftPublished, Instant draftChangedAt,
            String draftChangedByName, Integer currentVersion, List<Version> versions, List<RoomRef> rooms,
            Instant createdAt, Instant archivedAt, long revision) {

        Details withRooms(List<RoomRef> shown) {
            return new Details(id, name, draft, draftPublished, draftChangedAt, draftChangedByName, currentVersion,
                    versions, List.copyOf(shown), createdAt, archivedAt, revision);
        }
    }

    public sealed interface Result {
        record Done(Details rules) implements Result {
        }

        record Published(int version, long revision) implements Result {
        }

        record Rooms(List<RoomRef> rooms, List<RoomRef> movedFromOtherSets) implements Result {
        }

        record NotFound() implements Result {
        }

        /** A value refused inside the transaction (422 {@code invalid_value} with the field). */
        record Invalid(String field) implements Result {
        }

        record NameUsed() implements Result {
        }

        record OldRevision() implements Result {
        }

        /** {@code archived}, {@code unchanged}, {@code not_published}, {@code assigned} or {@code in_lessons}. */
        record StateConflict(String reason) implements Result {
        }
    }

    private final Storage storage;
    private final AuditLog audit;
    private final AuditStorageState storageState;
    private final RoomReach rooms;
    private final Clock clock;

    public SiteRules(Storage storage, AuditLog audit, AuditStorageState storageState, RoomReach rooms, Clock clock) {
        this.storage = storage;
        this.audit = audit;
        this.storageState = storageState;
        this.rooms = rooms;
        this.clock = clock;
    }

    /** The rule sets that are not archived, by name, with their rooms. */
    public List<Listed> list(ConsolePrincipal reader) {
        OrganizationId organization = organization(reader, "policy.read");
        return storage.inOrganization(organization, Access.READ_ONLY, s -> {
            Map<UUID, List<RoomRef>> assigned = new HashMap<>();
            for (Row r : s.query("SELECT a.rule_set_id, r.id, r.name FROM app.room_site_rules a JOIN app.room r"
                    + " ON r.organization_id = a.organization_id AND r.id = a.room_id ORDER BY lower(r.name), r.id")) {
                // D-186: the rule sets are the organization's library; a limited reader sees only its own rooms.
                if (!reader.scope().reachesRoom(r.getUuid("id"))) {
                    continue;
                }
                assigned.computeIfAbsent(r.getUuid("rule_set_id"), k -> new ArrayList<>())
                        .add(new RoomRef(r.getUuid("id"), r.getString("name")));
            }
            List<Listed> items = new ArrayList<>();
            for (Row r : s.query("SELECT id, name, draft_mode, current_version, cardinality(draft_domains)"
                    + " + cardinality(draft_pages) AS entries FROM app.site_rule_set WHERE archived_at IS NULL"
                    + " ORDER BY lower(name), id")) {
                items.add(new Listed(r.getUuid("id"), r.getString("name"), r.getString("draft_mode"),
                        r.getInteger("entries"), r.getInteger("current_version"),
                        List.copyOf(assigned.getOrDefault(r.getUuid("id"), List.of()))));
            }
            return List.copyOf(items);
        });
    }

    public Optional<Details> details(ConsolePrincipal reader, UUID id) {
        OrganizationId organization = organization(reader, "policy.read");
        return storage.inOrganization(organization, Access.READ_ONLY,
                s -> Optional.ofNullable(load(s, id, false)).map(d -> reachable(reader, d)));
    }

    /** The details with only the rooms the reader reaches (D-186). */
    private static Details reachable(ConsolePrincipal reader, Details d) {
        if (reader.scope().organizationWide()) {
            return d;
        }
        return d.withRooms(d.rooms().stream().filter(r -> reader.scope().reachesRoom(r.id())).toList());
    }

    public Result create(ConsolePrincipal admin, String name, String mode, String requestId, String address) {
        return create(admin, name, mode, null, requestId, address);
    }

    /**
     * Creates a rule set; with a {@code template} ({@link SiteTemplates}) its draft starts with the template's domains
     * in mode {@code block} (another mode with a template: 422 {@code template}).
     */
    public Result create(ConsolePrincipal admin, String name, String mode, String template, String requestId,
            String address) {
        OrganizationId organization = organization(admin, "policy.manage");
        String checked = name(name);
        String checkedMode = mode(mode == null ? MODE_BLOCK : mode);
        SiteTemplates.Template start = null;
        if (template != null) {
            start = SiteTemplates.find(template).orElseThrow(() -> new PolicyInvalid("template"));
            if (!MODE_BLOCK.equals(checkedMode)) {
                throw new PolicyInvalid("template");
            }
        }
        List<String> domains = start == null ? List.of() : start.domains();
        storageState.refuseOrdinaryChange();
        Instant now = now();
        UUID id = UUID.randomUUID();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            if (nameUsed(s, checked, null)) {
                return new Result.NameUsed();
            }
            s.update("INSERT INTO app.site_rule_set (organization_id, id, name, draft_mode, draft_domains, draft_pages,"
                    + " draft_changed_at, draft_changed_by_name, created_at, revision)"
                    + " VALUES (?, ?, ?, ?, string_to_array(?, E'\\n'), '{}', ?, ?, ?, 1)", organization, id, checked,
                    checkedMode, String.join("\n", domains), now, actorName(admin), now);
            TreeMap<String, String> details = new TreeMap<>();
            details.put("mode", checkedMode);
            if (template != null) {
                details.put("template", template);
                details.put("domains", Integer.toString(domains.size()));
            }
            record(s, admin, requestId, address, "siterules.created", id, checked, details);
            return new Result.Done(load(s, id, false));
        });
    }

    /** Replaces name, mode and entries of the draft. */
    public Result change(ConsolePrincipal admin, UUID id, String name, String mode, List<String> domains,
            List<String> pages, Long revision, String requestId, String address) {
        return change(admin, id, name, mode, domains, pages, null, null, revision, requestId, address);
    }

    /** Replaces name, modes and entries of the draft; {@code null} keeps a part as it is (D-257 for programs). */
    public Result change(ConsolePrincipal admin, UUID id, String name, String mode, List<String> domains,
            List<String> pages, String appMode, List<String> apps, Long revision, String requestId, String address) {
        return change(admin, id, name, mode, domains, pages, appMode, apps, null, revision, requestId, address);
    }

    /**
     * As above with site categories (map 8.6, D-263): ids of {@link SiteCategories#CATALOG}, at most 40, no repeats;
     * kept in catalog order. Only a set whose sites are blocked may be published with categories.
     */
    public Result change(ConsolePrincipal admin, UUID id, String name, String mode, List<String> domains,
            List<String> pages, String appMode, List<String> apps, List<String> categories, Long revision,
            String requestId, String address) {
        List<String> checkedCategories = categories == null ? null : categories(categories);
        OrganizationId organization = organization(admin, "policy.manage");
        if (revision == null || revision < 1) {
            throw new PolicyInvalid("revision");
        }
        String checkedName = name == null ? null : name(name);
        String checkedMode = mode == null ? null : mode(mode);
        List<String> checkedDomains = domains == null ? null : SiteEntries.domains(domains);
        List<String> checkedPages = pages == null ? null : SiteEntries.pages(pages);
        String checkedAppMode = appMode == null ? null : AppEntries.mode(appMode);
        List<String> checkedApps = apps == null ? null : AppEntries.entries(apps);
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
            String newName = checkedName == null ? before.name() : checkedName;
            Content draft = new Content(checkedMode == null ? before.draft().mode() : checkedMode,
                    checkedDomains == null ? before.draft().domains() : checkedDomains,
                    checkedPages == null ? before.draft().pages() : checkedPages,
                    checkedAppMode == null ? before.draft().appMode() : checkedAppMode,
                    checkedApps == null ? before.draft().apps() : checkedApps,
                    checkedCategories == null ? before.draft().categories() : checkedCategories);
            if (draft.domains().size() + draft.pages().size() > SiteEntries.MAX_ENTRIES) {
                return new Result.Invalid(draft.domains().size() > SiteEntries.MAX_ENTRIES ? "domains" : "pages");
            }
            if (!newName.equals(before.name()) && nameUsed(s, newName, id)) {
                return new Result.NameUsed();
            }
            if (newName.equals(before.name()) && draft.equals(before.draft())) {
                return new Result.Done(before);
            }
            s.update("UPDATE app.site_rule_set SET name = ?, draft_mode = ?, draft_domains = string_to_array(?, E'\\n'),"
                    + " draft_pages = string_to_array(?, E'\\n'), draft_app_mode = ?,"
                    + " draft_apps = string_to_array(?, E'\\n'), draft_categories = string_to_array(?, E'\\n'),"
                    + " draft_changed_at = ?, draft_changed_by_name = ?,"
                    + " revision = ? WHERE id = ?", newName, draft.mode(), String.join("\n", draft.domains()),
                    String.join("\n", draft.pages()), draft.appMode(), String.join("\n", draft.apps()),
                    String.join("\n", draft.categories()), now, actorName(admin), revision + 1, id);
            TreeMap<String, String> details = new TreeMap<>();
            if (!newName.equals(before.name())) {
                details.put("name_before", before.name());
                details.put("name_after", newName);
            }
            if (!draft.equals(before.draft())) {
                details.put("draft_before", before.draft().describe());
                details.put("draft_after", draft.describe());
                changes(details, "domains", before.draft().domains(), draft.domains());
                changes(details, "pages", before.draft().pages(), draft.pages());
                changes(details, "apps", before.draft().apps(), draft.apps());
                changes(details, "categories", before.draft().categories(), draft.categories());
            }
            record(s, admin, requestId, address, "siterules.changed", id, newName, details);
            return new Result.Done(load(s, id, false));
        });
    }

    public Result publish(ConsolePrincipal admin, UUID id, Long revision, String requestId, String address) {
        OrganizationId organization = organization(admin, "policy.manage");
        if (revision == null || revision < 1) {
            throw new PolicyInvalid("revision");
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
            String refused = before.draft().unpublishable();
            if (refused != null) {
                return new Result.Invalid(refused);
            }
            if (before.draftPublished()) {
                return new Result.StateConflict("unchanged");
            }
            int version = before.currentVersion() == null ? 1 : before.currentVersion() + 1;
            long next = revision + 1;
            Content content = before.draft();
            s.update("INSERT INTO app.site_rule_version (organization_id, rule_set_id, version, mode, domains, pages,"
                    + " app_mode, apps, categories, published_at, published_by, published_by_name) VALUES (?, ?, ?, ?,"
                    + " string_to_array(?, E'\\n'), string_to_array(?, E'\\n'), ?, string_to_array(?, E'\\n'),"
                    + " string_to_array(?, E'\\n'), ?, ?, ?)",
                    organization, id, version, content.mode(), String.join("\n", content.domains()),
                    String.join("\n", content.pages()), content.appMode(), String.join("\n", content.apps()),
                    String.join("\n", content.categories()), now, admin.actor(), actorName(admin));
            s.update("UPDATE app.site_rule_set SET current_version = ?, revision = ? WHERE id = ?", version, next, id);
            TreeMap<String, String> details = new TreeMap<>();
            details.put("version", Integer.toString(version));
            details.put("content", content.describe());
            details.put("rooms", Integer.toString(before.rooms().size()));
            record(s, admin, requestId, address, "siterules.version_published", id, before.name(), details);
            return new Result.Published(version, next);
        });
    }

    /** Replaces the rooms of the rule set; a room of another set moves here. */
    public Result assign(ConsolePrincipal admin, UUID id, List<UUID> roomIds, String requestId, String address) {
        OrganizationId organization = organization(admin, "policy.manage");
        if (roomIds == null || roomIds.size() > MAX_ROOMS || roomIds.stream().anyMatch(java.util.Objects::isNull)) {
            throw new PolicyInvalid("roomIds");
        }
        Set<UUID> requested = new LinkedHashSet<>(roomIds);
        // D-186: a limited admin names only rooms it reaches; the set's other rooms stay as they are.
        if (requested.stream().anyMatch(r -> !admin.scope().reachesRoom(r))) {
            return new Result.NotFound();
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
            Set<UUID> wanted = new LinkedHashSet<>(requested);
            before.rooms().stream().map(RoomRef::id).filter(r -> !admin.scope().reachesRoom(r)).forEach(wanted::add);
            if (wanted.size() > MAX_ROOMS) {
                throw new PolicyInvalid("roomIds");
            }
            if (before.currentVersion() == null && !wanted.isEmpty()) {
                return new Result.StateConflict("not_published");
            }
            Map<UUID, String> found = rooms.lockExisting(s, wanted);
            if (found.size() != wanted.size()) {
                return new Result.NotFound();
            }
            Map<UUID, UUID> current = new HashMap<>();
            if (!wanted.isEmpty()) {
                List<UUID> ids = new ArrayList<>(wanted);
                for (Row r : s.query("SELECT room_id, rule_set_id FROM app.room_site_rules WHERE room_id IN ("
                        + String.join(", ", java.util.Collections.nCopies(ids.size(), "?")) + ") FOR UPDATE",
                        ids.toArray())) {
                    current.put(r.getUuid("room_id"), r.getUuid("rule_set_id"));
                }
            }
            Set<UUID> had = new LinkedHashSet<>(before.rooms().stream().map(RoomRef::id).toList());
            List<RoomRef> moved = new ArrayList<>();
            Map<UUID, List<String>> leftSets = new java.util.LinkedHashMap<>();
            int added = 0;
            for (UUID room : wanted) {
                UUID set = current.get(room);
                if (set == null) {
                    s.update("INSERT INTO app.room_site_rules (organization_id, room_id, rule_set_id, assigned_at)"
                            + " VALUES (?, ?, ?, ?)", organization, room, id, now);
                    added++;
                } else if (!set.equals(id)) {
                    s.update("UPDATE app.room_site_rules SET rule_set_id = ?, assigned_at = ? WHERE room_id = ?", id,
                            now, room);
                    moved.add(new RoomRef(room, found.get(room)));
                    leftSets.computeIfAbsent(set, k -> new ArrayList<>()).add(found.get(room));
                }
            }
            int removed = 0;
            for (UUID room : had) {
                if (!wanted.contains(room)) {
                    s.update("DELETE FROM app.room_site_rules WHERE room_id = ? AND rule_set_id = ?", room, id);
                    removed++;
                }
            }
            if (added + moved.size() + removed > 0) {
                s.update("UPDATE app.site_rule_set SET revision = revision + 1 WHERE id = ?", id);
                TreeMap<String, String> details = new TreeMap<>();
                details.put("rooms_added", Integer.toString(added));
                details.put("rooms_moved_from_other_sets", Integer.toString(moved.size()));
                details.put("rooms_removed", Integer.toString(removed));
                details.put("rooms", String.join(", ", wanted.stream().map(found::get).toList()));
                record(s, admin, requestId, address, "siterules.assignment_changed", id, before.name(), details);
            }
            // The sets the moved rooms left change too: a new revision (open editors reload) and their own record.
            for (Map.Entry<UUID, List<String>> left : leftSets.entrySet()) {
                Optional<Row> other = s.queryOne("UPDATE app.site_rule_set SET revision = revision + 1 WHERE id = ?"
                        + " RETURNING name", left.getKey());
                TreeMap<String, String> details = new TreeMap<>();
                details.put("rooms_moved_to_other_set", Integer.toString(left.getValue().size()));
                details.put("rooms", String.join(", ", left.getValue()));
                details.put("moved_to", before.name());
                record(s, admin, requestId, address, "siterules.assignment_changed", left.getKey(),
                        other.map(r -> r.getString("name")).orElse("unknown"), details);
            }
            return new Result.Rooms(reachable(admin, load(s, id, false)).rooms(), List.copyOf(moved));
        });
    }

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
                return new Result.Done(before);
            }
            if (!before.rooms().isEmpty()) {
                return new Result.StateConflict("assigned");
            }
            // Map section 7: the other levels hold the set the same way (their assignment locks the set FOR SHARE).
            for (String table : List.of("organization_site_rules", "branch_site_rules", "group_site_rules",
                    "device_site_rules")) {
                if (!s.query("SELECT 1 FROM app." + table + " WHERE rule_set_id = ? LIMIT 1", id).isEmpty()) {
                    return new Result.StateConflict("assigned");
                }
            }
            // Lessons (C-3) that use the set keep it too; the set row is locked, so no lesson can be added meanwhile.
            if (!s.query("SELECT 1 FROM app.room_lesson WHERE rule_set_id = ? LIMIT 1", id).isEmpty()) {
                return new Result.StateConflict("in_lessons");
            }
            s.update("UPDATE app.site_rule_set SET archived_at = ?, revision = revision + 1 WHERE id = ?", now, id);
            record(s, admin, requestId, address, "siterules.archived", id, before.name(), new TreeMap<>());
            return new Result.Done(load(s, id, false));
        });
    }

    @Override
    public Optional<String> endForDeletedRoom(StorageSession s, UUID room, String roomName, ConsolePrincipal actor,
            String requestId, String address) {
        Optional<Row> ended = s.queryOne("DELETE FROM app.room_site_rules a USING app.site_rule_set r"
                + " WHERE a.room_id = ? AND r.organization_id = a.organization_id AND r.id = a.rule_set_id"
                + " RETURNING r.id, r.name", room);
        ended.ifPresent(r -> {
            TreeMap<String, String> details = new TreeMap<>();
            details.put("rooms_removed", "1");
            details.put("rooms", roomName);
            details.put("reason", "room_deleted");
            record(s, actor, requestId, address, "siterules.assignment_changed", r.getUuid("id"), r.getString("name"),
                    details);
        });
        return ended.map(r -> r.getString("name"));
    }

    @Override
    public Optional<String> endForDeletedBranch(StorageSession s, UUID branch, String branchName,
            ConsolePrincipal actor, String requestId, String address) {
        Optional<Row> ended = s.queryOne("DELETE FROM app.branch_site_rules a USING app.site_rule_set r"
                + " WHERE a.branch_id = ? AND r.organization_id = a.organization_id AND r.id = a.rule_set_id"
                + " RETURNING r.id, r.name", branch);
        ended.ifPresent(r -> {
            TreeMap<String, String> details = new TreeMap<>();
            details.put("level", "branch");
            details.put("target", branchName);
            details.put("change", "ended");
            details.put("reason", "branch_deleted");
            record(s, actor, requestId, address, "siterules.assignment_changed", r.getUuid("id"), r.getString("name"),
                    details);
        });
        return ended.map(r -> r.getString("name"));
    }

    @Override
    public List<String> lessonsOfDeletedRoom(StorageSession s, UUID room) {
        List<String> lessons = new ArrayList<>();
        for (Row r : s.query("SELECT l.weekday, l.starts_at::text AS starts_at, l.ends_at::text AS ends_at,"
                + " r.name FROM app.room_lesson l JOIN app.site_rule_set r ON r.organization_id = l.organization_id"
                + " AND r.id = l.rule_set_id WHERE l.room_id = ? ORDER BY l.weekday, l.starts_at", room)) {
            lessons.add(Timetables.describe(r.getInteger("weekday"), java.time.LocalTime.parse(r.getString("starts_at")),
                    java.time.LocalTime.parse(r.getString("ends_at")), r.getString("name")));
        }
        return lessons;
    }

    // ---------------------------------------------------------------- helpers

    private Details load(StorageSession s, UUID id, boolean lock) {
        Optional<Row> found = s.queryOne("SELECT id, name, draft_mode, array_to_string(draft_domains, E'\\n') AS domains,"
                + " array_to_string(draft_pages, E'\\n') AS pages, draft_app_mode,"
                + " array_to_string(draft_apps, E'\\n') AS apps, array_to_string(draft_categories, E'\\n') AS categories,"
                + " draft_changed_at, draft_changed_by_name,"
                + " current_version, created_at, archived_at, revision FROM app.site_rule_set WHERE id = ?"
                + (lock ? " FOR UPDATE" : ""), id);
        if (found.isEmpty()) {
            return null;
        }
        Row r = found.get();
        Content draft = new Content(r.getString("draft_mode"), lines(r.getString("domains")),
                lines(r.getString("pages")), r.getString("draft_app_mode"), lines(r.getString("apps")),
                lines(r.getString("categories")));
        List<Version> versions = new ArrayList<>();
        for (Row v : s.query("SELECT version, mode, array_to_string(domains, E'\\n') AS domains,"
                + " array_to_string(pages, E'\\n') AS pages, app_mode, array_to_string(apps, E'\\n') AS apps,"
                + " array_to_string(categories, E'\\n') AS categories,"
                + " published_at, published_by, published_by_name"
                + " FROM app.site_rule_version WHERE rule_set_id = ? ORDER BY version DESC", id)) {
            versions.add(new Version(v.getInteger("version"), new Content(v.getString("mode"),
                    lines(v.getString("domains")), lines(v.getString("pages")), v.getString("app_mode"),
                    lines(v.getString("apps")), lines(v.getString("categories"))), v.getInstant("published_at"),
                    v.getUuid("published_by"), v.getString("published_by_name")));
        }
        List<RoomRef> assigned = new ArrayList<>();
        for (Row a : s.query("SELECT room_id FROM app.room_site_rules WHERE rule_set_id = ?", id)) {
            assigned.add(new RoomRef(a.getUuid("room_id"), null));
        }
        Map<UUID, String> names = rooms.names(s, assigned.stream().map(RoomRef::id).toList());
        List<RoomRef> named = assigned.stream().map(x -> new RoomRef(x.id(), names.get(x.id())))
                .sorted(java.util.Comparator.comparing((RoomRef x) -> x.name() == null ? "" : x.name().toLowerCase())
                        .thenComparing(RoomRef::id))
                .toList();
        boolean published = !versions.isEmpty() && versions.get(0).content().equals(draft);
        return new Details(r.getUuid("id"), r.getString("name"), draft, published, r.getInstant("draft_changed_at"),
                r.getString("draft_changed_by_name"), r.getInteger("current_version"), List.copyOf(versions), named,
                r.getInstant("created_at"), r.getInstant("archived_at"), r.getLong("revision"));
    }

    /** Checked category ids in catalog order (map 8.6, D-263); 422 {@code categories} otherwise. */
    static List<String> categories(List<String> ids) {
        if (ids.size() > 40 || ids.stream().anyMatch(c -> c == null || SiteCategories.find(c).isEmpty())
                || new java.util.HashSet<>(ids).size() != ids.size()) {
            throw new PolicyInvalid("categories");
        }
        return SiteCategories.CATALOG.stream().map(SiteCategories.Category::id).filter(ids::contains).toList();
    }

    /**
     * Which entries a draft change added and removed, so an unpublished draft is traceable too; each list is cut to
     * the 500 characters of an audit value, with the number of entries left out.
     */
    static void changes(TreeMap<String, String> details, String field, List<String> before, List<String> after) {
        Set<String> was = new LinkedHashSet<>(before);
        Set<String> now = new LinkedHashSet<>(after);
        List<String> added = after.stream().filter(e -> !was.contains(e)).toList();
        List<String> removed = before.stream().filter(e -> !now.contains(e)).toList();
        if (!added.isEmpty()) {
            details.put(field + "_added", list(added));
        }
        if (!removed.isEmpty()) {
            details.put(field + "_removed", list(removed));
        }
    }

    static String list(List<String> entries) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < entries.size(); i++) {
            String next = (i == 0 ? "" : ", ") + entries.get(i);
            String rest = " (+" + (entries.size() - i) + " more)";
            boolean last = i == entries.size() - 1;
            if (text.length() + next.length() + (last ? 0 : " (+9999 more)".length()) > 500) {
                return text + rest;
            }
            text.append(next);
        }
        return text.toString();
    }

    private static List<String> lines(String joined) {
        return joined == null || joined.isEmpty() ? List.of() : List.copyOf(Arrays.asList(joined.split("\n")));
    }

    static String name(String value) {
        if (value == null || value.isEmpty() || value.length() > 100 || !value.equals(value.strip())
                || value.chars().anyMatch(Character::isISOControl)) {
            throw new PolicyInvalid("name");
        }
        return value;
    }

    static String mode(String value) {
        if (!MODE_BLOCK.equals(value) && !MODE_ALLOW_ONLY.equals(value)) {
            throw new PolicyInvalid("mode");
        }
        return value;
    }

    private static boolean nameUsed(StorageSession s, String name, UUID except) {
        return s.query("SELECT id FROM app.site_rule_set WHERE lower(name) = lower(?) AND archived_at IS NULL", name)
                .stream().anyMatch(r -> !r.getUuid("id").equals(except));
    }

    private void record(StorageSession s, ConsolePrincipal admin, String requestId, String address, String action,
            UUID id, String name, TreeMap<String, String> details) {
        audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, admin.actor(), admin.actorName(),
                address, action, AuditResult.SUCCESS, "site_rules", id, name, details));
    }

    private static String actorName(ConsolePrincipal admin) {
        String name = admin.actorName() == null || admin.actorName().isBlank() ? "unknown" : admin.actorName();
        return name.length() > 200 ? name.substring(0, 200) : name;
    }

    private static OrganizationId organization(ConsolePrincipal p, String permission) {
        if (p == null || p.organization() == null || !p.permissions().contains(permission)) {
            throw new IllegalStateException("site rules: not a user with " + permission);
        }
        return p.organization();
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
