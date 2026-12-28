package uz.classguard.device.internal;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;

/**
 * Room-device API of the AI Smart Classroom (D-277; privacy line D-276: rooms, never people).
 * <ul>
 * <li>An administrator ({@code device.manage}, reaching the room) adds a sensor to a room: a people counter, an
 * environment sensor, a camera with its own counting, or a gateway. Its key {@code cgr_...} is shown once; only its
 * SHA-256 is kept. A key ends when revoked. Recorded as {@code room.sensor_created} and {@code room.sensor_revoked}.</li>
 * <li>{@code PUT /room-devices/v1/readings} with {@code Authorization: Bearer cgr_...}: numbers only (people now,
 * entries and exits since the last reading, temperature, humidity, CO2, light) and a safety event as a kind. Each kind
 * sends only its own values. The body has no field for a picture, video, face or name.</li>
 * <li>The Smart classroom overview ({@code device.read}, the rooms the reader reaches): per room the latest values,
 * the occupancy share of the capacity, today's entries and exits, the warnings and the safety events of 24 hours.
 * Values older than an hour raise no warning.</li>
 * </ul>
 */
public class RoomSensors {

    public static final String PREFIX = "cgr_";
    public static final List<String> KINDS = List.of("people_counter", "environment", "camera", "gateway");
    public static final List<String> EVENTS = List.of("fall", "unusual");
    public static final int MAX_SENSORS = 500;
    static final Duration FRESH = Duration.ofHours(1);
    static final Duration EVENT_WINDOW = Duration.ofHours(24);
    static final int KEEP_DAYS = 400;
    static final Duration KEEP_EVENTS = Duration.ofDays(90);
    /** Limits of a healthy room (D-277): CO2 above 1000 ppm warns, above 1500 is critical. */
    public static final int CO2_WARNING = 1000;
    public static final int CO2_CRITICAL = 1500;
    public static final double TEMPERATURE_MIN = 18;
    public static final double TEMPERATURE_MAX = 26;
    public static final double HUMIDITY_MIN = 30;
    public static final double HUMIDITY_MAX = 60;
    private static final SecureRandom RANDOM = new SecureRandom();

    public record Sensor(UUID id, UUID roomId, String roomName, String name, String kind, String prefix,
            Instant createdAt, String createdByName, Instant lastSeenAt, Instant revokedAt) {
    }

    /** One reading as the device sends it; every value may be absent. */
    public record Reading(String at, Integer people, Integer entries, Integer exits, Double temperature,
            Double humidity, Integer co2, Integer light, String event) {
    }

    public record Warning(String kind, String level) {
    }

    public record Event(String kind, Instant at) {
    }

    public record Condition(UUID roomId, String roomName, UUID branchId, String branchName, Integer capacity,
            Integer people, Integer occupancy, Instant peopleAt, long entriesToday, long exitsToday, Double temperature,
            Double humidity, Integer co2, Integer light, Instant environmentAt, List<Warning> warnings,
            List<Event> events, int sensors, Instant lastSeenAt) {
    }

    public sealed interface Result {
        record Created(Sensor sensor, String value) implements Result {
            @Override
            public String toString() {
                return "Created[" + sensor.id() + "]";
            }
        }

        record Done() implements Result {
        }

        record NotFound() implements Result {
        }

        record TooMany() implements Result {
        }

        record Invalid(String field) implements Result {
        }
    }

    public sealed interface Outcome {
        record Stored() implements Outcome {
        }

        record Refused() implements Outcome {
        }

        record Suspended() implements Outcome {
        }

        record Invalid(String field) implements Outcome {
        }
    }

    private final Storage storage;
    private final AuditLog audit;
    private final AuditStorageState storageState;
    private final Clock clock;

    public RoomSensors(Storage storage, AuditLog audit, AuditStorageState storageState, Clock clock) {
        this.storage = storage;
        this.audit = audit;
        this.storageState = storageState;
        this.clock = clock;
    }

    // ---------------------------------------------------------------- management

