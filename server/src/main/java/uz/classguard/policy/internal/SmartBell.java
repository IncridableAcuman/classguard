package uz.classguard.policy.internal;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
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
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;

/**
 * Smart Bell of the AI Smart Classroom (D-275).
 * <ul>
 * <li>The organization's setting: on or off, ring at lesson start, at lesson end, a short warning 1 to 15 minutes
 * before the end (0 = none), the sound ({@code chime}, {@code bell}, {@code beep}); and the computers that ring, chosen
 * by the administrator (a teacher's computer, a corridor computer with a speaker). Read with {@code policy.read},
 * changed with {@code policy.manage} by a user who reaches the whole organization, with the revision; recorded as
 * {@code bell.changed}.</li>
 * <li>A bell computer gets in its signed rules {@code bell: {sound, times}}: the ring times of the lessons of its room
 * (weekday 1 = Monday, {@code at} as HH:MM in the rules' time zone, {@code kind} start, end or warning). When a lesson
 * ends as the next starts only the start rings. Other computers get nothing, so their checksum stays.</li>
 * </ul>
 */
public class SmartBell {

    public static final List<String> SOUNDS = List.of("chime", "bell", "beep");
    public static final int MAX_DEVICES = 200;

    public record BellDevice(UUID id, String name, UUID room, String roomName) {
    }

    public record Setting(boolean enabled, boolean atStart, boolean atEnd, int warningMinutes, String sound,
            List<BellDevice> devices, long revision, Instant changedAt, String changedByName) {
    }

    public sealed interface Change {
        record Done(Setting setting) implements Change {
        }

        record OldRevision() implements Change {
        }

        /** A chosen computer is not one of the organization's (checked inside the transaction). */
        record Invalid(String field) implements Change {
        }
    }

    private final Storage storage;
    private final AuditLog audit;
    private final AuditStorageState storageState;
    private final Clock clock;

    public SmartBell(Storage storage, AuditLog audit, AuditStorageState storageState, Clock clock) {
        this.storage = storage;
        this.audit = audit;
        this.storageState = storageState;
        this.clock = clock;
    }

    public Setting setting(ConsolePrincipal reader) {
        return storage.inOrganization(organization(reader, "policy.read"), Access.READ_ONLY, SmartBell::setting);
    }

    private static Setting setting(StorageSession s) {
        List<BellDevice> devices = s.query("""
                SELECT d.id, d.name, r.id AS room_id, r.name AS room_name FROM app.bell_device b
                  JOIN app.device d ON d.organization_id = b.organization_id AND d.id = b.device_id
                  LEFT JOIN app.room_device m ON m.organization_id = d.organization_id AND m.device_id = d.id
                  LEFT JOIN app.room r ON r.organization_id = m.organization_id AND r.id = m.room_id
                 ORDER BY lower(d.name), d.id""").stream()
                .map(r -> new BellDevice(r.getUuid("id"), r.getString("name"), r.getUuid("room_id"),
                        r.getString("room_name"))).toList();
        return s.queryOne("SELECT * FROM app.bell_setting")
                .map(r -> new Setting(Boolean.TRUE.equals(r.getBoolean("enabled")),
                        Boolean.TRUE.equals(r.getBoolean("at_start")), Boolean.TRUE.equals(r.getBoolean("at_end")),
                        r.getInteger("warning_minutes"), r.getString("sound"), devices, r.getLong("revision"),
                        r.getInstant("changed_at"), r.getString("changed_by_name")))
                .orElse(new Setting(false, true, true, 0, "chime", devices, 0, null, null));
    }

