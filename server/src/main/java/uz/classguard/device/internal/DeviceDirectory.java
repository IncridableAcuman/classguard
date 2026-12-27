package uz.classguard.device.internal;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;

/**
 * Reading devices of the session's organization (SRS §6.3, FR-ADM-001, FR-ADM-002, FR-MON-002).
 * <ul>
 * <li>{@code GET /api/v1/devices}: search in the name, filters state, connection, system and group; sort by name
 * (default) or last contact (newest first, never connected last); pages of 50 (at most 200) with a cursor that
 * carries the sort key and the identity, so pages neither repeat nor skip a device. The cursor holds only values for
 * placeholders; the organization always comes from the session (forced row rules).</li>
 * <li>{@code GET /api/v1/devices/{id}}: the list fields and ownership type, groups, key protection of the present
 * credential, suspected copy, possible earlier device, lifecycle times and revision. Facts, health and policy results
 * are not shown: nothing collects them before B-11.</li>
 * <li>{@code GET /api/v1/devices/{id}/events}: the device history, newest first, filters type and time.</li>
 * </ul>
 * A device of another organization is not found (404, FR-ORG-004/2).
 */
public class DeviceDirectory {

    static final int DEFAULT_PAGE = 50;
    static final int MAX_PAGE = 200;
    static final Set<String> STATES = Set.of("pending", "active", "revoked", "retired");
    static final Set<String> SYSTEMS = Set.of("linux", "windows", "macos");
    private static final Pattern EVENT_TYPE = Pattern.compile("[a-z]+(_[a-z]+)*");

    public enum Sort { NAME, LAST_SEEN }

    /**
     * {@code tag}: a device tag, exact match regardless of capital letters (map 5.16, D-248); {@code branchId}: devices
     * in rooms of the branch (map 20.2, D-250, links from the dashboard).
     */
    public record Filter(String search, String state, String connection, String os, UUID groupId, UUID roomId,
            String tag, String sort, String cursor, Integer limit, UUID branchId) {

        public Filter(String search, String state, String connection, String os, UUID groupId, UUID roomId,
                String tag, String sort, String cursor, Integer limit) {
            this(search, state, connection, os, groupId, roomId, tag, sort, cursor, limit, null);
        }

        public Filter(String search, String state, String connection, String os, UUID groupId, UUID roomId,
                String sort, String cursor, Integer limit) {
            this(search, state, connection, os, groupId, roomId, null, sort, cursor, limit);
        }

        public Filter(String search, String state, String connection, String os, UUID groupId, String sort,
                String cursor, Integer limit) {
            this(search, state, connection, os, groupId, null, null, sort, cursor, limit);
        }
    }

    /** The room of a device and its branch (classroom track C-1). */
    public record RoomRef(UUID id, String name, UUID branchId, String branchName) {
    }

    /** {@code tags}: the device's tags in their stored order (map 5.16, D-248). */
    public record Listed(UUID id, String name, String os, String connection, boolean stale, Instant lastSeen,
            String state, String agentVersion, List<String> tags, Seen seen) {

        public Listed {
            tags = tags == null ? List.of() : List.copyOf(tags);
        }

        public Listed(UUID id, String name, String os, String connection, boolean stale, Instant lastSeen,
                String state, String agentVersion, List<String> tags) {
            this(id, name, os, connection, stale, lastSeen, state, agentVersion, tags, null);
        }

        public Listed(UUID id, String name, String os, String connection, boolean stale, Instant lastSeen,
                String state, String agentVersion) {
            this(id, name, os, connection, stale, lastSeen, state, agentVersion, List.of(), null);
        }
    }

    /**
     * What the device list shows beside the device itself (map 5.17, D-273): its room with the branch, the account
     * signed in at the last report (the agent's own value, kept also while offline) and the IPv4 addresses of the last
     * inventory. Only in the list; {@code null} elsewhere.
     */
    public record Seen(RoomRef room, String sessionAccount, boolean sessionAdministrator, List<String> addresses) {
        public Seen {
            addresses = addresses == null ? List.of() : List.copyOf(addresses);
        }
    }