    public List<Sensor> sensors(ConsolePrincipal reader) {
        OrganizationId organization = organization(reader, "device.read");
        return storage.inOrganization(organization, Access.READ_ONLY, s -> s.query("""
                SELECT t.*, r.name AS room_name FROM app.room_sensor t
                  JOIN app.room r ON r.organization_id = t.organization_id AND r.id = t.room_id
                 ORDER BY t.revoked_at IS NOT NULL, lower(r.name), lower(t.name), t.id LIMIT 1000""").stream()
                .map(RoomSensors::sensor).filter(x -> reader.scope().reachesRoom(x.roomId())).toList());
    }

    public Result create(ConsolePrincipal admin, UUID room, String name, String kind, String requestId,
            String address) {
        OrganizationId organization = organization(admin, "device.manage");
        String trimmed = name == null ? "" : name.strip();
        if (room == null) {
            return new Result.Invalid("roomId");
        }
        if (trimmed.isEmpty() || trimmed.length() > 100 || trimmed.chars().anyMatch(Character::isISOControl)) {
            return new Result.Invalid("name");
        }
        if (kind == null || !KINDS.contains(kind)) {
            return new Result.Invalid("kind");
        }
        if (!admin.scope().reachesRoom(room)) {
            return new Result.NotFound();
        }
        storageState.refuseOrdinaryChange();
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String value = PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        UUID id = UUID.randomUUID();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Optional<Row> found = s.queryOne("SELECT name FROM app.room WHERE id = ?", room);
            if (found.isEmpty()) {
                return (Result) new Result.NotFound();
            }
            long active = s.queryOne("SELECT count(*) AS n FROM app.room_sensor WHERE revoked_at IS NULL")
                    .map(r -> r.getLong("n")).orElse(0L);
            if (active >= MAX_SENSORS) {
                return new Result.TooMany();
            }
            s.update("INSERT INTO app.room_sensor (organization_id, id, room_id, name, kind, prefix, token_hash,"
                    + " created_at, created_by_name) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)", organization, id, room,
                    trimmed, kind, value.substring(0, 10), hash(value), now, name(admin));
            TreeMap<String, String> details = new TreeMap<>();
            details.put("room_id", room.toString());
            details.put("kind", kind);
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, admin.actor(), admin.actorName(),
                    address, "room.sensor_created", AuditResult.SUCCESS, "room_sensor", id, trimmed, details));
            return new Result.Created(new Sensor(id, room, found.get().getString("name"), trimmed, kind,
                    value.substring(0, 10), now, name(admin), null, null), value);
        });
    }

    public Result revoke(ConsolePrincipal admin, UUID id, String requestId, String address) {
        OrganizationId organization = organization(admin, "device.manage");
        storageState.refuseOrdinaryChange();
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Optional<Row> found = s.queryOne("SELECT name, room_id, revoked_at FROM app.room_sensor WHERE id = ?",
                    id);
            if (found.isEmpty() || !admin.scope().reachesRoom(found.get().getUuid("room_id"))) {
                return (Result) new Result.NotFound();
            }
            if (found.get().getInstant("revoked_at") == null) {
                s.update("UPDATE app.room_sensor SET revoked_at = ?, revoked_by_name = ? WHERE id = ?", now,
                        name(admin), id);
                audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, admin.actor(),
                        admin.actorName(), address, "room.sensor_revoked", AuditResult.SUCCESS, "room_sensor", id,
                        found.get().getString("name"), new TreeMap<>()));
            }
            return new Result.Done();
        });
    }

    /** Sets or clears the capacity of a room (people it is meant for), the base of the occupancy share. */
    public Result capacity(ConsolePrincipal admin, UUID room, Integer capacity, String requestId, String address) {
        OrganizationId organization = organization(admin, "device.manage");
        if (capacity != null && (capacity < 1 || capacity > 2000)) {
            return new Result.Invalid("capacity");
        }
        if (!admin.scope().reachesRoom(room)) {
            return new Result.NotFound();
        }
        storageState.refuseOrdinaryChange();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Optional<Row> found = s.queryOne("SELECT name FROM app.room WHERE id = ?", room);
            if (found.isEmpty()) {
                return (Result) new Result.NotFound();
            }
            s.update("INSERT INTO app.room_condition (organization_id, room_id, capacity) VALUES (?, ?, ?)"
                    + " ON CONFLICT (organization_id, room_id) DO UPDATE SET capacity = excluded.capacity",
                    organization, room, capacity);
            TreeMap<String, String> details = new TreeMap<>();
            details.put("capacity", capacity == null ? "none" : capacity.toString());
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, admin.actor(), admin.actorName(),
                    address, "room.capacity_changed", AuditResult.SUCCESS, "room", room,
                    found.get().getString("name"), details));
            return new Result.Done();
        });
    }

    // ---------------------------------------------------------------- receiving

    public Outcome read(String key, Reading reading) {
        if (key == null || !key.matches("cgr_[A-Za-z0-9_-]{43}")) {
            return new Outcome.Refused();
        }
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        if (reading == null) {
            return new Outcome.Invalid("body");
        }
        Instant at;
        try {
            at = reading.at() == null ? now : Instant.parse(reading.at()).truncatedTo(ChronoUnit.MICROS);
        } catch (DateTimeParseException e) {
            return new Outcome.Invalid("at");
        }
        if (at.isBefore(now.minus(Duration.ofDays(1))) || at.isAfter(now.plus(Duration.ofMinutes(5)))) {
            return new Outcome.Invalid("at");
        }
        Optional<String> invalid = check(reading);
        if (invalid.isPresent()) {
            return new Outcome.Invalid(invalid.get());
        }
        String hash = hash(key);
        Optional<Row> found = storage.inPlatform(Access.READ_ONLY,
                s -> s.queryOne("SELECT * FROM lookup.room_sensor(?)", hash));
        if (found.isEmpty()) {
            return new Outcome.Refused();
        }
        OrganizationId organization = new OrganizationId(found.get().getUuid("organization_id"));
        UUID sensor = found.get().getUuid("sensor_id");
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            String state = s.queryOne("SELECT state FROM app.organization WHERE id = ?", organization)
                    .map(r -> r.getString("state")).orElse("");
            if (!"active".equals(state)) {
                return (Outcome) new Outcome.Suspended();
            }
            Optional<Row> row = s.queryOne("SELECT room_id, kind, last_seen_at FROM app.room_sensor WHERE id = ?"
                    + " AND revoked_at IS NULL", sensor);
            if (row.isEmpty()) {
                return new Outcome.Refused();
            }
            Optional<String> wrong = allowed(row.get().getString("kind"), reading);
            if (wrong.isPresent()) {
                return new Outcome.Invalid(wrong.get());
            }
            store(s, organization, row.get().getUuid("room_id"), sensor, at, now, reading);
            Instant seen = row.get().getInstant("last_seen_at");
            if (seen == null || seen.isBefore(now.minusSeconds(30))) {
                s.update("UPDATE app.room_sensor SET last_seen_at = greatest(?, created_at) WHERE id = ?", now,
                        sensor);
            }
            return new Outcome.Stored();
        });
    }

    static Optional<String> check(Reading r) {
        if (r.people() != null && (r.people() < 0 || r.people() > 2000)) {
            return Optional.of("people");
        }
        if (r.entries() != null && (r.entries() < 0 || r.entries() > 10000)) {
            return Optional.of("entries");
        }
        if (r.exits() != null && (r.exits() < 0 || r.exits() > 10000)) {
            return Optional.of("exits");
        }
        if (r.temperature() != null && (r.temperature().isNaN() || r.temperature() < -40 || r.temperature() > 80)) {
            return Optional.of("temperature");
        }
        if (r.humidity() != null && (r.humidity().isNaN() || r.humidity() < 0 || r.humidity() > 100)) {
            return Optional.of("humidity");
        }
        if (r.co2() != null && (r.co2() < 0 || r.co2() > 10000)) {
            return Optional.of("co2");
        }
        if (r.light() != null && (r.light() < 0 || r.light() > 200000)) {
            return Optional.of("light");
        }
        if (r.event() != null && !EVENTS.contains(r.event())) {
            return Optional.of("event");
        }
        if (r.people() == null && r.entries() == null && r.exits() == null && r.temperature() == null
                && r.humidity() == null && r.co2() == null && r.light() == null && r.event() == null) {
            return Optional.of("body");
        }
        return Optional.empty();
    }

    /** Each kind sends only its own values; a gateway may send all of them. */
    static Optional<String> allowed(String kind, Reading r) {
        boolean counts = !"environment".equals(kind);
        boolean environment = "environment".equals(kind) || "gateway".equals(kind);
        boolean events = "camera".equals(kind) || "gateway".equals(kind);
        if (!counts && r.people() != null) {
            return Optional.of("people");
        }
        if (!counts && r.entries() != null) {
            return Optional.of("entries");
        }
        if (!counts && r.exits() != null) {
            return Optional.of("exits");
        }
        if (!environment && r.temperature() != null) {
            return Optional.of("temperature");
        }
        if (!environment && r.humidity() != null) {
            return Optional.of("humidity");
        }
        if (!environment && r.co2() != null) {
            return Optional.of("co2");
        }
        if (!environment && r.light() != null) {
            return Optional.of("light");
        }
        if (!events && r.event() != null) {
            return Optional.of("event");
        }
        return Optional.empty();
    }

    private void store(StorageSession s, OrganizationId organization, UUID room, UUID sensor, Instant at,
            Instant now, Reading r) {
        s.update("INSERT INTO app.room_condition (organization_id, room_id) VALUES (?, ?) ON CONFLICT DO NOTHING",
                organization, room);
        // A late reading never replaces a newer value.
        value(s, room, "people", "people_at", r.people(), at);
        value(s, room, "temperature", "temperature_at", r.temperature(), at);
        value(s, room, "humidity", "humidity_at", r.humidity(), at);
        value(s, room, "co2", "co2_at", r.co2(), at);
        value(s, room, "light", "light_at", r.light(), at);
        LocalDate day = at.atZone(zone(s)).toLocalDate();
        int entries = r.entries() == null ? 0 : r.entries();
        int exits = r.exits() == null ? 0 : r.exits();
        if (entries > 0 || exits > 0) {
            s.update("INSERT INTO app.room_count_day AS d (organization_id, room_id, day, entries, exits)"
                    + " VALUES (?, ?, ?::date, ?, ?) ON CONFLICT (organization_id, room_id, day) DO UPDATE"
                    + " SET entries = d.entries + excluded.entries, exits = d.exits + excluded.exits",
                    organization, room, day.toString(), entries, exits);
            s.update("DELETE FROM app.room_count_day WHERE room_id = ? AND day < ?::date", room,
                    day.minusDays(KEEP_DAYS).toString());
        }
        if (r.event() != null) {
            s.update("INSERT INTO app.room_event (organization_id, id, room_id, sensor_id, kind, occurred_at,"
                    + " received_at) VALUES (?, ?, ?, ?, ?, ?, ?)", organization, UUID.randomUUID(), room, sensor,
                    r.event(), at, now);
            s.update("DELETE FROM app.room_event WHERE room_id = ? AND occurred_at < ?", room,
                    now.minus(KEEP_EVENTS));
        }
    }

    private static void value(StorageSession s, UUID room, String column, String atColumn, Object value,
            Instant at) {
        if (value != null) {
            // Storage takes no Double: a decimal travels as text and becomes numeric(4, 1) in the database.
            boolean decimal = value instanceof Double;
            s.update("UPDATE app.room_condition SET " + column + " = " + (decimal ? "?::numeric" : "?") + ", "
                    + atColumn + " = ? WHERE room_id = ? AND (" + atColumn + " IS NULL OR " + atColumn + " <= ?)",
                    decimal ? value.toString() : value, at, room, at);
        }
    }

    // ---------------------------------------------------------------- overview

    public List<Condition> conditions(ConsolePrincipal reader) {
        OrganizationId organization = organization(reader, "device.read");
        Instant now = clock.instant();
        return storage.inOrganization(organization, Access.READ_ONLY, s -> {
            ZoneId zone = zone(s);
            String today = LocalDate.now(clock.withZone(zone)).toString();
            RoomAlerts.Limits limits = RoomAlerts.limits(s);
            Map<UUID, Condition> out = new LinkedHashMap<>();
            Map<UUID, List<Event>> events = new TreeMap<>();
            for (Row e : s.query("SELECT room_id, kind, occurred_at FROM app.room_event WHERE occurred_at >= ?"
                    + " ORDER BY occurred_at DESC LIMIT 500", now.minus(EVENT_WINDOW))) {
                events.computeIfAbsent(e.getUuid("room_id"), k -> new ArrayList<>())
                        .add(new Event(e.getString("kind"), e.getInstant("occurred_at")));
            }
            for (Row r : s.query("""
                    SELECT r.id, r.name, r.branch_id, b.name AS branch_name, c.capacity, c.people, c.people_at,
                           c.temperature::text AS temperature, c.temperature_at, c.humidity::text AS humidity,
                           c.humidity_at, c.co2, c.co2_at, c.light, c.light_at,
                           coalesce(d.entries, 0) AS entries, coalesce(d.exits, 0) AS exits,
                           (SELECT count(*) FROM app.room_sensor t WHERE t.room_id = r.id AND t.revoked_at IS NULL)
                             AS sensors,
                           (SELECT max(t.last_seen_at) FROM app.room_sensor t WHERE t.room_id = r.id) AS last_seen_at
                      FROM app.room r
                      JOIN app.branch b ON b.organization_id = r.organization_id AND b.id = r.branch_id
                      LEFT JOIN app.room_condition c ON c.organization_id = r.organization_id AND c.room_id = r.id
                      LEFT JOIN app.room_count_day d ON d.organization_id = r.organization_id AND d.room_id = r.id
                           AND d.day = ?::date
                     WHERE c.room_id IS NOT NULL OR EXISTS (SELECT 1 FROM app.room_sensor t WHERE t.room_id = r.id)
                     ORDER BY lower(b.name), lower(r.name), r.id""", today)) {
                UUID room = r.getUuid("id");
                if (!reader.scope().reachesRoom(room)) {
                    continue;
                }
                Integer capacity = r.getInteger("capacity");
                Integer people = r.getInteger("people");
                Double temperature = number(r.getString("temperature"));
                Double humidity = number(r.getString("humidity"));
                Integer co2 = r.getInteger("co2");
                Instant environmentAt = latest(r.getInstant("temperature_at"), r.getInstant("humidity_at"),
                        r.getInstant("co2_at"), r.getInstant("light_at"));
                List<Event> roomEvents = events.getOrDefault(room, List.of());
                List<Warning> warnings = RoomAlerts.warnings(new RoomAlerts.Values(capacity, people,
                        r.getInstant("people_at"), co2, r.getInstant("co2_at"), temperature,
                        r.getInstant("temperature_at"), humidity, r.getInstant("humidity_at"), !roomEvents.isEmpty()),
                        limits, now);
                Integer occupancy = capacity == null || people == null ? null
                        : (int) Math.round(100.0 * people / capacity);
                out.put(room, new Condition(room, r.getString("name"), r.getUuid("branch_id"),
                        r.getString("branch_name"), capacity, people, occupancy, r.getInstant("people_at"),
                        r.getLong("entries"), r.getLong("exits"), temperature, humidity, co2, r.getInteger("light"),
                        environmentAt, warnings, roomEvents, r.getLong("sensors").intValue(),
                        r.getInstant("last_seen_at")));
            }
            return List.copyOf(out.values());
        });
    }

    // ---------------------------------------------------------------- entries and exits history (map 22.4)

    public static final List<Integer> COUNT_RANGES = List.of(7, 30, 90);

    public record DayCount(String day, long entries, long exits) {
    }

    public record RoomCount(UUID roomId, String roomName, String branchName, long entries, long exits) {
    }

    public record Counts(String from, String to, List<DayCount> byDay, List<RoomCount> byRoom) {
    }

    /** Entries and exits of the last {@code days} days of the organization's time zone, all reached rooms or one. */
    public Counts counts(ConsolePrincipal reader, int days, UUID room) {
        if (!COUNT_RANGES.contains(days)) {
            throw new IllegalArgumentException("days");
        }
        OrganizationId organization = organization(reader, "device.read");
        return storage.inOrganization(organization, Access.READ_ONLY, s -> {
            LocalDate today = LocalDate.now(clock.withZone(zone(s)));
            return counts(s, reader, today.minusDays(days - 1L), today, room);
        });
    }

    /** As {@link #counts(ConsolePrincipal, int, UUID)} between two instants (reports), in the organization's days. */
    Counts counts(ConsolePrincipal reader, Instant from, Instant to) {
        OrganizationId organization = organization(reader, "device.read");
        return storage.inOrganization(organization, Access.READ_ONLY, s -> {
            ZoneId zone = zone(s);
            return counts(s, reader, from.atZone(zone).toLocalDate(), to.atZone(zone).toLocalDate(), null);
        });
    }

    private static Counts counts(StorageSession s, ConsolePrincipal reader, LocalDate from, LocalDate to, UUID room) {
        Map<String, long[]> byDay = new LinkedHashMap<>();
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            byDay.put(d.toString(), new long[2]);
        }
        Map<UUID, RoomCount> byRoom = new LinkedHashMap<>();
        for (Row r : s.query("SELECT to_char(c.day, 'YYYY-MM-DD') AS day, c.room_id, r.name AS room_name,"
                + " b.name AS branch_name, c.entries, c.exits FROM app.room_count_day c JOIN app.room r"
                + " ON r.organization_id = c.organization_id AND r.id = c.room_id JOIN app.branch b"
                + " ON b.organization_id = r.organization_id AND b.id = r.branch_id"
                + " WHERE c.day >= ?::date AND c.day <= ?::date ORDER BY lower(b.name), lower(r.name), c.day",
                from.toString(), to.toString())) {
            UUID id = r.getUuid("room_id");
            if (!reader.scope().reachesRoom(id) || (room != null && !room.equals(id))) {
                continue;
            }
            long entries = r.getInteger("entries");
            long exits = r.getInteger("exits");
            long[] d = byDay.get(r.getString("day"));
            if (d != null) {
                d[0] += entries;
                d[1] += exits;
            }
            RoomCount old = byRoom.get(id);
            byRoom.put(id, new RoomCount(id, r.getString("room_name"), r.getString("branch_name"),
                    (old == null ? 0 : old.entries()) + entries, (old == null ? 0 : old.exits()) + exits));
        }
        List<DayCount> days = new ArrayList<>();
        byDay.forEach((d, v) -> days.add(new DayCount(d, v[0], v[1])));
        return new Counts(from.toString(), to.toString(), List.copyOf(days), List.copyOf(byRoom.values()));
    }

    // ---------------------------------------------------------------- room alerts (map 22.3, 22.5, D-283)

    public record RoomAlert(UUID id, UUID roomId, String roomName, String branchName, String kind, String level,
            Instant openedAt, Instant seenAt, Instant closedAt) {
    }

    public sealed interface LimitsChange {
        record Done(RoomAlerts.Limits limits) implements LimitsChange {
        }

        record OldRevision() implements LimitsChange {
        }

        record Invalid(String field) implements LimitsChange {
        }
    }

    /** The organization's limits of a healthy room. */
    public RoomAlerts.Limits limits(ConsolePrincipal reader) {
        OrganizationId organization = organization(reader, "device.read");
        return storage.inOrganization(organization, Access.READ_ONLY, RoomAlerts::limits);
    }

    /**
     * Replaces the limits ({@code device.manage} and the whole organization), with the revision read (0 for the
     * defaults); recorded as {@code room.alert_limits_changed}. The next alert check uses them.
     */
    public LimitsChange changeLimits(ConsolePrincipal admin, Integer co2Warning, Integer co2Critical,
            Integer temperatureMin, Integer temperatureMax, Integer humidityMin, Integer humidityMax, Long revision,
            String requestId, String address) {
        OrganizationId organization = organization(admin, "device.manage");
        if (!admin.scope().organizationWide()) {
            throw new IllegalStateException("room alerts: not organization-wide");
        }
        String field = RoomAlerts.invalid(co2Warning, co2Critical, temperatureMin, temperatureMax, humidityMin,
                humidityMax);
        if (field != null) {
            return new LimitsChange.Invalid(field);
        }
        if (revision == null || revision < 0) {
            return new LimitsChange.Invalid("revision");
        }
        storageState.refuseOrdinaryChange();
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Optional<Row> row = s.queryOne("SELECT revision FROM app.room_alert_setting FOR UPDATE");
            long current = row.map(r -> r.getLong("revision")).orElse(0L);
            if (current != revision) {
                return (LimitsChange) new LimitsChange.OldRevision();
            }
            RoomAlerts.Limits before = RoomAlerts.limits(s);
            if (row.isEmpty()) {
                s.update("INSERT INTO app.room_alert_setting (organization_id, co2_warning, co2_critical,"
                        + " temperature_min, temperature_max, humidity_min, humidity_max, changed_at, changed_by_name,"
                        + " revision) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 1)", organization, co2Warning, co2Critical,
                        temperatureMin, temperatureMax, humidityMin, humidityMax, now, name(admin));
            } else {
                s.update("UPDATE app.room_alert_setting SET co2_warning = ?, co2_critical = ?, temperature_min = ?,"
                        + " temperature_max = ?, humidity_min = ?, humidity_max = ?, changed_at = ?,"
                        + " changed_by_name = ?, revision = revision + 1", co2Warning, co2Critical, temperatureMin,
                        temperatureMax, humidityMin, humidityMax, now, name(admin));
            }
            TreeMap<String, String> details = new TreeMap<>();
            details.put("before", before.co2Warning() + "/" + before.co2Critical() + " ppm, "
                    + before.temperatureMin() + "-" + before.temperatureMax() + " C, " + before.humidityMin() + "-"
                    + before.humidityMax() + " %");
            details.put("after", co2Warning + "/" + co2Critical + " ppm, " + temperatureMin + "-" + temperatureMax
                    + " C, " + humidityMin + "-" + humidityMax + " %");
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, admin.actor(), admin.actorName(),
                    address, "room.alert_limits_changed", AuditResult.SUCCESS, "organization", organization.value(),
                    null, details));
            return new LimitsChange.Done(RoomAlerts.limits(s));
        });
    }

    /** Room alerts in rooms the reader reaches: open ones, or those closed in the last 7 days; at most 500. */
    public List<RoomAlert> alerts(ConsolePrincipal reader, boolean open) {
        OrganizationId organization = organization(reader, "device.read");
        Instant since = clock.instant().minus(Duration.ofDays(7));
        return storage.inOrganization(organization, Access.READ_ONLY, s -> s.query("SELECT a.*, r.name AS room_name,"
                + " b.name AS branch_name FROM app.room_alert a JOIN app.room r ON r.organization_id ="
                + " a.organization_id AND r.id = a.room_id JOIN app.branch b ON b.organization_id = r.organization_id"
                + " AND b.id = r.branch_id WHERE " + (open ? "a.closed_at IS NULL" : "a.closed_at >= ?")
                + " ORDER BY " + (open ? "a.level = 'critical' DESC, a.opened_at DESC" : "a.closed_at DESC")
                + ", a.id LIMIT 2000", open ? new Object[0] : new Object[] {since}).stream()
                .filter(r -> reader.scope().reachesRoom(r.getUuid("room_id"))).limit(500)
                .map(r -> new RoomAlert(r.getUuid("id"), r.getUuid("room_id"), r.getString("room_name"),
                        r.getString("branch_name"), r.getString("kind"), r.getString("level"),
                        r.getInstant("opened_at"), r.getInstant("seen_at"), r.getInstant("closed_at")))
                .toList());
    }

    // ---------------------------------------------------------------- helpers

    private static boolean fresh(Instant at, Instant now) {
        return at != null && !at.isBefore(now.minus(FRESH));
    }

    private static Instant latest(Instant... values) {
        Instant best = null;
        for (Instant v : values) {
            if (v != null && (best == null || v.isAfter(best))) {
                best = v;
            }
        }
        return best;
    }

    private static Double number(String value) {
        return value == null ? null : Double.valueOf(value);
    }

    private static ZoneId zone(StorageSession s) {
        String zone = s.queryOne("SELECT time_zone FROM app.timetable_setting").map(r -> r.getString("time_zone"))
                .orElse("Asia/Tashkent");
        try {
            return ZoneId.of(zone);
        } catch (DateTimeException e) {
            return ZoneId.of("Asia/Tashkent");
        }
    }

    private static Sensor sensor(Row r) {
        return new Sensor(r.getUuid("id"), r.getUuid("room_id"), r.getString("room_name"), r.getString("name"),
                r.getString("kind"), r.getString("prefix"), r.getInstant("created_at"), r.getString("created_by_name"),
                r.getInstant("last_seen_at"), r.getInstant("revoked_at"));
    }

    private static String name(ConsolePrincipal p) {
        return p.actorName() == null || p.actorName().isBlank() ? "User" : p.actorName();
    }

    static String hash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    private static OrganizationId organization(ConsolePrincipal p, String permission) {
        if (p == null || p.organization() == null || !p.permissions().contains(permission)) {
            throw new IllegalStateException("room sensors: not a user with " + permission);
        }
        return p.organization();
    }
}