    /** Replaces the setting and the bell computers; {@code revision} is the one read (0 before any change). */
    public Change change(ConsolePrincipal admin, Boolean enabled, Boolean atStart, Boolean atEnd,
            Integer warningMinutes, String sound, List<UUID> deviceIds, Long revision, String requestId,
            String address) {
        OrganizationId organization = organization(admin, "policy.manage");
        if (!admin.scope().organizationWide()) {
            throw new IllegalStateException("smart bell: not organization-wide");
        }
        if (enabled == null) {
            throw new PolicyInvalid("enabled");
        }
        if (atStart == null) {
            throw new PolicyInvalid("atStart");
        }
        if (atEnd == null) {
            throw new PolicyInvalid("atEnd");
        }
        if (warningMinutes == null || warningMinutes < 0 || warningMinutes > 15) {
            throw new PolicyInvalid("warningMinutes");
        }
        if (sound == null || !SOUNDS.contains(sound)) {
            throw new PolicyInvalid("sound");
        }
        if (deviceIds == null || deviceIds.size() > MAX_DEVICES || deviceIds.stream().anyMatch(d -> d == null)
                || new HashSet<>(deviceIds).size() != deviceIds.size()) {
            throw new PolicyInvalid("deviceIds");
        }
        if (revision == null || revision < 0) {
            throw new PolicyInvalid("revision");
        }
        storageState.refuseOrdinaryChange();
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        String name = admin.actorName() == null || admin.actorName().isBlank() ? "User" : admin.actorName();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Optional<Row> row = s.queryOne("SELECT revision FROM app.bell_setting FOR UPDATE");
            long current = row.map(r -> r.getLong("revision")).orElse(0L);
            if (current != revision) {
                return (Change) new Change.OldRevision();
            }
            Set<UUID> known = new HashSet<>();
            for (Row r : s.query("SELECT id FROM app.device WHERE state IN ('pending', 'active')")) {
                known.add(r.getUuid("id"));
            }
            for (int i = 0; i < deviceIds.size(); i++) {
                if (!known.contains(deviceIds.get(i))) {
                    return new Change.Invalid("deviceIds[" + (i + 1) + "]");
                }
            }
            if (row.isEmpty()) {
                s.update("INSERT INTO app.bell_setting (organization_id, enabled, at_start, at_end, warning_minutes,"
                        + " sound, changed_at, changed_by_name, revision) VALUES (?, ?, ?, ?, ?, ?, ?, ?, 1)",
                        organization, enabled, atStart, atEnd, warningMinutes, sound, now, name);
            } else {
                s.update("UPDATE app.bell_setting SET enabled = ?, at_start = ?, at_end = ?, warning_minutes = ?,"
                        + " sound = ?, changed_at = ?, changed_by_name = ?, revision = revision + 1", enabled, atStart,
                        atEnd, warningMinutes, sound, now, name);
            }
            Set<UUID> before = new LinkedHashSet<>();
            for (Row r : s.query("SELECT device_id FROM app.bell_device")) {
                before.add(r.getUuid("device_id"));
            }
            for (UUID d : before) {
                if (!deviceIds.contains(d)) {
                    s.update("DELETE FROM app.bell_device WHERE device_id = ?", d);
                }
            }
            for (UUID d : deviceIds) {
                if (!before.contains(d)) {
                    s.update("INSERT INTO app.bell_device (organization_id, device_id, added_at) VALUES (?, ?, ?)",
                            organization, d, now);
                }
            }
            TreeMap<String, String> details = new TreeMap<>();
            details.put("enabled", Boolean.toString(enabled));
            details.put("at_start", Boolean.toString(atStart));
            details.put("at_end", Boolean.toString(atEnd));
            details.put("warning_minutes", Integer.toString(warningMinutes));
            details.put("sound", sound);
            details.put("devices", Integer.toString(deviceIds.size()));
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, admin.actor(), admin.actorName(),
                    address, "bell.changed", AuditResult.SUCCESS, "organization", organization.value(), null,
                    details));
            return new Change.Done(setting(s));
        });
    }

    /**
     * The bell of a device's signed rules, in the caller's transaction: null unless the bell is on, the device rings
     * and its room has lessons with something to ring.
     */
    static Map<String, Object> content(StorageSession s, UUID device, UUID room) {
        if (room == null) {
            return null;
        }
        Optional<Row> setting = s.queryOne("SELECT * FROM app.bell_setting WHERE enabled");
        if (setting.isEmpty() || s.queryOne("SELECT 1 FROM app.bell_device WHERE device_id = ?", device).isEmpty()) {
            return null;
        }
        List<Lesson> lessons = new ArrayList<>();
        for (Row r : s.query("SELECT weekday, starts_at::text AS starts_at, ends_at::text AS ends_at"
                + " FROM app.room_lesson WHERE room_id = ? ORDER BY weekday, starts_at", room)) {
            lessons.add(new Lesson(r.getInteger("weekday"), LocalTime.parse(r.getString("starts_at")),
                    LocalTime.parse(r.getString("ends_at"))));
        }
        Row b = setting.get();
        List<Object> times = times(lessons, Boolean.TRUE.equals(b.getBoolean("at_start")),
                Boolean.TRUE.equals(b.getBoolean("at_end")), b.getInteger("warning_minutes"));
        if (times.isEmpty()) {
            return null;
        }
        Map<String, Object> bell = new TreeMap<>();
        bell.put("sound", b.getString("sound"));
        bell.put("times", times);
        return bell;
    }

    record Lesson(int weekday, LocalTime start, LocalTime end) {
    }

    /** The ring times in order; a start wins over an end or a warning at the same minute. */
    static List<Object> times(List<Lesson> lessons, boolean atStart, boolean atEnd, int warningMinutes) {
        TreeMap<String, String> found = new TreeMap<>(); // "weekday HH:MM" -> kind
        for (Lesson l : lessons) {
            if (atEnd) {
                found.putIfAbsent(key(l.weekday(), l.end()), "end");
            }
            if (warningMinutes > 0) {
                LocalTime warning = l.end().minusMinutes(warningMinutes);
                if (warning.isAfter(l.start())) {
                    found.putIfAbsent(key(l.weekday(), warning), "warning");
                }
            }
        }
        if (atStart) {
            for (Lesson l : lessons) {
                found.put(key(l.weekday(), l.start()), "start");
            }
        }
        List<Object> times = new ArrayList<>();
        for (Map.Entry<String, String> e : found.entrySet()) {
            Map<String, Object> t = new TreeMap<>();
            t.put("weekday", Integer.parseInt(e.getKey().substring(0, 1)));
            t.put("at", e.getKey().substring(2));
            t.put("kind", e.getValue());
            times.add(t);
        }
        return times;
    }

    private static String key(int weekday, LocalTime t) {
        return weekday + " " + t.truncatedTo(ChronoUnit.MINUTES).toString().substring(0, 5);
    }

    private static OrganizationId organization(ConsolePrincipal p, String permission) {
        if (p == null || p.organization() == null || !p.permissions().contains(permission)) {
            throw new IllegalStateException("smart bell: not a user with " + permission);
        }
        return p.organization();
    }
}