    /** The extra list columns of {@link Seen}, each one subquery of the device's own organization. */
    private static final String SEEN_COLUMNS = ", session_account, session_account_admin,"
            + " (SELECT json_build_object('id', r.id, 'name', r.name, 'branchId', b.id, 'branch', b.name)::text"
            + " FROM app.room_device rd JOIN app.room r ON r.organization_id = rd.organization_id AND r.id = rd.room_id"
            + " JOIN app.branch b ON b.organization_id = r.organization_id AND b.id = r.branch_id"
            + " WHERE rd.organization_id = d.organization_id AND rd.device_id = d.id) AS room_json,"
            + " (SELECT array_to_string(i.addresses, ' ') FROM app.device_inventory i"
            + " WHERE i.organization_id = d.organization_id AND i.device_id = d.id) AS address_list";

    /** A tag used in the organization and how many reached devices carry it (D-248). */
    public record TagUse(String tag, long devices) {
    }

    public record Page<T>(List<T> items, String nextCursor) {
    }

    public record GroupRef(UUID id, String name) {
    }

    public record Details(Listed device, String osVersion, String ownership, List<GroupRef> groups,
            String keyProtection, boolean suspectedCopy, UUID possibleEarlierDevice, Instant createdAt,
            Instant activatedAt, Instant revokedAt, Instant retirementRequestedAt, Instant retiredAt,
            Boolean removalConfirmed, long revision, Credential credential, RoomRef room, Session session) {

        public Details(Listed device, String osVersion, String ownership, List<GroupRef> groups,
                String keyProtection, boolean suspectedCopy, UUID possibleEarlierDevice, Instant createdAt,
                Instant activatedAt, Instant revokedAt, Instant retirementRequestedAt, Instant retiredAt,
                Boolean removalConfirmed, long revision, Credential credential, RoomRef room) {
            this(device, osVersion, ownership, groups, keyProtection, suspectedCopy, possibleEarlierDevice, createdAt,
                    activatedAt, revokedAt, retirementRequestedAt, retiredAt, removalConfirmed, revision, credential,
                    room, null);
        }

        public Details(Listed device, String osVersion, String ownership, List<GroupRef> groups,
                String keyProtection, boolean suspectedCopy, UUID possibleEarlierDevice, Instant createdAt,
                Instant activatedAt, Instant revokedAt, Instant retirementRequestedAt, Instant retiredAt,
                Boolean removalConfirmed, long revision, Credential credential) {
            this(device, osVersion, ownership, groups, keyProtection, suspectedCopy, possibleEarlierDevice, createdAt,
                    activatedAt, revokedAt, retirementRequestedAt, retiredAt, removalConfirmed, revision, credential,
                    null, null);
        }
    }

    /**
     * The account signed in now as the last heartbeat reported it, and whether it is an administrator (C-5a, D-166,
     * D-173, D-174): only the latest value, no history.
     */
    public record Session(String account, boolean administrator) {
    }

    /**
     * Metadata of the device's latest credential (SRS §7.1 DeviceCredential: public key, start, first use, end, state,
     * protection level): the key's fingerprint, never the key; state {@code valid}, {@code expired} (90 days after its
     * start, FR-AGENT-004) or {@code ended} with the reason.
     */
    public record Credential(String fingerprint, String state, Instant startedAt, Instant expiresAt,
            Instant firstUsedAt, Instant endedAt, String endReason, String keyProtection) {
    }

    public record Event(UUID id, Instant time, String type, String summary) {
    }

    public record EventFilter(String type, Instant from, Instant to, String cursor, Integer limit) {
    }

    private static final String COLUMNS = "id, name, os, os_version, agent_version, state, ownership, created_at,"
            + " activated_at, revoked_at, retirement_requested_at, retired_at, removal_confirmed, last_seen_at,"
            + " suspected_copy, earlier_device_id, revision, array_to_string(tags, '|') AS tag_list";

    private final Storage storage;
    private final Clock clock;

    public DeviceDirectory(Storage storage, Clock clock) {
        this.storage = storage;
        this.clock = clock;
    }

