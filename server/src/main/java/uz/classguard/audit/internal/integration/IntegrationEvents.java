package uz.classguard.audit.internal.integration;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import tools.jackson.databind.json.JsonMapper;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.StorageSession;

/**
 * The events that webhooks (D-228) and the SIEM export (D-229) send, read from what the server already stores.
 * <ul>
 * <li>{@code audit.recorded}: every record of the organization's audit log after a position. Positions are given
 * under the lock of the organization's chain, so they become visible in order and none is skipped.</li>
 * <li>{@code alert.opened}, {@code alert.escalated}, {@code alert.closed}, {@code room_alert.opened},
 * {@code room_alert.closed} (D-283): the times of the device and room alerts after a point in
 * time, only up to {@link #SETTLE} before now, so the alert job's transaction of that time has ended; at most
 * {@link #WINDOW} per read.</li>
 * </ul>
 */
final class IntegrationEvents {

    static final Duration SETTLE = Duration.ofMinutes(2);
    static final Duration WINDOW = Duration.ofHours(1);
    static final int AUDIT_BATCH = 500;
    static final int MAX_PAYLOAD = 16_000;
    static final JsonMapper JSON = JsonMapper.builder().build();

    /** One event: its unique key, type, time, level for syslog, and the JSON payload sent. */
    record Event(String key, String type, Instant occurredAt, String severity, Map<String, Object> data) {
    }

    /** The events read and the cursor after them. */
    record Read(List<Event> events, long auditPosition, Instant alertSince) {
    }

    private IntegrationEvents() {
    }

    /** The current end: the last audit position and the alert time up to which events are settled. */
    static Read head(StorageSession s, Instant now) {
        long position = s.queryOne("SELECT coalesce(max(position), 0) AS p FROM audit.organization_record")
                .map(r -> r.getLong("p")).orElse(0L);
        return new Read(List.of(), position, now.minus(SETTLE));
    }

    static Read read(StorageSession s, long auditAfter, Instant alertSince, Instant now) {
        List<Event> events = new ArrayList<>();
        long position = auditAfter;
        for (Row r : s.query("SELECT position, id, stored_at, actor_kind, actor_name, network_address, action, result,"
                + " target_kind, target_id, target_name, details::text AS details FROM audit.organization_record"
                + " WHERE position > ? ORDER BY position LIMIT ?", auditAfter, AUDIT_BATCH)) {
            position = r.getLong("position");
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("position", position);
            data.put("action", r.getString("action"));
            data.put("result", r.getString("result"));
            data.put("actorKind", r.getString("actor_kind"));
            data.put("actorName", r.getString("actor_name"));
            data.put("networkAddress", r.getString("network_address"));
            data.put("targetKind", r.getString("target_kind"));
            data.put("targetId", r.getUuid("target_id") == null ? null : r.getUuid("target_id").toString());
            data.put("targetName", r.getString("target_name"));
            data.put("details", details(r.getString("details")));
            events.add(new Event("audit:" + r.getUuid("id"), "audit.recorded", r.getInstant("stored_at"),
                    "success".equals(r.getString("result")) ? "info" : "warning", data));
        }
        Instant horizon = now.minus(SETTLE);
        Instant until = alertSince.plus(WINDOW).isBefore(horizon) ? alertSince.plus(WINDOW) : horizon;
        List<Event> alerts = new ArrayList<>();
        if (until.isAfter(alertSince)) {
            for (Row r : s.query("SELECT a.id, a.device_id, d.name AS device_name, a.kind, a.level, a.opened_at,"
                    + " a.escalated_at, a.closed_at FROM app.device_alert a JOIN app.device d ON d.organization_id ="
                    + " a.organization_id AND d.id = a.device_id WHERE (a.opened_at > ? AND a.opened_at <= ?)"
                    + " OR (a.escalated_at > ? AND a.escalated_at <= ?) OR (a.closed_at > ? AND a.closed_at <= ?)",
                    alertSince, until, alertSince, until, alertSince, until)) {
                add(alerts, r, "opened", r.getInstant("opened_at"), alertSince, until);
                add(alerts, r, "escalated", r.getInstant("escalated_at"), alertSince, until);
                add(alerts, r, "closed", r.getInstant("closed_at"), alertSince, until);
            }
            // Room alerts (map 22.3, 22.5, D-283): rooms only, never people (D-276).
            for (Row r : s.query("SELECT a.id, a.room_id, r.name AS room_name, a.kind, a.level, a.opened_at,"
                    + " a.closed_at FROM app.room_alert a JOIN app.room r ON r.organization_id = a.organization_id"
                    + " AND r.id = a.room_id WHERE (a.opened_at > ? AND a.opened_at <= ?)"
                    + " OR (a.closed_at > ? AND a.closed_at <= ?)", alertSince, until, alertSince, until)) {
                addRoom(alerts, r, "opened", r.getInstant("opened_at"), alertSince, until);
                addRoom(alerts, r, "closed", r.getInstant("closed_at"), alertSince, until);
            }
            alerts.sort(Comparator.comparing(Event::occurredAt).thenComparing(Event::key));
        }
        events.addAll(alerts);
        return new Read(events, position, until.isAfter(alertSince) ? until : alertSince);
    }

