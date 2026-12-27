package uz.classguard.policy.internal;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import uz.classguard.device.api.AgentIdentity;
import uz.classguard.device.api.RoomReach;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.RulesSigningKey;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;

/**
 * The effective rules of a device (classroom track C-4, D-178), computed and signed by the server. The content holds
 * everything the agent needs to decide by itself, also offline: the room, the organization's time zone, the published
 * version of the room's rule set (outside lessons), the lessons with the published version of their rule set, and the
 * mode, domains and pages of each version used. A device in no room gets a document without rules.
 * <ul>
 * <li>{@code checksum}: SHA-256 (hex) of the canonical JSON of the content; it changes exactly when what the device must
 * apply changes, and serves as the ETag of the agent route (304 when unchanged).</li>
 * <li>The signed document is the content plus {@code checksum} and {@code issuedAt}, written as canonical JSON
 * ({@link CanonicalJson}); the Ed25519 signature covers exactly these bytes, which are sent as base64 so nothing
 * re-encodes them. The agent verifies the signature with the public key of its installation and refuses a document
 * older than the one it applied ({@code issuedAt}).</li>
 * </ul>
 * Rule versions never change (0022), so a version key {@code <set id>/<version>} names one content forever.
 * <p>
 * Map section 7 (D-196 to D-199): the set outside lessons comes from the nearest level ({@link RuleLevels}): the
 * device's exception, its group with the highest priority, its room, its branch, the organization; {@code source}
 * names that level. A device exception gets no lessons (it wins also during lessons).
 * <p>
 * D-240: {@code settings} carries the effective device settings ({@link EffectiveSettings}: firewall, screen-lock
 * time, each with its winning value and source policies), so policies reach the agent with the rules.
 */
public class EffectiveRules implements uz.classguard.device.api.RulesChecksum {

    public static final int FORMAT = 1;

    /**
     * The console's view: the content, its checksum, the key the agent would see (null without one), and what the
     * agent last reported as applied (null before it did).
     */
    public record Preview(Map<String, Object> content, String checksum, String keyId, String appliedChecksum,
            java.time.Instant appliedAt, RuleLevels.Resolution resolution) {
    }

    /** One computer in the compliance view (map 7.19). */
    public record ComplianceDevice(UUID device, String name, String state, UUID room, String roomName, UUID branch,
            String branchName, java.time.Instant lastSeen, boolean online, RulesState rules,
            java.time.Instant appliedAt, RuleLevels.Assignment source) {
    }

    /** Every computer that can receive rules, as far as the reader reaches, with the database time. */
    public record Compliance(java.time.Instant serverTime, List<ComplianceDevice> devices) {
    }

    /** How far a computer's applied rules are (C-6). */
    public enum RulesState {
        /** The applied checksum is the current one. */
        CURRENT,
        /** The computer applies older rules. */
        OUTDATED,
        /** The computer has reported no applied rules yet. */
        WAITING,
        /** The server signs no rules (no key): nothing is delivered. */
        UNSIGNED
    }

    /** One computer of a room as the live view shows it. */
    public record LiveDevice(UUID device, String name, String state, java.time.Instant lastSeen, boolean online,
            String sessionAccount, Boolean sessionAccountAdmin, RulesState rules, java.time.Instant appliedAt) {
    }

    /** A room's computers now, with the database time they were judged at. */
    public record Live(java.time.Instant serverTime, List<LiveDevice> devices) {
    }

    /** A device counts as online up to 90 s after its last heartbeat (D-157, as the device list). */
    static final java.time.Duration ONLINE_LIMIT = java.time.Duration.ofSeconds(90);

    public sealed interface Delivery {
        record Signed(byte[] document, byte[] signature, String keyId, String checksum) implements Delivery {
        }

        record NotModified(String checksum) implements Delivery {
        }

        record Refused() implements Delivery {
        }

        record Suspended() implements Delivery {
        }

        /** The device is a suspected copy (FR-DEV-003): no new rules until it is revoked. */
        record Withheld() implements Delivery {
        }

        /** No signing key is configured: rules are not delivered unsigned. */
        record Unavailable() implements Delivery {
        }
    }