    public Page<Listed> list(ConsolePrincipal reader, Filter f) {
        OrganizationId organization = reader(reader);
        Instant now = now();
        Query q = query(f, now, reader);
        return storage.inOrganization(organization, Access.READ_ONLY, s -> {
            List<Row> rows = s.query(q.sql(), q.values().toArray());
            List<Listed> items = new ArrayList<>();
            for (Row r : rows.subList(0, Math.min(q.size(), rows.size()))) {
                items.add(listed(r, now));
            }
            String next = rows.size() > q.size() ? cursor(q.sort(), rows.get(q.size() - 1)) : null;
            return new Page<>(List.copyOf(items), next);
        });
    }

    /**
     * The tags of the reached devices that are not retired, each with its number of devices, by name regardless of
     * capital letters (D-248: the choices of the tag filter). At most {@value #MAX_TAG_USES}.
     */
    public List<TagUse> tags(ConsolePrincipal reader) {
        OrganizationId organization = reader(reader);
        return storage.inOrganization(organization, Access.READ_ONLY, s -> {
            StringBuilder sql = new StringBuilder("SELECT min(t) AS tag, count(DISTINCT d.id) AS devices"
                    + " FROM app.device d CROSS JOIN LATERAL unnest(d.tags) AS t WHERE d.state <> 'retired'");
            List<Object> values = new ArrayList<>();
            if (DeviceScope.limited(reader)) {
                sql.append(DeviceScope.IN_REACH);
                values.add(reader.actor());
            }
            sql.append(" GROUP BY lower(t) ORDER BY lower(t) LIMIT ").append(MAX_TAG_USES);
            return s.query(sql.toString(), values.toArray()).stream()
                    .map(r -> new TagUse(r.getString("tag"), r.getLong("devices"))).toList();
        });
    }

    /** Most tags {@link #tags} returns. */
    static final int MAX_TAG_USES = 500;

    public Optional<Details> details(ConsolePrincipal reader, UUID id) {
        OrganizationId organization = reader(reader);
        Instant now = now();
        return storage.inOrganization(organization, Access.READ_ONLY, s -> {
            Optional<Row> found = s.queryOne("SELECT " + COLUMNS + " FROM app.device WHERE id = ?", id);
            if (found.isEmpty() || !DeviceScope.reaches(s, reader, id)) {
                return Optional.empty();
            }
            Row r = found.get();
            List<GroupRef> groups = new ArrayList<>();
            // Groups belong to the whole organization (D-186): a limited reader does not see them.
            for (Row g : DeviceScope.limited(reader) ? List.<Row>of() : s.query("SELECT g.id, g.name FROM"
                    + " app.device_group_member m JOIN app.device_group g"
                    + " ON g.organization_id = m.organization_id AND g.id = m.group_id WHERE m.device_id = ?"
                    + " ORDER BY lower(g.name), g.id", id)) {
                groups.add(new GroupRef(g.getUuid("id"), g.getString("name")));
            }
            String protection = s.queryOne("SELECT key_protection FROM app.device_credential WHERE device_id = ?"
                    + " AND ended_at IS NULL ORDER BY started_at DESC, id LIMIT 1", id)
                    .map(c -> c.getString("key_protection")).orElse(null);
            Credential credential = s.queryOne("SELECT fingerprint, key_protection, started_at, first_used_at,"
                    + " ended_at, end_reason FROM app.device_credential WHERE device_id = ?"
                    + " ORDER BY started_at DESC, id LIMIT 1", id).map(c -> credential(c, now)).orElse(null);
            RoomRef room = s.queryOne("SELECT r.id, r.name, b.id AS branch_id, b.name AS branch_name"
                    + " FROM app.room_device d JOIN app.room r ON r.organization_id = d.organization_id"
                    + " AND r.id = d.room_id JOIN app.branch b ON b.organization_id = r.organization_id"
                    + " AND b.id = r.branch_id WHERE d.device_id = ?", id).map(x -> new RoomRef(x.getUuid("id"),
                    x.getString("name"), x.getUuid("branch_id"), x.getString("branch_name"))).orElse(null);
            Session session = s.queryOne("SELECT v.session_account, v.session_account_admin FROM app.device v"
                    + " WHERE v.id = ? AND v.session_account IS NOT NULL", id).map(x -> new Session(
                    x.getString("session_account"), Boolean.TRUE.equals(x.getBoolean("session_account_admin"))))
                    .orElse(null);
            UUID earlier = r.getUuid("earlier_device_id");
            if (earlier == null) {
                earlier = earlierRecord(s, id).filter(e -> DeviceScope.reaches(s, reader, e)).orElse(null);
            }
            return Optional.of(new Details(listed(r, now), r.getString("os_version"), r.getString("ownership"),
                    List.copyOf(groups), protection, Boolean.TRUE.equals(r.getBoolean("suspected_copy")),
                    earlier, r.getInstant("created_at"), r.getInstant("activated_at"),
                    r.getInstant("revoked_at"), r.getInstant("retirement_requested_at"), r.getInstant("retired_at"),
                    r.getBoolean("removal_confirmed"), r.getLong("revision"), credential, room, session));
        });
    }

