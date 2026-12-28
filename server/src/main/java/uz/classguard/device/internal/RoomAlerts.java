package uz.classguard.device.internal;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.ServerText;
import uz.classguard.platform.api.StorageSession;

/**
 * Room alerts of the AI Smart Classroom (map 22.3, 22.5, D-283; rooms, never people: D-276).
 * <ul>
 * <li>The organization's limits ({@code app.room_alert_setting}; no row = the defaults of D-277): CO2 warning and
 * critical level, lowest and highest temperature and humidity.</li>
 * <li>{@link #warnings}: what a room's values mean, used by the "Rooms now" page and by the alert job alike. A value
 * older than {@link RoomSensors#FRESH} raises nothing; a safety event of the last 24 hours is critical.</li>
 * <li>{@link #check}, run by the alert job every minute in the organization's transaction: one open alert per room
 * and kind while its warning holds, its level kept up to date, closed when it ends. Closed alerts are removed after
 * {@link #KEEP_CLOSED}.</li>
 * <li>{@link #mail}: one e-mail per user who turned alert e-mails on and may read devices, listing the room alerts
 * opened in that check in rooms the user reaches ({@link AlertMail}). Webhooks get {@code room_alert.opened} and
 * {@code room_alert.closed} from the stored times.</li>
 * </ul>
 */
public final class RoomAlerts {

    public static final List<String> KINDS = List.of("safety_event", "over_capacity", "co2_high", "temperature_low",
            "temperature_high", "humidity_low", "humidity_high");
    static final Duration KEEP_CLOSED = Duration.ofDays(90);

    /** The limits of an organization; {@code revision} 0 and {@code changedAt} null for the defaults. */
    public record Limits(int co2Warning, int co2Critical, int temperatureMin, int temperatureMax, int humidityMin,
            int humidityMax, long revision, Instant changedAt, String changedByName) {
    }

    public static final Limits DEFAULTS = new Limits(RoomSensors.CO2_WARNING, RoomSensors.CO2_CRITICAL,
            (int) RoomSensors.TEMPERATURE_MIN, (int) RoomSensors.TEMPERATURE_MAX, (int) RoomSensors.HUMIDITY_MIN,
            (int) RoomSensors.HUMIDITY_MAX, 0, null, null);

    /** The latest values of a room, each with its time. */
    record Values(Integer capacity, Integer people, Instant peopleAt, Integer co2, Instant co2At, Double temperature,
            Instant temperatureAt, Double humidity, Instant humidityAt, boolean safetyEvent) {
    }

    record Opened(UUID room, String kind, String level) {
    }

    private RoomAlerts() {
    }

    static Limits limits(StorageSession s) {
        return s.queryOne("SELECT * FROM app.room_alert_setting").map(r -> new Limits(r.getInteger("co2_warning"),
                r.getInteger("co2_critical"), r.getInteger("temperature_min"), r.getInteger("temperature_max"),
                r.getInteger("humidity_min"), r.getInteger("humidity_max"), r.getLong("revision"),
                r.getInstant("changed_at"), r.getString("changed_by_name"))).orElse(DEFAULTS);
    }

    /** The field of the first value out of range, or null when the limits can be stored. */
    static String invalid(Integer co2Warning, Integer co2Critical, Integer temperatureMin, Integer temperatureMax,
            Integer humidityMin, Integer humidityMax) {
        if (co2Warning == null || co2Warning < 400 || co2Warning > 5000) {
            return "co2Warning";
        }
        if (co2Critical == null || co2Critical < 400 || co2Critical > 5000 || co2Critical <= co2Warning) {
            return "co2Critical";
        }
        if (temperatureMin == null || temperatureMin < -10 || temperatureMin > 40) {
            return "temperatureMin";
        }
        if (temperatureMax == null || temperatureMax < -10 || temperatureMax > 40 || temperatureMax <= temperatureMin) {
            return "temperatureMax";
        }
        if (humidityMin == null || humidityMin < 0 || humidityMin > 100) {
            return "humidityMin";
        }
        if (humidityMax == null || humidityMax < 0 || humidityMax > 100 || humidityMax <= humidityMin) {
            return "humidityMax";
        }
        return null;
    }