    private final Storage storage;
    private final RoomReach rooms;
    private final uz.classguard.device.api.GroupReach groups;
    private final AgentIdentity agents;
    private final RulesSigningKey key;
    private final Clock clock;
    private final java.util.function.Supplier<Map<String, SiteCategories.Ready>> categoryLists;

    public EffectiveRules(Storage storage, RoomReach rooms, uz.classguard.device.api.GroupReach groups,
            AgentIdentity agents, RulesSigningKey key, Clock clock) {
        this(storage, rooms, groups, agents, key, clock, Map::of);
    }

    /** With the site category lists that exist (map 8.6, D-263), read from the platform outside the transaction. */
    public EffectiveRules(Storage storage, RoomReach rooms, uz.classguard.device.api.GroupReach groups,
            AgentIdentity agents, RulesSigningKey key, Clock clock,
            java.util.function.Supplier<Map<String, SiteCategories.Ready>> categoryLists) {
        this.categoryLists = categoryLists;
        this.storage = storage;
        this.rooms = rooms;
        this.groups = groups;
        this.agents = agents;
        this.key = key;
        this.clock = clock;
    }

    /** What a device of the organization gets now, for the console ({@code policy.read}); empty for an unknown device. */
    public Optional<Preview> preview(ConsolePrincipal reader, UUID device) {
        if (reader == null || reader.organization() == null || !reader.permissions().contains("policy.read")) {
            throw new IllegalStateException("effective rules: not a user with policy.read");
        }
        OrganizationId organization = reader.organization();
        // D-186: a limited reader sees the rules of a device only while it is in a room the reader reaches.
        return storage.inOrganization(organization, Access.READ_ONLY, s -> rooms.placement(s, device)
                .filter(p -> RuleLevels.reaches(reader, p)).map(p -> {
            RuleLevels.Snapshot snap = RuleLevels.Snapshot.load(s, groups);
            RuleLevels.Resolution resolution = snap.resolve(s, p);
            Map<String, Object> content = keyed(content(s, organization, p, resolution));
            return new Preview(content, checksum(content), key.available() ? key.keyId() : null,
                    p.appliedChecksum(), p.appliedAt(), resolution);
        }));
    }

    /**
     * The computers of a room now (C-6, {@code device.read}): online, account signed in and whether the rules they
     * apply are the current ones. Empty for a room that does not exist or that a limited reader does not reach (D-186).
     */
    public Optional<Live> live(ConsolePrincipal reader, UUID room) {
        if (reader == null || reader.organization() == null || !reader.permissions().contains("device.read")) {
            throw new IllegalStateException("effective rules: not a user with device.read");
        }
        if (!reader.scope().organizationWide() && !reader.scope().reachesRoom(room)) {
            return Optional.empty();
        }
        OrganizationId organization = reader.organization();
        return storage.inOrganization(organization, Access.READ_ONLY, s -> {
            if (rooms.names(s, List.of(room)).isEmpty()) {
                return Optional.<Live>empty();
            }
            java.time.Instant now = s.queryOne("SELECT now() AS now").map(r -> r.getInstant("now"))
                    .orElseThrow(() -> new IllegalStateException("live: no database time"));
            List<LiveDevice> devices = new ArrayList<>();
            RuleLevels.Snapshot snap = RuleLevels.Snapshot.load(s, groups);
            for (RoomReach.Placement p : rooms.inRoom(s, room)) {
                RulesState state = state(s, organization, p, snap.resolve(s, p));
                boolean online = p.lastSeen() != null && !p.lastSeen().plus(ONLINE_LIMIT).isBefore(now);
                devices.add(new LiveDevice(p.device(), p.deviceName(), p.state(), p.lastSeen(), online,
                        p.sessionAccount(), p.sessionAccountAdmin(), state, p.appliedAt()));
            }
            return Optional.of(new Live(now, devices));
        });
    }

    /**
     * The compliance view (map 7.19, {@code policy.read}): every computer that can still receive rules (pending or
     * active) and whether it applies the current ones, optionally of one branch or room. A limited reader sees only
     * computers in rooms of its scope (D-186).
     */
    public Compliance compliance(ConsolePrincipal reader, UUID branch, UUID room) {
        if (reader == null || reader.organization() == null || !reader.permissions().contains("policy.read")) {
            throw new IllegalStateException("effective rules: not a user with policy.read");
        }
        OrganizationId organization = reader.organization();
        return storage.inOrganization(organization, Access.READ_ONLY, s -> compliance(s, organization,
                p -> RuleLevels.reaches(reader, p) && (branch == null || branch.equals(p.branch()))
                        && (room == null || room.equals(p.room()))));
    }