    /**
     * FR-DEV-003 main flow 1 (device map 5.19): the newest older device of the organization whose inventory names the
     * same manufacturer, model and serial number. A hint only (hardware facts can be faked); nothing is inherited.
     */
    static Optional<UUID> earlierRecord(StorageSession s, UUID device) {
        return s.queryOne("SELECT o.device_id FROM app.device_inventory mine"
                + " JOIN app.device me ON me.organization_id = mine.organization_id AND me.id = mine.device_id"
                + " JOIN app.device_inventory o ON o.organization_id = mine.organization_id"
                + " AND o.serial_number = mine.serial_number AND o.device_id <> mine.device_id"
                + " AND o.manufacturer IS NOT DISTINCT FROM mine.manufacturer AND o.model IS NOT DISTINCT FROM mine.model"
                + " JOIN app.device od ON od.organization_id = o.organization_id AND od.id = o.device_id"
                + " WHERE mine.device_id = ? AND mine.serial_number IS NOT NULL AND od.created_at < me.created_at"
                + " ORDER BY od.created_at DESC, od.id LIMIT 1", device).map(x -> x.getUuid("device_id"));
    }

    /** Empty when the device does not exist in the organization. */
    public Optional<Page<Event>> events(ConsolePrincipal reader, UUID device, EventFilter f) {
        OrganizationId organization = reader(reader);
        if (f.type() != null && (f.type().length() > 40 || !EVENT_TYPE.matcher(f.type()).matches())) {
            throw new InvalidInput("type");
        }
        if (f.from() != null && f.to() != null && !f.from().isBefore(f.to())) {
            throw new InvalidInput("to");
        }
        int size = DeviceInput.limit(f.limit(), DEFAULT_PAGE, MAX_PAGE);
        StringBuilder sql = new StringBuilder("SELECT id, occurred_at, type, summary FROM app.device_event"
                + " WHERE device_id = ?");
        List<Object> values = new ArrayList<>(List.of(device));
        if (f.type() != null) {
            sql.append(" AND type = ?");
            values.add(f.type());
        }
        if (f.from() != null) {
            sql.append(" AND occurred_at >= ?");
            values.add(f.from());
        }
        if (f.to() != null) {
            sql.append(" AND occurred_at < ?");
            values.add(f.to());
        }
        if (f.cursor() != null) {
            String[] parts = DeviceInput.parts(DeviceInput.decode(f.cursor()));
            if (!parts[0].equals("e")) {
                throw new InvalidInput("cursor");
            }
            Instant time;
            try {
                time = Instant.parse(parts[1]);
            } catch (RuntimeException e) {
                throw new InvalidInput("cursor");
            }
            sql.append(" AND (occurred_at < ? OR (occurred_at = ? AND id > ?))");
            values.add(time);
            values.add(time);
            values.add(DeviceInput.uuid(parts[2], "cursor"));
        }
        sql.append(" ORDER BY occurred_at DESC, id LIMIT ?");
        values.add(size + 1);
        return storage.inOrganization(organization, Access.READ_ONLY, s -> {
            if (s.queryOne("SELECT id FROM app.device WHERE id = ?", device).isEmpty()
                    || !DeviceScope.reaches(s, reader, device)) {
                return Optional.empty();
            }
            List<Row> rows = s.query(sql.toString(), values.toArray());
            List<Event> items = new ArrayList<>();
            for (Row r : rows.subList(0, Math.min(size, rows.size()))) {
                items.add(new Event(r.getUuid("id"), r.getInstant("occurred_at"), r.getString("type"),
                        r.getString("summary")));
            }
            String next = null;
            if (rows.size() > size) {
                Event last = items.get(items.size() - 1);
                next = DeviceInput.encode("e|" + last.time() + "|" + last.id());
            }
            return Optional.of(new Page<>(List.copyOf(items), next));
        });
    }