    private static void add(List<Event> out, Row r, String what, Instant at, Instant since, Instant until) {
        if (at == null || !at.isAfter(since) || at.isAfter(until)) {
            return;
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("alertId", r.getUuid("id").toString());
        data.put("deviceId", r.getUuid("device_id").toString());
        data.put("deviceName", r.getString("device_name"));
        data.put("kind", r.getString("kind"));
        data.put("level", r.getString("level"));
        data.put("openedAt", r.getInstant("opened_at").toString());
        data.put("escalatedAt", r.getInstant("escalated_at") == null ? null : r.getInstant("escalated_at").toString());
        data.put("closedAt", r.getInstant("closed_at") == null ? null : r.getInstant("closed_at").toString());
        String severity = "closed".equals(what) ? "info" : "critical".equals(r.getString("level")) ? "critical"
                : "warning";
        out.add(new Event("alert." + what + ":" + r.getUuid("id"), "alert." + what, at, severity, data));
    }

    private static void addRoom(List<Event> out, Row r, String what, Instant at, Instant since, Instant until) {
        if (at == null || !at.isAfter(since) || at.isAfter(until)) {
            return;
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("alertId", r.getUuid("id").toString());
        data.put("roomId", r.getUuid("room_id").toString());
        data.put("roomName", r.getString("room_name"));
        data.put("kind", r.getString("kind"));
        data.put("level", r.getString("level"));
        data.put("openedAt", r.getInstant("opened_at").toString());
        data.put("closedAt", r.getInstant("closed_at") == null ? null : r.getInstant("closed_at").toString());
        String severity = "closed".equals(what) ? "info" : "critical".equals(r.getString("level")) ? "critical"
                : "warning";
        out.add(new Event("room_alert." + what + ":" + r.getUuid("id"), "room_alert." + what, at, severity, data));
    }

    private static Object details(String text) {
        if (text == null) {
            return Map.of();
        }
        try {
            return JSON.readTree(text);
        } catch (RuntimeException e) {
            return Map.of();
        }
    }

    /** The JSON sent for an event; details too long for {@link #MAX_PAYLOAD} are replaced by a mark. */
    static String payload(OrganizationId organization, Event e) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", e.key());
        body.put("type", e.type());
        body.put("occurredAt", e.occurredAt().toString());
        body.put("organizationId", organization.value().toString());
        body.put("data", e.data());
        String text = JSON.writeValueAsString(body);
        if (text.length() > MAX_PAYLOAD) {
            Map<String, Object> data = new LinkedHashMap<>(e.data());
            data.put("details", Map.of("truncated", true));
            body.put("data", data);
            text = JSON.writeValueAsString(body);
        }
        if (text.length() > MAX_PAYLOAD) {
            body.put("data", Map.of("truncated", true));
            text = JSON.writeValueAsString(body);
        }
        return text;
    }
}