    /** The warnings of a room's values, the safety event first. */
    static List<RoomSensors.Warning> warnings(Values v, Limits l, Instant now) {
        List<RoomSensors.Warning> out = new ArrayList<>();
        if (v.safetyEvent()) {
            out.add(new RoomSensors.Warning("safety_event", "critical"));
        }
        if (fresh(v.peopleAt(), now) && v.capacity() != null && v.people() != null && v.people() > v.capacity()) {
            out.add(new RoomSensors.Warning("over_capacity", "warning"));
        }
        if (fresh(v.co2At(), now) && v.co2() != null && v.co2() > l.co2Warning()) {
            out.add(new RoomSensors.Warning("co2_high", v.co2() > l.co2Critical() ? "critical" : "warning"));
        }
        if (fresh(v.temperatureAt(), now) && v.temperature() != null) {
            if (v.temperature() < l.temperatureMin()) {
                out.add(new RoomSensors.Warning("temperature_low", "warning"));
            } else if (v.temperature() > l.temperatureMax()) {
                out.add(new RoomSensors.Warning("temperature_high", "warning"));
            }
        }
        if (fresh(v.humidityAt(), now) && v.humidity() != null) {
            if (v.humidity() < l.humidityMin()) {
                out.add(new RoomSensors.Warning("humidity_low", "warning"));
            } else if (v.humidity() > l.humidityMax()) {
                out.add(new RoomSensors.Warning("humidity_high", "warning"));
            }
        }
        return out;
    }

    /** The warnings of every room of the organization now. */
    static Map<UUID, List<RoomSensors.Warning>> warningsOfAll(StorageSession s, Instant now) {
        Limits limits = limits(s);
        Set<UUID> safety = new LinkedHashSet<>();
        for (Row r : s.query("SELECT DISTINCT room_id FROM app.room_event WHERE occurred_at >= ?",
                now.minus(RoomSensors.EVENT_WINDOW))) {
            safety.add(r.getUuid("room_id"));
        }
        Map<UUID, List<RoomSensors.Warning>> out = new LinkedHashMap<>();
        for (Row r : s.query("SELECT room_id, capacity, people, people_at, co2, co2_at, temperature::text AS"
                + " temperature, temperature_at, humidity::text AS humidity, humidity_at FROM app.room_condition")) {
            UUID room = r.getUuid("room_id");
            List<RoomSensors.Warning> w = warnings(new Values(r.getInteger("capacity"), r.getInteger("people"),
                    r.getInstant("people_at"), r.getInteger("co2"), r.getInstant("co2_at"),
                    number(r.getString("temperature")), r.getInstant("temperature_at"),
                    number(r.getString("humidity")), r.getInstant("humidity_at"), safety.remove(room)), limits, now);
            if (!w.isEmpty()) {
                out.put(room, w);
            }
        }
        for (UUID room : safety) { // a room with a camera event but no stored values
            out.put(room, List.of(new RoomSensors.Warning("safety_event", "critical")));
        }
        return out;
    }

    /** Opens, updates and closes the room alerts of the organization in the session; returns the ones opened. */
    static List<Opened> check(StorageSession s, OrganizationId organization, Instant now) {
        Map<String, String> wanted = new HashMap<>(); // room|kind -> level
        warningsOfAll(s, now).forEach((room, list) -> list.forEach(w -> wanted.put(room + "|" + w.kind(), w.level())));
        Map<String, Row> open = new HashMap<>();
        for (Row r : s.query("SELECT id, room_id, kind, level FROM app.room_alert WHERE closed_at IS NULL")) {
            open.put(r.getUuid("room_id") + "|" + r.getString("kind"), r);
        }
        for (Map.Entry<String, Row> e : open.entrySet()) {
            String level = wanted.get(e.getKey());
            if (level == null) {
                s.update("UPDATE app.room_alert SET closed_at = ?, seen_at = greatest(seen_at, ?) WHERE id = ?", now,
                        now, e.getValue().getUuid("id"));
            } else {
                s.update("UPDATE app.room_alert SET seen_at = greatest(seen_at, ?), level = ? WHERE id = ?", now,
                        level, e.getValue().getUuid("id"));
            }
        }
        List<Opened> opened = new ArrayList<>();
        for (Map.Entry<String, String> e : wanted.entrySet()) {
            if (open.containsKey(e.getKey())) {
                continue;
            }
            int bar = e.getKey().indexOf('|');
            UUID room = UUID.fromString(e.getKey().substring(0, bar));
            String kind = e.getKey().substring(bar + 1);
            s.update("INSERT INTO app.room_alert (organization_id, id, room_id, kind, level, opened_at, seen_at)"
                    + " VALUES (?, ?, ?, ?, ?, ?, ?)", organization, UUID.randomUUID(), room, kind, e.getValue(), now,
                    now);
            opened.add(new Opened(room, kind, e.getValue()));
        }
        s.update("DELETE FROM app.room_alert WHERE closed_at < ?", now.minus(KEEP_CLOSED));
        opened.sort(java.util.Comparator.comparing((Opened o) -> o.room().toString()).thenComparing(Opened::kind));
        return opened;
    }

