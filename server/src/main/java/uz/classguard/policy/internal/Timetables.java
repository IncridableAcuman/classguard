package uz.classguard.policy.internal;

import java.time.Clock;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.regex.Pattern;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.device.api.RoomReach;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;

/**
 * Lesson timetables (classroom track C-3, D-168; {@code docs/product/CLASSROOM_TRACK.md}). Reading needs
 * {@code policy.read}, changes {@code policy.manage}.
 * <ul>
 * <li>A room has one weekly timetable: lessons with an ISO weekday (1 = Monday), a start and an end in minutes of the
 * organization's time zone (no lesson crosses midnight) and the website rule set that applies during the lesson. Outside
 * lessons the rule set assigned to the room (C-2) applies, or none.</li>
 * <li>The timetable is replaced as a whole with its revision (0 for a room without one); lessons of one day may touch
 * but not overlap; at most {@value #MAX_LESSONS} lessons. A lesson's rule set must exist, not be archived and have a
 * published version (the computer needs a version to apply).</li>
 * <li>The organization has one time zone, {@value #DEFAULT_ZONE} until it is set.</li>
 * <li>{@link #now} says which rule set applies in a room at a moment and until when; the computers evaluate the same
 * timetable themselves (C-4, C-5b), so it also works offline.</li>
 * </ul>
 * Lock order of a replacement: the rule sets (FOR SHARE, by id), then the room, then the timetable row; an assignment
 * (C-2) locks its set before the room, and archiving a set locks it before reading its lessons, so no cycle can form.
 */
public class Timetables {