    /**
     * Compliance of the devices that pass the filter, in the caller's transaction (also for the daily history of the
     * dashboard, D-211, where the filter takes every device).
     */
    public Compliance compliance(StorageSession s, OrganizationId organization,
            java.util.function.Predicate<RoomReach.Placement> filter) {
        {
            java.time.Instant now = s.queryOne("SELECT now() AS now").map(r -> r.getInstant("now"))
                    .orElseThrow(() -> new IllegalStateException("compliance: no database time"));
            RuleLevels.Snapshot snap = RuleLevels.Snapshot.load(s, groups);
            Map<UUID, java.util.Set<UUID>> memberships = snap.group.isEmpty() ? Map.of() : groups.memberships(s);
            List<ComplianceDevice> devices = new ArrayList<>();
            for (RoomReach.Placement p : rooms.receiving(s)) {
                if (!filter.test(p)) {
                    continue;
                }
                RuleLevels.Resolution resolution = snap.resolve(p, memberships.getOrDefault(p.device(),
                        java.util.Set.of()));
                RulesState state = state(s, organization, p, resolution);
                boolean online = p.lastSeen() != null && !p.lastSeen().plus(ONLINE_LIMIT).isBefore(now);
                devices.add(new ComplianceDevice(p.device(), p.deviceName(), p.state(), p.room(), p.roomName(),
                        p.branch(), p.branchName(), p.lastSeen(), online, state, p.appliedAt(), resolution.winner()));
            }
            return new Compliance(now, List.copyOf(devices));
        }
    }

    private RulesState state(StorageSession s, OrganizationId organization, RoomReach.Placement p,
            RuleLevels.Resolution resolution) {
        if (!key.available()) {
            return RulesState.UNSIGNED;
        }
        if (p.appliedChecksum() == null) {
            return RulesState.WAITING;
        }
        return p.appliedChecksum().equals(checksum(keyed(content(s, organization, p, resolution))))
                ? RulesState.CURRENT : RulesState.OUTDATED;
    }

    /** The content of a device's rules now, in the caller's transaction. */
    Map<String, Object> content(StorageSession s, OrganizationId organization, RoomReach.Placement p) {
        return keyed(content(s, organization, p, RuleLevels.Snapshot.load(s, groups).resolve(s, p)));
    }

    /**
     * Map 7.17 (D-249): during a key change the content also announces the next key, so it is signed by the current
     * key and part of the checksum: every agent fetches it once, and a device that applied it has learnt the key.
     */
    Map<String, Object> keyed(Map<String, Object> plain) {
        Map<String, Object> content = withCategoryLists(plain);
        if (!key.available() || key.nextKeyId() == null) {
            return content;
        }
        Map<String, Object> next = new TreeMap<>();
        next.put("keyId", key.nextKeyId());
        next.put("publicKey", java.util.Base64.getEncoder().encodeToString(key.nextPublicKey()));
        Map<String, Object> keyed = new TreeMap<>(content);
        keyed.put("nextKey", next);
        return keyed;
    }

    /**
     * Map 8.6 (D-263): for every category a rule set of the document names and that has a list, the list's SHA-256 and
     * count ({@code categoryLists}), so the agent downloads it and checks what it got. Absent without categories.
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> withCategoryLists(Map<String, Object> content) {
        Object sets = content.get("ruleSets");
        if (!(sets instanceof Map<?, ?> all)) {
            return content;
        }
        java.util.TreeSet<String> named = new java.util.TreeSet<>();
        for (Object set : all.values()) {
            if (set instanceof Map<?, ?> m && m.get("categories") instanceof List<?> list) {
                list.forEach(c -> named.add(String.valueOf(c)));
            }
        }
        if (named.isEmpty()) {
            return content;
        }
        Map<String, SiteCategories.Ready> ready = categoryLists.get();
        Map<String, Object> lists = new TreeMap<>();
        for (String c : named) {
            SiteCategories.Ready r = ready.get(c);
            if (r != null) {
                Map<String, Object> l = new TreeMap<>();
                l.put("sha256", r.sha256());
                l.put("count", r.domains());
                lists.put(c, l);
            }
        }
        if (lists.isEmpty()) {
            return content;
        }
        Map<String, Object> with = new TreeMap<>(content);
        with.put("categoryLists", lists);
        return with;
    }

    /** For the heartbeat: the checksum the device would get now, or empty while no signing key is configured. */
    @Override
    public Optional<String> current(StorageSession s, OrganizationId organization, UUID device) {
        if (!key.available()) {
            return Optional.empty();
        }
        return rooms.placement(s, device).map(p -> checksum(content(s, organization, p)));
    }