    /** One e-mail per user with alert e-mails on, listing the opened room alerts in rooms the user reaches. */
    static void mail(StorageSession s, OrganizationId organization, List<Opened> opened, Instant now) {
        if (opened.isEmpty()) {
            return;
        }
        Map<UUID, String> names = new HashMap<>();
        for (Row r : s.query("SELECT id, name FROM app.room")) {
            names.put(r.getUuid("id"), r.getString("name"));
        }
        String language = ServerText.language(s, organization);
        Map<UUID, Set<UUID>> scopes = new HashMap<>();
        for (Row r : s.query("SELECT user_id, room_id FROM app.user_room_scope")) {
            scopes.computeIfAbsent(r.getUuid("user_id"), k -> new LinkedHashSet<>()).add(r.getUuid("room_id"));
        }
        for (Row u : s.query("SELECT u.id, u.email, u.scope FROM app.user_account u JOIN app.user_alert_preference p"
                + " ON p.organization_id = u.organization_id AND p.user_id = u.id LEFT JOIN app.custom_role c"
                + " ON c.organization_id = u.organization_id AND c.id = u.custom_role_id WHERE u.state = 'active'"
                + " AND p.email AND (u.role <> 'custom' OR c.permissions && ARRAY['device.read', 'device.enroll',"
                + " 'device.manage', 'group.manage']) ORDER BY u.id")) {
            Set<UUID> reach = "limited".equals(u.getString("scope"))
                    ? scopes.getOrDefault(u.getUuid("id"), Set.of()) : null;
            List<String> lines = new ArrayList<>();
            for (Opened o : opened) {
                if (reach == null || reach.contains(o.room())) {
                    lines.add(DeviceAlerts.lineOf(names.getOrDefault(o.room(), ""), label(o.kind(), language),
                            o.level(), language));
                }
            }
            if (lines.isEmpty()) {
                continue;
            }
            String subject = lines.size() == 1
                    ? ServerText.of(language, "ClassGuard room alert: {line}", Map.of("line", lines.get(0)))
                    : ServerText.of(language, "ClassGuard: {count} new room alerts", Map.of("count", lines.size()));
            AlertMail.queue(s, organization, "room_alert_opened", u.getString("email"), subject,
                    DeviceAlerts.body(ServerText.of(language, "New alerts in rooms you look after:"), lines,
                            ServerText.of(language, "You get this e-mail because you turned on alert e-mails in the"
                                    + " ClassGuard console (Alerts page, My notifications)."), language), now);
        }
    }

    static String label(String kind, String language) {
        return switch (kind) {
            case "safety_event" -> ServerText.of(language, "a camera reported a safety event");
            case "over_capacity" -> ServerText.of(language, "more people than the room's capacity");
            case "co2_high" -> ServerText.of(language, "CO2 is high");
            case "temperature_low" -> ServerText.of(language, "too cold");
            case "temperature_high" -> ServerText.of(language, "too warm");
            case "humidity_low" -> ServerText.of(language, "air too dry");
            case "humidity_high" -> ServerText.of(language, "air too humid");
            default -> kind;
        };
    }

    private static boolean fresh(Instant at, Instant now) {
        return at != null && !at.isBefore(now.minus(RoomSensors.FRESH));
    }

    private static Double number(String value) {
        return value == null ? null : Double.valueOf(value);
    }
}