    public static final int MAX_LESSONS = 200;
    public static final String DEFAULT_ZONE = "Asia/Tashkent";
    private static final Pattern TIME = Pattern.compile("([01]\\d|2[0-3]):[0-5]\\d");
    private static final Pattern ZONE = Pattern.compile("[A-Za-z][A-Za-z0-9_+-]*(/[A-Za-z0-9_+-]+){0,2}");
    private static final String[] DAYS = {"", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"};

    public record Ref(UUID id, String name) {
    }

    public record Lesson(UUID id, int weekday, LocalTime start, LocalTime end, Ref ruleSet) {
    }

    /** What applies now: the rule set (or none), the lesson if one is running, and until when (or null). */
    public record Now(Ref ruleSet, UUID lesson, LocalTime until) {
    }

    public record Timetable(UUID roomId, String roomName, String timeZone, Ref outsideLessons, List<Lesson> lessons,
            long revision, Now now) {
    }

    public record NewLesson(Integer weekday, String start, String end, UUID ruleSetId) {
    }

    public record Zone(String timeZone, long revision) {
    }

    public sealed interface Result {
        record Done(Timetable timetable) implements Result {
        }

        record ZoneDone(Zone zone) implements Result {
        }

        record NotFound() implements Result {
        }

        record OldRevision() implements Result {
        }

        record Invalid(String field) implements Result {
        }

        /** A lesson names a rule set without a published version. */
        record NotPublished(String field) implements Result {
        }
    }

    private final Storage storage;
    private final AuditLog audit;
    private final AuditStorageState storageState;
    private final RoomReach rooms;
    private final Clock clock;

    public Timetables(Storage storage, AuditLog audit, AuditStorageState storageState, RoomReach rooms, Clock clock) {
        this.storage = storage;
        this.audit = audit;
        this.storageState = storageState;
        this.rooms = rooms;
        this.clock = clock;
    }

    public Optional<Timetable> timetable(ConsolePrincipal reader, UUID room) {
        OrganizationId organization = organization(reader, "policy.read");
        if (!reader.scope().reachesRoom(room)) {
            return Optional.empty();
        }
        return storage.inOrganization(organization, Access.READ_ONLY, s -> Optional.ofNullable(load(s, room)));
    }

    public Zone zone(ConsolePrincipal reader) {
        OrganizationId organization = organization(reader, "policy.read");
        return storage.inOrganization(organization, Access.READ_ONLY, s -> zone(s, false));
    }

    public Result replace(ConsolePrincipal admin, UUID room, List<NewLesson> lessons, Long revision, String requestId,
            String address) {
        OrganizationId organization = organization(admin, "policy.manage");
        if (revision == null || revision < 0) {
            throw new PolicyInvalid("revision");
        }
        List<Checked> wanted = check(lessons);
        if (!admin.scope().reachesRoom(room)) {
            return new Result.NotFound();
        }
        storageState.refuseOrdinaryChange();
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            TreeSet<UUID> sets = new TreeSet<>();
            wanted.forEach(l -> sets.add(l.ruleSet()));
            Map<UUID, Row> found = new HashMap<>();
            if (!sets.isEmpty()) {
                List<UUID> ids = new ArrayList<>(sets);
                for (Row r : s.query("SELECT id, name, current_version, archived_at FROM app.site_rule_set WHERE id IN ("
                        + String.join(", ", Collections.nCopies(ids.size(), "?")) + ") ORDER BY id FOR SHARE",
                        ids.toArray())) {
                    found.put(r.getUuid("id"), r);
                }
            }
            for (Checked l : wanted) {
                Row set = found.get(l.ruleSet());
                if (set == null || set.getInstant("archived_at") != null) {
                    return new Result.Invalid("lessons[" + l.position() + "].ruleSetId");
                }
                if (set.getInteger("current_version") == null) {
                    return new Result.NotPublished("lessons[" + l.position() + "].ruleSetId");
                }
            }
            Map<UUID, String> room0 = rooms.lockExisting(s, List.of(room));
            if (room0.isEmpty()) {
                return new Result.NotFound();
            }
            Optional<Row> row = s.queryOne("SELECT revision FROM app.room_timetable WHERE room_id = ? FOR UPDATE", room);
            long current = row.map(r -> r.getLong("revision")).orElse(0L);
            if (current != revision) {
                return new Result.OldRevision();
            }
            Timetable before = load(s, room);
            List<String> was = before.lessons().stream()
                    .map(l -> describe(l.weekday(), l.start(), l.end(), l.ruleSet().name())).toList();
            List<String> will = wanted.stream().map(l -> describe(l.weekday(), l.start(), l.end(),
                    found.get(l.ruleSet()).getString("name"))).toList();
            List<String> wasKeys = before.lessons().stream()
                    .map(l -> l.weekday() + " " + l.start() + " " + l.end() + " " + l.ruleSet().id()).toList();
            List<String> willKeys = wanted.stream()
                    .map(l -> l.weekday() + " " + l.start() + " " + l.end() + " " + l.ruleSet()).toList();
            if (wasKeys.equals(willKeys)) {
                return new Result.Done(before);
            }
            s.update("DELETE FROM app.room_lesson WHERE room_id = ?", room);
            if (row.isEmpty()) {
                s.update("INSERT INTO app.room_timetable (organization_id, room_id, changed_at, changed_by_name, revision)"
                        + " VALUES (?, ?, ?, ?, 1)", organization, room, now, actorName(admin));
            } else {
                s.update("UPDATE app.room_timetable SET changed_at = ?, changed_by_name = ?, revision = ? WHERE room_id = ?",
                        now, actorName(admin), current + 1, room);
            }
            for (Checked l : wanted) {
                s.update("INSERT INTO app.room_lesson (organization_id, id, room_id, weekday, starts_at, ends_at, rule_set_id)"
                        + " VALUES (?, ?, ?, ?, ?::time, ?::time, ?)", organization, UUID.randomUUID(), room, l.weekday(),
                        l.start().toString(), l.end().toString(), l.ruleSet());
            }
            TreeMap<String, String> details = new TreeMap<>();
            details.put("lessons_before", Integer.toString(was.size()));
            details.put("lessons_after", Integer.toString(will.size()));
            if (!will.isEmpty()) {
                details.put("lessons", SiteRules.list(will));
            }
            // What changed, so a removed lesson stays traceable (each description counted as often as it occurs).
            List<String> removed = new ArrayList<>(was);
            will.forEach(removed::remove);
            List<String> added = new ArrayList<>(will);
            was.forEach(added::remove);
            if (!removed.isEmpty()) {
                details.put("lessons_removed", SiteRules.list(removed));
            }
            if (!added.isEmpty()) {
                details.put("lessons_added", SiteRules.list(added));
            }
            record(s, admin, requestId, address, "timetable.changed", "room", room, room0.get(room), details);
            return new Result.Done(load(s, room));
        });
    }

    public Result changeZone(ConsolePrincipal admin, String timeZone, Long revision, String requestId, String address) {
        OrganizationId organization = organization(admin, "policy.manage");
        if (revision == null || revision < 0) {
            throw new PolicyInvalid("revision");
        }
        String zone = zone(timeZone);
        storageState.refuseOrdinaryChange();
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Zone before = zone(s, true);
            if (before.revision() != revision) {
                return new Result.OldRevision();
            }
            if (before.timeZone().equals(zone)) {
                return new Result.ZoneDone(before);
            }
            if (before.revision() == 0) {
                // No row yet, so FOR UPDATE locked nothing: a parallel first setting may have inserted it meanwhile.
                // ON CONFLICT waits for it and then inserts nothing, which is an old revision (not a 23505 conflict).
                if (s.update("INSERT INTO app.timetable_setting (organization_id, time_zone, changed_at,"
                        + " changed_by_name, revision) VALUES (?, ?, ?, ?, 1) ON CONFLICT (organization_id) DO NOTHING",
                        organization, zone, now, actorName(admin)) != 1) {
                    return new Result.OldRevision();
                }
            } else {
                s.update("UPDATE app.timetable_setting SET time_zone = ?, changed_at = ?, changed_by_name = ?,"
                        + " revision = ?", zone, now, actorName(admin), before.revision() + 1);
            }
            TreeMap<String, String> details = new TreeMap<>();
            details.put("time_zone_before", before.timeZone());
            details.put("time_zone_after", zone);
            record(s, admin, requestId, address, "timetable.zone_changed", "organization", organization.value(),
                    "time zone", details);
            return new Result.ZoneDone(new Zone(zone, before.revision() + 1));
        });
    }

    /** Which rule set applies at a moment in the time zone, and until when (pure; also the rule of the agent). */
    static Now now(List<Lesson> lessons, Ref outside, ZonedDateTime at) {
        int day = at.getDayOfWeek().getValue();
        LocalTime time = at.toLocalTime();
        LocalTime next = null;
        for (Lesson l : lessons) {
            if (l.weekday() != day) {
                continue;
            }
            if (!time.isBefore(l.start()) && time.isBefore(l.end())) {
                return new Now(l.ruleSet(), l.id(), l.end());
            }
            if (l.start().isAfter(time) && (next == null || l.start().isBefore(next))) {
                next = l.start();
            }
        }
        return new Now(outside, null, next);
    }

    // ---------------------------------------------------------------- helpers

    record Checked(int position, int weekday, LocalTime start, LocalTime end, UUID ruleSet) {
    }

    /** Checks and sorts the lessons (by day and start); 422 names the first wrong field. */
    static List<Checked> check(List<NewLesson> lessons) {
        if (lessons == null || lessons.size() > MAX_LESSONS) {
            throw new PolicyInvalid("lessons");
        }
        List<Checked> checked = new ArrayList<>();
        for (int i = 0; i < lessons.size(); i++) {
            NewLesson l = lessons.get(i);
            String at = "lessons[" + (i + 1) + "]";
            if (l == null) {
                throw new PolicyInvalid(at);
            }
            if (l.weekday() == null || l.weekday() < 1 || l.weekday() > 7) {
                throw new PolicyInvalid(at + ".weekday");
            }
            LocalTime start = time(l.start(), at + ".start");
            LocalTime end = time(l.end(), at + ".end");
            if (!start.isBefore(end)) {
                throw new PolicyInvalid(at + ".end");
            }
            if (l.ruleSetId() == null) {
                throw new PolicyInvalid(at + ".ruleSetId");
            }
            checked.add(new Checked(i + 1, l.weekday(), start, end, l.ruleSetId()));
        }
        List<Checked> sorted = new ArrayList<>(checked);
        sorted.sort(Comparator.comparingInt(Checked::weekday).thenComparing(Checked::start)
                .thenComparingInt(Checked::position));
        for (int i = 1; i < sorted.size(); i++) {
            Checked a = sorted.get(i - 1);
            Checked b = sorted.get(i);
            if (a.weekday() == b.weekday() && b.start().isBefore(a.end())) {
                throw new PolicyInvalid("lessons[" + Math.max(a.position(), b.position()) + "]");
            }
        }
        return List.copyOf(sorted);
    }

    private static LocalTime time(String value, String field) {
        if (value == null || !TIME.matcher(value).matches()) {
            throw new PolicyInvalid(field);
        }
        return LocalTime.parse(value);
    }

    static String zone(String value) {
        if (value == null || value.length() > 64 || !ZONE.matcher(value).matches()
                || !ZoneId.getAvailableZoneIds().contains(value)) {
            throw new PolicyInvalid("timeZone");
        }
        try {
            ZoneId.of(value);
        } catch (DateTimeException e) {
            throw new PolicyInvalid("timeZone");
        }
        return value;
    }

    /** The organization's time zone of the session (C-4). */
    static String zoneOf(StorageSession s) {
        return s.queryOne("SELECT time_zone FROM app.timetable_setting").map(r -> r.getString("time_zone"))
                .orElse(DEFAULT_ZONE);
    }

    private Zone zone(StorageSession s, boolean lock) {
        return s.queryOne("SELECT time_zone, revision FROM app.timetable_setting" + (lock ? " FOR UPDATE" : ""))
                .map(r -> new Zone(r.getString("time_zone"), r.getLong("revision"))).orElse(new Zone(DEFAULT_ZONE, 0));
    }

    private Timetable load(StorageSession s, UUID room) {
        Map<UUID, String> name = rooms.names(s, List.of(room));
        if (name.isEmpty()) {
            return null;
        }
        Ref outside = s.queryOne("SELECT r.id, r.name FROM app.room_site_rules a JOIN app.site_rule_set r"
                + " ON r.organization_id = a.organization_id AND r.id = a.rule_set_id WHERE a.room_id = ?", room)
                .map(r -> new Ref(r.getUuid("id"), r.getString("name"))).orElse(null);
        List<Lesson> lessons = new ArrayList<>();
        for (Row r : s.query("SELECT l.id, l.weekday, l.starts_at::text AS starts_at, l.ends_at::text AS ends_at,"
                + " r.id AS set_id, r.name AS set_name FROM app.room_lesson l JOIN app.site_rule_set r"
                + " ON r.organization_id = l.organization_id AND r.id = l.rule_set_id WHERE l.room_id = ?"
                + " ORDER BY l.weekday, l.starts_at", room)) {
            lessons.add(new Lesson(r.getUuid("id"), r.getInteger("weekday"), LocalTime.parse(r.getString("starts_at")),
                    LocalTime.parse(r.getString("ends_at")), new Ref(r.getUuid("set_id"), r.getString("set_name"))));
        }
        long revision = s.queryOne("SELECT revision FROM app.room_timetable WHERE room_id = ?", room)
                .map(r -> r.getLong("revision")).orElse(0L);
        String zone = zone(s, false).timeZone();
        Now now = now(lessons, outside, ZonedDateTime.now(clock.withZone(ZoneId.of(zone))));
        return new Timetable(room, name.get(room), zone, outside, List.copyOf(lessons), revision, now);
    }

    /** A lesson in audit records: "Mon 08:30-09:15 Rule set". */
    static String describe(int weekday, LocalTime start, LocalTime end, String set) {
        return DAYS[weekday] + " " + start + "-" + end + " " + set;
    }

    private void record(StorageSession s, ConsolePrincipal admin, String requestId, String address, String action,
            String kind, UUID id, String name, TreeMap<String, String> details) {
        String target = name.length() > 200 ? name.substring(0, 200) : name;
        audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, admin.actor(), admin.actorName(),
                address, action, AuditResult.SUCCESS, kind, id, target, details));
    }

    private static String actorName(ConsolePrincipal admin) {
        String name = admin.actorName() == null || admin.actorName().isBlank() ? "unknown" : admin.actorName();
        return name.length() > 200 ? name.substring(0, 200) : name;
    }

    private static OrganizationId organization(ConsolePrincipal p, String permission) {
        if (p == null || p.organization() == null || !p.permissions().contains(permission)) {
            throw new IllegalStateException("timetables: not a user with " + permission);
        }
        return p.organization();
    }
}