    /**
     * The signed rules for the agent of the connection; {@code knownChecksum} is the ETag the agent sent (If-None-Match).
     */
    public Delivery deliver(Object connectionCertificates, String knownChecksum) {
        return deliver(connectionCertificates, knownChecksum, null);
    }

    /**
     * As {@link #deliver(Object, String)}; {@code trustedKeys} is the header ClassGuard-Rules-Keys of the agent: the
     * ids of the rules keys it trusts, kept per device for the key change (map 7.17, D-249).
     */
    public Delivery deliver(Object connectionCertificates, String knownChecksum, String trustedKeys) {
        Optional<AgentIdentity.Claim> claim = agents.claim(connectionCertificates);
        if (claim.isEmpty()) {
            return new Delivery.Refused();
        }
        return storage.inOrganization(claim.get().organization(), Access.READ_WRITE, s -> {
            AgentIdentity.Check check = agents.check(s, claim.get(), false);
            if (check instanceof AgentIdentity.Check.Suspended) {
                return new Delivery.Suspended();
            }
            if (!(check instanceof AgentIdentity.Check.Valid valid)) {
                return new Delivery.Refused();
            }
            if (valid.suspectedCopy()) {
                return new Delivery.Withheld();
            }
            RulesKeyChange.record(s, claim.get().organization(), claim.get().device(), trustedKeys,
                    clock.instant().truncatedTo(ChronoUnit.MICROS));
            if (!key.available()) {
                return new Delivery.Unavailable();
            }
            Optional<RoomReach.Placement> placement = rooms.placement(s, claim.get().device());
            if (placement.isEmpty()) {
                return new Delivery.Refused();
            }
            Map<String, Object> content = content(s, claim.get().organization(), placement.get());
            String checksum = checksum(content);
            if (checksum.equals(knownChecksum)) {
                return new Delivery.NotModified(checksum);
            }
            Map<String, Object> document = new TreeMap<>(content);
            document.put("checksum", checksum);
            document.put("issuedAt", clock.instant().truncatedTo(ChronoUnit.MILLIS).toString());
            byte[] bytes = CanonicalJson.bytes(document);
            return new Delivery.Signed(bytes, key.sign(bytes), key.keyId(), checksum);
        });
    }