    // ------------------------------------------------------------- list query

    record Query(String sql, List<Object> values, Sort sort, int size) {
    }

    /** Fixed SQL text with placeholders only; every value is checked before. */
    static Query query(Filter f, Instant now) {
        return query(f, now, null);
    }

    /** As {@link #query(Filter, Instant)}, limited to the devices a limited reader reaches (D-186). */
    static Query query(Filter f, Instant now, ConsolePrincipal reader) {
        int size = DeviceInput.limit(f.limit(), DEFAULT_PAGE, MAX_PAGE);
        Sort sort = sort(f.sort());
        StringBuilder sql = new StringBuilder("SELECT " + COLUMNS + SEEN_COLUMNS
                + ", lower(name) AS name_key FROM app.device d WHERE true");
        List<Object> values = new ArrayList<>();
        if (f.search() != null) {
            String search = DeviceInput.text(f.search(), 100, "search");
            // D-273: also the account signed in and the start of an IPv4 address of the last inventory.
            sql.append(" AND (strpos(lower(name), ?) > 0 OR strpos(lower(coalesce(session_account, '')), ?) > 0"
                    + " OR EXISTS (SELECT 1 FROM app.device_inventory si, unnest(si.addresses) AS a"
                    + " WHERE si.organization_id = d.organization_id AND si.device_id = d.id AND strpos(a, ?) = 1))");
            values.add(search.toLowerCase(Locale.ROOT));
            values.add(search.toLowerCase(Locale.ROOT));
            values.add(search);
        }
        if (f.state() != null) {
            if (!STATES.contains(f.state())) {
                throw new InvalidInput("state");
            }
            sql.append(" AND state = ?");
            values.add(f.state());
        }
        if (f.os() != null) {
            if (!SYSTEMS.contains(f.os())) {
                throw new InvalidInput("os");
            }
            sql.append(" AND os = ?");
            values.add(f.os());
        }
        if (f.connection() != null) {
            Connection connection = Connection.parse(f.connection());
            if (connection == null) {
                throw new InvalidInput("connection");
            }
            Instant limit = now.minus(Connection.ONLINE_LIMIT);
            switch (connection) {
                case ONLINE -> {
                    sql.append(" AND last_seen_at >= ?");
                    values.add(limit);
                }
                case OFFLINE -> {
                    sql.append(" AND last_seen_at < ?");
                    values.add(limit);
                }
                case NEVER_CONNECTED -> sql.append(" AND last_seen_at IS NULL");
                // FR-MON-002/4 is not built: no device is ever in this state, so the filter finds none.
                case CHECKING -> sql.append(" AND false");
            }
        }
        if (f.tag() != null) {
            sql.append(" AND EXISTS (SELECT 1 FROM unnest(d.tags) AS t WHERE lower(t) = ?)");
            values.add(DeviceTags.filter(f.tag()));
        }
        if (f.groupId() != null) {
            sql.append(" AND EXISTS (SELECT 1 FROM app.device_group_member m WHERE m.organization_id ="
                    + " d.organization_id AND m.device_id = d.id AND m.group_id = ?)");
            values.add(f.groupId());
        }
        if (DeviceScope.limited(reader)) {
            sql.append(DeviceScope.IN_REACH);
            values.add(reader.actor());
        }
        if (f.roomId() != null) {
            sql.append(" AND EXISTS (SELECT 1 FROM app.room_device rd WHERE rd.organization_id ="
                    + " d.organization_id AND rd.device_id = d.id AND rd.room_id = ?)");
            values.add(f.roomId());
        }
        if (f.branchId() != null) {
            sql.append(" AND EXISTS (SELECT 1 FROM app.room_device rb JOIN app.room br ON br.organization_id ="
                    + " rb.organization_id AND br.id = rb.room_id WHERE rb.organization_id = d.organization_id"
                    + " AND rb.device_id = d.id AND br.branch_id = ?)");
            values.add(f.branchId());
        }
        if (f.cursor() != null) {
            String[] parts = DeviceInput.parts(DeviceInput.decode(f.cursor()));
            UUID after = DeviceInput.uuid(parts[2], "cursor");
            if (sort == Sort.NAME && parts[0].equals("n")) {
                sql.append(" AND (lower(name), id) > (?, ?)");
                values.add(parts[1]);
                values.add(after);
            } else if (sort == Sort.LAST_SEEN && parts[0].equals("l") && parts[1].isEmpty()) {
                sql.append(" AND last_seen_at IS NULL AND id > ?");
                values.add(after);
            } else if (sort == Sort.LAST_SEEN && parts[0].equals("l")) {
                Instant seen;
                try {
                    seen = Instant.parse(parts[1]);
                } catch (RuntimeException e) {
                    throw new InvalidInput("cursor");
                }
                sql.append(" AND (last_seen_at < ? OR (last_seen_at = ? AND id > ?) OR last_seen_at IS NULL)");
                values.add(seen);
                values.add(seen);
                values.add(after);
            } else {
                throw new InvalidInput("cursor");
            }
        }
        sql.append(sort == Sort.NAME ? " ORDER BY lower(name), id" : " ORDER BY last_seen_at DESC NULLS LAST, id");
        sql.append(" LIMIT ?");
        values.add(size + 1);
        return new Query(sql.toString(), values, sort, size);
    }