    /**
     * The content of the rules of a device (without time of issue), from the device's resolution (map section 7).
     */
    static Map<String, Object> content(StorageSession s, OrganizationId organization, RoomReach.Placement placement,
            RuleLevels.Resolution resolution) {
        Map<String, Object> content = new TreeMap<>();
        content.put("format", FORMAT);
        content.put("organizationId", organization.value().toString());
        content.put("deviceId", placement.device().toString());
        content.put("timeZone", Timetables.zoneOf(s));
        Map<String, Object> sets = new TreeMap<>();
        String outside = null;
        List<Object> lessons = List.of();
        if (placement.room() == null) {
            content.put("room", null);
        } else {
            Map<String, Object> room = new LinkedHashMap<>();
            room.put("id", placement.room().toString());
            room.put("name", placement.roomName());
            content.put("room", room);
        }
        RuleLevels.Assignment winner = resolution.winner();
        if (winner != null) {
            outside = put(sets, s, winner.set());
            Map<String, Object> source = new TreeMap<>();
            source.put("level", winner.level().key());
            source.put("id", winner.target() == null ? null : winner.target().toString());
            source.put("name", winner.targetName());
            content.put("source", source);
        } else {
            content.put("source", null);
        }
        if (resolution.lessonsApply()) {
            String versions = " JOIN app.site_rule_set s ON s.organization_id = x.organization_id AND s.id = x.rule_set_id"
                    + " JOIN app.site_rule_version v ON v.organization_id = s.organization_id AND v.rule_set_id = s.id"
                    + " AND v.version = s.current_version";
            String columns = "s.id AS set_id, s.name AS set_name, v.version, v.mode, array_to_string(v.domains, E'\\n')"
                    + " AS domains, array_to_string(v.pages, E'\\n') AS pages, v.app_mode,"
                    + " array_to_string(v.apps, E'\\n') AS apps, array_to_string(v.categories, E'\\n') AS categories";
            List<Object> found = new ArrayList<>();
            for (Row r : s.query("SELECT x.weekday, x.starts_at::text AS starts_at, x.ends_at::text AS ends_at, "
                    + columns + " FROM app.room_lesson x" + versions + " WHERE x.room_id = ?"
                    + " ORDER BY x.weekday, x.starts_at", placement.room())) {
                Map<String, Object> lesson = new TreeMap<>();
                lesson.put("weekday", r.getInteger("weekday"));
                lesson.put("start", r.getString("starts_at").substring(0, 5));
                lesson.put("end", r.getString("ends_at").substring(0, 5));
                lesson.put("ruleSet", put(sets, r));
                found.add(lesson);
            }
            lessons = found;
        }
        content.put("outsideLessons", outside);
        content.put("lessons", lessons);
        content.put("ruleSets", sets);
        // D-240: the effective device settings travel in the same signed document (FR-POL-003); older agents ignore
        // the field. Absent settings are not managed.
        content.put("settings", EffectiveSettings.document(EffectiveSettings.of(s, placement.device())));
        // Map 8.13 (D-261): the agent runs its DNS filter; only written when on, so documents without it keep their
        // checksum.
        if (WebBlocks.dnsFilter(s)) {
            content.put("dnsFilter", true);
        }
        // D-275: a bell computer gets the ring times of its room; only written when it rings.
        Map<String, Object> bell = SmartBell.content(s, placement.device(), placement.room());
        if (bell != null) {
            content.put("bell", bell);
        }
        return content;
    }

    /** Puts the content of a set's current version into {@code sets} and gives its key. */
    private static String put(Map<String, Object> sets, StorageSession s, RuleLevels.SetRef ref) {
        if (sets.containsKey(ref.key())) {
            return ref.key();
        }
        Row r = s.queryOne("SELECT s.id AS set_id, s.name AS set_name, v.version, v.mode,"
                + " array_to_string(v.domains, E'\\n') AS domains, array_to_string(v.pages, E'\\n') AS pages,"
                + " v.app_mode, array_to_string(v.apps, E'\\n') AS apps,"
                + " array_to_string(v.categories, E'\\n') AS categories"
                + " FROM app.site_rule_set s JOIN app.site_rule_version v ON v.organization_id = s.organization_id"
                + " AND v.rule_set_id = s.id AND v.version = ? WHERE s.id = ?", ref.version(), ref.id())
                .orElseThrow(() -> new IllegalStateException("effective rules: version " + ref.key() + " missing"));
        return put(sets, r);
    }

    private static String put(Map<String, Object> sets, Row r) {
        String id = r.getUuid("set_id") + "/" + r.getInteger("version");
        Map<String, Object> set = new TreeMap<>();
        set.put("name", r.getString("set_name"));
        set.put("mode", r.getString("mode"));
        set.put("domains", lines(r.getString("domains")));
        set.put("pages", lines(r.getString("pages")));
        // D-257: program rules only when the set has them, so the checksum of a set without them does not change.
        String appMode = r.getString("app_mode");
        if (appMode != null && !AppEntries.MODE_OFF.equals(appMode)) {
            set.put("appMode", appMode);
            set.put("apps", lines(r.getString("apps")));
        }
        // Map 8.6 (D-263): site categories only when the set has some, for the agent's DNS filter.
        List<Object> categories = lines(r.getString("categories"));
        if (!categories.isEmpty()) {
            set.put("categories", categories);
        }
        sets.put(id, set);
        return id;
    }

    private static List<Object> lines(String joined) {
        return joined == null || joined.isEmpty() ? List.of() : List.copyOf(Arrays.asList((Object[]) joined.split("\n")));
    }

    static String checksum(Map<String, Object> content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(CanonicalJson.bytes(content)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