    static Sort sort(String value) {
        if (value == null || value.equals("name")) {
            return Sort.NAME;
        }
        if (value.equals("lastSeen")) {
            return Sort.LAST_SEEN;
        }
        throw new InvalidInput("sort");
    }

    /** The cursor after {@code last}, for {@link DeviceExport}. */
    static String cursorOf(Sort sort, Row last) {
        return cursor(sort, last);
    }

    private static String cursor(Sort sort, Row last) {
        if (sort == Sort.NAME) {
            return DeviceInput.encode("n|" + last.getString("name_key") + "|" + last.getUuid("id"));
        }
        Instant seen = last.getInstant("last_seen_at");
        return DeviceInput.encode("l|" + (seen == null ? "" : seen.toString()) + "|" + last.getUuid("id"));
    }

    static Credential credential(Row c, Instant now) {
        Instant started = c.getInstant("started_at");
        Instant expires = started.plus(uz.classguard.device.api.DeviceRegistration.CREDENTIAL_LIFETIME);
        Instant ended = c.getInstant("ended_at");
        String state = ended != null ? "ended" : expires.isAfter(now) ? "valid" : "expired";
        return new Credential(c.getString("fingerprint"), state, started, expires, c.getInstant("first_used_at"),
                ended, c.getString("end_reason"), c.getString("key_protection"));
    }

    static Listed listed(Row r, Instant now) {
        Instant lastSeen = r.getInstant("last_seen_at");
        return new Listed(r.getUuid("id"), r.getString("name"), r.getString("os"),
                Connection.of(lastSeen, now).code(), Connection.stale(lastSeen, r.getInstant("created_at"), now),
                lastSeen, r.getString("state"), r.getString("agent_version"),
                DeviceTags.parse((String) r.values().get("tag_list")), seen(r));
    }

    private static final JsonMapper JSON = JsonMapper.builder().build();

    /** The list columns of D-273, or {@code null} for a row without them (the device page). */
    static Seen seen(Row r) {
        if (!r.values().containsKey("room_json")) {
            return null;
        }
        String room = r.getString("room_json");
        RoomRef ref = null;
        if (room != null) {
            JsonNode n = JSON.readTree(room);
            ref = new RoomRef(UUID.fromString(n.path("id").asString()), n.path("name").asString(),
                    UUID.fromString(n.path("branchId").asString()), n.path("branch").asString());
        }
        String addresses = r.getString("address_list");
        return new Seen(ref, r.getString("session_account"), Boolean.TRUE.equals(r.getBoolean("session_account_admin")),
                addresses == null || addresses.isBlank() ? List.of() : List.of(addresses.split(" ")));
    }

    private static OrganizationId reader(ConsolePrincipal p) {
        if (p == null || p.organization() == null || !p.permissions().contains("device.read")) {
            throw new IllegalStateException("device reading: not a user with device.read");
        }
        return p.organization();
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

}
