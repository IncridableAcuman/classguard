package uz.classguard.device.internal;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
 * AI IT operations, part 1 (D-278): reads the stored numbers of the computers a user reaches and lets
 * {@link InsightRules} explain them. Nothing leaves the server and nothing is stored: every answer is computed when it
 * is asked. A fix runs only when a user with {@code device.manage} confirms it, as ordinary device tasks.
 */
public class DeviceInsights {

    /** The overview of the computers a user reaches. */
    public record Overview(List<InsightRules.DeviceHealth> devices, List<InsightRules.Cause> causes) {
    }

    /** The causes for one room or one computer, and what was looked at. */
    public record Causes(String scope, UUID id, String name, int devices, List<InsightRules.Cause> causes,
            List<String> checked, List<String> notCollected) {
    }

    /** The answer to a question. */
    public record Answer(String intent, String scope, UUID id, String name, Causes causes,
            List<InsightRules.DeviceHealth> devices, List<InsightRules.RoomCapacity> capacity) {
    }

    /** The result of a confirmed fix. */
    public sealed interface Fix {
        record Done(String fix, int created, int skipped) implements Fix {
        }

        record Invalid(String field) implements Fix {
        }
    }

    /** What the rules looked at, and what the agents do not send (since D-281 nothing of the PO's list). */
    static final List<String> CHECKED = List.of("processor", "memory", "disk_space", "disk_health", "battery",
            "network_traffic", "network_quality", "processes", "updates", "error_logs", "agent_problems");
    static final List<String> NOT_COLLECTED = List.of();
    static final int MAX_FIX_DEVICES = 200;

    private final Storage storage;
    private final AuditLog audit;
    private final AuditStorageState storageState;
    private final DeviceTasks tasks;

    public DeviceInsights(Storage storage, AuditLog audit, AuditStorageState storageState, DeviceTasks tasks) {
        this.storage = storage;
        this.audit = audit;
        this.storageState = storageState;
        this.tasks = tasks;
    }

    /** Every computer the user reaches, optionally of one room, worst first, with the causes over all of them. */
    public Overview overview(ConsolePrincipal reader, UUID room) {
        List<InsightRules.DeviceHealth> health = read(reader, room, null).stream().map(InsightRules::health)
                .sorted((a, b) -> a.score() != b.score() ? Integer.compare(a.score(), b.score())
                        : a.name().compareToIgnoreCase(b.name()))
                .toList();
        return new Overview(health, InsightRules.causes(health));
    }

    /** The likely causes in one room; empty when the room is unknown or out of reach. */
    public java.util.Optional<Causes> roomCauses(ConsolePrincipal reader, UUID room) {
        java.util.Optional<String> name = roomName(reader, room);
        if (name.isEmpty()) {
            return java.util.Optional.empty();
        }
        List<InsightRules.DeviceHealth> health = read(reader, room, null).stream().map(InsightRules::health).toList();
        return java.util.Optional.of(new Causes("room", room, name.get(), health.size(), InsightRules.causes(health),
                CHECKED, NOT_COLLECTED));
    }

    /** The likely causes on one computer; empty when unknown or out of reach. */
    public java.util.Optional<Causes> deviceCauses(ConsolePrincipal reader, UUID device) {
        List<InsightRules.Stats> stats = read(reader, null, device);
        if (stats.isEmpty()) {
            return java.util.Optional.empty();
        }
        InsightRules.DeviceHealth h = InsightRules.health(stats.get(0));
        return java.util.Optional.of(new Causes("device", device, h.name(), 1, InsightRules.causes(List.of(h)),
                CHECKED, NOT_COLLECTED));
    }

    /** The resources of every room the user reaches. */
    public List<InsightRules.RoomCapacity> capacity(ConsolePrincipal reader) {
        List<InsightRules.Stats> all = read(reader, null, null);
        Map<UUID, List<InsightRules.Stats>> byRoom = new LinkedHashMap<>();
        Map<UUID, String> names = new TreeMap<>();
        for (Map.Entry<UUID, String> r : rooms(reader).entrySet()) {
            byRoom.put(r.getKey(), new ArrayList<>());
            names.put(r.getKey(), r.getValue());
        }
        for (InsightRules.Stats s : all) {
            if (s.roomId() != null && byRoom.containsKey(s.roomId())) {
                byRoom.get(s.roomId()).add(s);
            }
        }
        Map<UUID, Integer> seats = storage.inOrganization(organization(reader), Access.READ_ONLY, s -> {
            Map<UUID, Integer> m = new HashMap<>();
            for (Row r : s.query("SELECT room_id, capacity FROM app.room_condition WHERE capacity IS NOT NULL")) {
                m.put(r.getUuid("room_id"), r.getInteger("capacity"));
            }
            return m;
        });
        List<InsightRules.RoomCapacity> out = new ArrayList<>();
        for (Map.Entry<UUID, List<InsightRules.Stats>> e : byRoom.entrySet()) {
            List<InsightRules.DeviceHealth> h = e.getValue().stream().map(InsightRules::health).toList();
            out.add(InsightRules.capacity(e.getKey(), names.get(e.getKey()), e.getValue(), h, seats.get(e.getKey())));
        }
        out.sort((a, b) -> a.needs().size() != b.needs().size() ? Integer.compare(b.needs().size(), a.needs().size())
                : a.roomName().compareToIgnoreCase(b.roomName()));
        return List.copyOf(out);
    }

    /** Answers a question in Uzbek, Russian or English about the computers the user reaches. */
    public Answer ask(ConsolePrincipal reader, String text) {
        Map<UUID, String> rooms = rooms(reader);
        List<InsightRules.Stats> all = read(reader, null, null);
        Map<UUID, String> devices = new LinkedHashMap<>();
        all.forEach(s -> devices.put(s.id(), s.name()));
        InsightRules.Question q = InsightRules.question(text, rooms, devices);
        String scope = q.deviceId() != null ? "device" : q.roomId() != null ? "room" : "organization";
        UUID id = q.deviceId() != null ? q.deviceId() : q.roomId();
        List<InsightRules.Stats> chosen = all.stream().filter(s -> q.deviceId() != null ? s.id().equals(q.deviceId())
                : q.roomId() == null || q.roomId().equals(s.roomId())).toList();
        String name = q.deviceId() != null ? devices.get(q.deviceId()) : q.roomId() != null ? rooms.get(q.roomId())
                : null;
        List<InsightRules.DeviceHealth> health = chosen.stream().map(InsightRules::health)
                .sorted((a, b) -> Integer.compare(a.score(), b.score())).toList();
        return switch (q.intent()) {
            case "causes" -> new Answer("causes", scope, id, name, new Causes(scope, id, name, health.size(),
                    InsightRules.causes(health), CHECKED, NOT_COLLECTED), null, null);
            case "health" -> new Answer("health", scope, id, name, null, health, null);
            case "predictions" -> new Answer("predictions", scope, id, name, null, only(health, Set.of("disk_failing",
                    "disk_warning", "disk_worn", "disk_wearing", "disk_hot", "disk_old", "disk_full_soon", "battery_worn",
                    "disk_errors", "system_crashes")), null);
            case "anomalies" -> new Answer("anomalies", scope, id, name, null, only(health, Set.of("anomaly_cpu",
                    "anomaly_memory", "anomaly_network", "network_server", "error_burst")), null);
            case "capacity" -> new Answer("capacity", scope, id, name, null, null, q.roomId() == null
                    ? capacity(reader)
                    : capacity(reader).stream().filter(c -> c.roomId().equals(q.roomId())).toList());
            default -> new Answer("unknown", scope, id, name, null, null, null);
        };
    }

    /** The devices with at least one finding of the kinds, keeping only those findings. */
    static List<InsightRules.DeviceHealth> only(List<InsightRules.DeviceHealth> health, Set<String> kinds) {
        List<InsightRules.DeviceHealth> out = new ArrayList<>();
        for (InsightRules.DeviceHealth h : health) {
            List<InsightRules.Finding> f = h.findings().stream().filter(x -> kinds.contains(x.kind())).toList();
            if (!f.isEmpty()) {
                out.add(new InsightRules.DeviceHealth(h.id(), h.name(), h.roomId(), h.roomName(), h.score(), h.level(),
                        f));
            }
        }
        return List.copyOf(out);
    }

    /**
     * Runs a confirmed fix of {@link InsightRules#FIXES} on the computers: one device task each, with the reach and
     * checks of {@link DeviceTasks}; computers out of reach or not active are skipped. One audit record.
     */
    public Fix confirm(ConsolePrincipal actor, String fix, List<UUID> devices, String requestId, String address) {
        String[] task = fix == null ? null : InsightRules.FIXES.get(fix);
        if (task == null) {
            return new Fix.Invalid("fix");
        }
        if (devices == null || devices.isEmpty() || devices.size() > MAX_FIX_DEVICES
                || new HashSet<>(devices).size() != devices.size()) {
            return new Fix.Invalid("deviceIds");
        }
        if (actor == null || actor.organization() == null || !actor.permissions().contains("device.manage")) {
            throw new IllegalStateException("insights: not a user with device.manage");
        }
        storageState.refuseOrdinaryChange();
        int created = 0;
        int skipped = 0;
        for (UUID d : devices) {
            if (tasks.forDevice(actor, d, task[0], task[1], requestId, address)
                    instanceof DeviceTasks.Creation.Created) {
                created++;
            } else {
                skipped++;
            }
        }
        int made = created;
        int left = skipped;
        storage.inOrganization(actor.organization(), Access.READ_WRITE, s -> {
            java.util.SortedMap<String, String> details = new TreeMap<>();
            details.put("fix", fix);
            details.put("created", Integer.toString(made));
            details.put("skipped", Integer.toString(left));
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, actor.actor(), actor.actorName(),
                    address, "insights.fix_confirmed", AuditResult.SUCCESS, "organization",
                    actor.organization().value(), null, details));
            return null;
        });
        return new Fix.Done(fix, created, skipped);
    }

    // ---------------------------------------------------------------- reading

    private static OrganizationId organization(ConsolePrincipal p) {
        if (p == null || p.organization() == null || !p.permissions().contains("device.read")) {
            throw new IllegalStateException("insights: not a user with device.read");
        }
        return p.organization();
    }

    private static boolean reaches(ConsolePrincipal reader, UUID room) {
        return reader.scope().organizationWide() || (room != null && reader.scope().reachesRoom(room));
    }

    private Map<UUID, String> rooms(ConsolePrincipal reader) {
        return storage.inOrganization(organization(reader), Access.READ_ONLY, s -> {
            Map<UUID, String> out = new LinkedHashMap<>();
            for (Row r : s.query("SELECT id, name FROM app.room ORDER BY lower(name), id")) {
                if (reaches(reader, r.getUuid("id"))) {
                    out.put(r.getUuid("id"), r.getString("name"));
                }
            }
            return out;
        });
    }

    private java.util.Optional<String> roomName(ConsolePrincipal reader, UUID room) {
        return java.util.Optional.ofNullable(rooms(reader).get(room));
    }

    /** The numbers of the active computers the user reaches; one room or one computer when given. */
    List<InsightRules.Stats> read(ConsolePrincipal reader, UUID room, UUID device) {
        return storage.inOrganization(organization(reader), Access.READ_ONLY, s -> {
            List<Row> rows = s.query("SELECT d.id, d.name, d.os, d.state, r.id AS room_id, r.name AS room_name"
                    + " FROM app.device d"
                    + " LEFT JOIN app.room_device m ON m.organization_id = d.organization_id AND m.device_id = d.id"
                    + " LEFT JOIN app.room r ON r.organization_id = m.organization_id AND r.id = m.room_id"
                    + " WHERE d.state = 'active' AND NOT d.suspected_copy ORDER BY lower(d.name), d.id");
            List<Row> shown = rows.stream().filter(r -> reaches(reader, r.getUuid("room_id"))
                    && (room == null || room.equals(r.getUuid("room_id")))
                    && (device == null || device.equals(r.getUuid("id")))).toList();
            if (shown.isEmpty()) {
                return List.<InsightRules.Stats>of();
            }
            Set<UUID> wanted = new HashSet<>();
            shown.forEach(r -> wanted.add(r.getUuid("id")));
            Map<UUID, Row> numbers = numbers(s, wanted);
            Map<UUID, Integer> battery = new HashMap<>();
            for (Row r : s.query("SELECT device_id, battery_health FROM app.device_health")) {
                if (wanted.contains(r.getUuid("device_id")) && r.getInteger("battery_health") != null) {
                    battery.put(r.getUuid("device_id"), r.getInteger("battery_health"));
                }
            }
            Map<String, Double> pace = wearPace(s);
            Map<UUID, List<InsightRules.DiskState>> disks = new HashMap<>();
            for (Row r : s.query("SELECT device_id, name, status, temperature_c, wear_percent, power_on_hours"
                    + " FROM app.device_disk_health ORDER BY device_id, position")) {
                if (wanted.contains(r.getUuid("device_id"))) {
                    disks.computeIfAbsent(r.getUuid("device_id"), k -> new ArrayList<>()).add(new InsightRules.DiskState(
                            r.getString("name"), r.getString("status"), r.getInteger("temperature_c"),
                            r.getInteger("wear_percent"), r.getInteger("power_on_hours"),
                            pace.get(r.getUuid("device_id") + "|" + r.getString("name"))));
                }
            }
            Map<UUID, Set<String>> alerts = new HashMap<>();
            for (Row r : s.query("SELECT device_id, kind FROM app.device_alert WHERE closed_at IS NULL")) {
                if (wanted.contains(r.getUuid("device_id"))) {
                    alerts.computeIfAbsent(r.getUuid("device_id"), k -> new HashSet<>()).add(r.getString("kind"));
                }
            }
            Map<UUID, InsightRules.Signals> signals = signals(s, wanted);
            List<InsightRules.Stats> out = new ArrayList<>();
            for (Row d : shown) {
                UUID id = d.getUuid("id");
                Row n = numbers.get(id);
                out.add(new InsightRules.Stats(id, d.getString("name"), d.getString("os"), d.getString("state"),
                        d.getUuid("room_id"), d.getString("room_name"),
                        number(n, "recent_cpu"), integer(n, "recent_hours"), number(n, "base_cpu"),
                        number(n, "base_cpu_sd"), integer(n, "base_hours"),
                        number(n, "recent_memory"), number(n, "base_memory"), number(n, "base_memory_sd"),
                        number(n, "recent_net"), number(n, "base_net"),
                        number(n, "cpu30"), number(n, "cpu_peak30"), number(n, "memory30"), number(n, "memory_high30"),
                        n == null ? null : n.getLong("memory_total"), n == null ? null : n.getLong("disk_used"),
                        n == null ? null : n.getLong("disk_total"), number(n, "disk_slope"), number(n, "cpu_trend"),
                        battery.get(id), disks.getOrDefault(id, List.of()), alerts.getOrDefault(id, Set.of()),
                        signals.get(id)));
            }
            return List.copyOf(out);
        });
    }

    /**
     * Map 23.2: how fast each disk wears, in percent per 30 days, from its first and last daily reading of the last 90
     * days; only with at least {@link #WEAR_MIN_DAYS} days between them. Key: device id and disk name.
     */
    static Map<String, Double> wearPace(StorageSession s) {
        Map<String, Double> out = new HashMap<>();
        for (Row r : s.query("SELECT device_id, name, (last - first)::double precision AS grown, (last_day - first_day)"
                + " AS days FROM (SELECT device_id, name, min(day) AS first_day, max(day) AS last_day,"
                + " (array_agg(wear_percent ORDER BY day))[1] AS first, (array_agg(wear_percent ORDER BY day DESC))[1]"
                + " AS last FROM app.device_disk_day WHERE wear_percent IS NOT NULL AND day > current_date - 90"
                + " GROUP BY device_id, name) t WHERE last_day - first_day >= ?", WEAR_MIN_DAYS)) {
            out.put(r.getUuid("device_id") + "|" + r.getString("name"),
                    number(r, "grown") * 30 / r.getInteger("days"));
        }
        return out;
    }

    static final int WEAR_MIN_DAYS = 14;

    /**
     * One row of numbers per computer from the hourly table: the last 6 hours against the week before (anomalies),
     * 30 days of load, the free space trend of 14 days and the processor trend of 90 days.
     */
    private static Map<UUID, Row> numbers(StorageSession s, Set<UUID> wanted) {
        String cpu = "(CASE WHEN cpu_count > 0 THEN cpu_sum / cpu_count END)";
        String memory = "(CASE WHEN memory_count > 0 AND memory_total_bytes > 0 THEN (memory_used_sum / memory_count"
                + " / memory_total_bytes * 100)::double precision END)";
        String net = "((net_sent_bytes + net_received_bytes)::double precision)";
        String recent = "hour_start >= now() - interval '6 hours'";
        String base = "hour_start >= now() - interval '7 days' AND hour_start < now() - interval '6 hours'";
        String month = "hour_start >= now() - interval '30 days'";
        String epoch = "extract(epoch FROM hour_start)::double precision";
        List<Row> rows = s.query("SELECT device_id,"
                + " avg(" + cpu + ") FILTER (WHERE " + recent + ") AS recent_cpu,"
                + " count(" + cpu + ") FILTER (WHERE " + recent + ")::int AS recent_hours,"
                + " avg(" + cpu + ") FILTER (WHERE " + base + ") AS base_cpu,"
                + " stddev_samp(" + cpu + ") FILTER (WHERE " + base + ") AS base_cpu_sd,"
                + " count(" + cpu + ") FILTER (WHERE " + base + ")::int AS base_hours,"
                + " avg(" + memory + ") FILTER (WHERE " + recent + ") AS recent_memory,"
                + " avg(" + memory + ") FILTER (WHERE " + base + ") AS base_memory,"
                + " stddev_samp(" + memory + ") FILTER (WHERE " + base + ") AS base_memory_sd,"
                + " avg(" + net + ") FILTER (WHERE " + recent + ") AS recent_net,"
                + " avg(" + net + ") FILTER (WHERE " + base + ") AS base_net,"
                + " avg(" + cpu + ") FILTER (WHERE " + month + ") AS cpu30,"
                + " percentile_cont(0.95) WITHIN GROUP (ORDER BY " + cpu + ") FILTER (WHERE " + month
                + ") AS cpu_peak30,"
                + " avg(" + memory + ") FILTER (WHERE " + month + ") AS memory30,"
                + " avg(CASE WHEN " + memory + " > 85 THEN 1.0 WHEN " + memory + " IS NOT NULL THEN 0.0 END)"
                + " FILTER (WHERE " + month + ")::double precision AS memory_high30,"
                + " max(memory_total_bytes) FILTER (WHERE " + month + ") AS memory_total,"
                + " (array_agg(disk_used_max ORDER BY hour_start DESC) FILTER (WHERE disk_used_max IS NOT NULL))[1]"
                + " AS disk_used,"
                + " (array_agg(disk_total_bytes ORDER BY hour_start DESC) FILTER (WHERE disk_total_bytes IS NOT NULL))[1]"
                + " AS disk_total,"
                + " CASE WHEN count(disk_used_max) FILTER (WHERE hour_start >= now() - interval '14 days') >= 48 THEN"
                + " regr_slope(disk_used_max::double precision, " + epoch + ") FILTER (WHERE hour_start >= now()"
                + " - interval '14 days') * 86400 END AS disk_slope,"
                + " CASE WHEN count(" + cpu + ") >= 336 THEN regr_slope(" + cpu + ", " + epoch + ") * 86400 END"
                + " AS cpu_trend"
                + " FROM app.device_metric_hour WHERE hour_start >= now() - interval '2160 hours'"
                + " GROUP BY device_id");
        Map<UUID, Row> out = new HashMap<>();
        for (Row r : rows) {
            if (wanted.contains(r.getUuid("device_id"))) {
                out.put(r.getUuid("device_id"), r);
            }
        }
        return out;
    }

    /**
     * D-281: per computer the network quality of the last 6 hours and the usual connection time of the week, the
     * programs' average use over the samples of the last 6 hours, the updates of the last 7 days and the errors of the
     * last 24 hours against a usual day of the 7 days before.
     */
    private static Map<UUID, InsightRules.Signals> signals(StorageSession s, Set<UUID> wanted) {
        Map<UUID, Row> quality = new HashMap<>();
        for (Row r : s.query("SELECT device_id,"
                + " count(*) FILTER (WHERE received_at >= now() - interval '6 hours' AND server_loss IS NOT NULL)::int"
                + " AS samples,"
                + " avg(server_ms) FILTER (WHERE received_at >= now() - interval '6 hours')::double precision AS server_ms,"
                + " avg(server_loss) FILTER (WHERE received_at >= now() - interval '6 hours')::double precision"
                + " AS server_loss,"
                + " avg(gateway_ms) FILTER (WHERE received_at >= now() - interval '6 hours')::double precision"
                + " AS gateway_ms,"
                + " avg(gateway_loss) FILTER (WHERE received_at >= now() - interval '6 hours')::double precision"
                + " AS gateway_loss,"
                + " percentile_cont(0.5) WITHIN GROUP (ORDER BY server_ms) FILTER (WHERE received_at < now()"
                + " - interval '6 hours') AS usual_server_ms"
                + " FROM app.device_metric WHERE received_at >= now() - interval '7 days' GROUP BY device_id")) {
            if (wanted.contains(r.getUuid("device_id"))) {
                quality.put(r.getUuid("device_id"), r);
            }
        }
        Map<UUID, List<InsightRules.ProgramUse>> programs = new HashMap<>();
        for (Row r : s.query("WITH p AS (SELECT * FROM app.device_program_sample"
                + " WHERE received_at >= now() - interval '6 hours'),"
                + " n AS (SELECT device_id, count(DISTINCT received_at)::double precision AS samples FROM p"
                + " GROUP BY device_id)"
                + " SELECT p.device_id, p.name, (sum(p.cpu) / n.samples)::double precision AS cpu,"
                + " (sum(p.memory_bytes) / n.samples)::bigint AS memory"
                + " FROM p JOIN n ON n.device_id = p.device_id GROUP BY p.device_id, p.name, n.samples"
                + " ORDER BY p.device_id, cpu DESC, p.name")) {
            if (wanted.contains(r.getUuid("device_id"))) {
                programs.computeIfAbsent(r.getUuid("device_id"), k -> new ArrayList<>()).add(
                        new InsightRules.ProgramUse(r.getString("name"), number(r, "cpu"), r.getLong("memory")));
            }
        }
        Map<UUID, List<InsightRules.RecentUpdate>> updates = new HashMap<>();
        for (Row r : s.query("SELECT device_id, name, (extract(epoch FROM now() - installed_at) / 86400)::double"
                + " precision AS days FROM app.device_update WHERE installed_at >= now() - interval '7 days'"
                + " ORDER BY device_id, installed_at DESC, name")) {
            if (wanted.contains(r.getUuid("device_id"))) {
                updates.computeIfAbsent(r.getUuid("device_id"), k -> new ArrayList<>()).add(
                        new InsightRules.RecentUpdate(r.getString("name"), number(r, "days")));
            }
        }
        Map<UUID, List<InsightRules.ErrorBurst>> errors = new HashMap<>();
        for (Row r : s.query("SELECT device_id, source, event_id,"
                + " coalesce(sum(count) FILTER (WHERE received_at >= now() - interval '24 hours'), 0)::int AS recent,"
                + " (coalesce(sum(count) FILTER (WHERE received_at < now() - interval '24 hours'), 0) / 7.0)::double"
                + " precision AS usual"
                + " FROM app.device_error_count WHERE received_at >= now() - interval '8 days'"
                + " GROUP BY device_id, source, event_id ORDER BY device_id, recent DESC, source, event_id")) {
            if (wanted.contains(r.getUuid("device_id"))) {
                errors.computeIfAbsent(r.getUuid("device_id"), k -> new ArrayList<>()).add(new InsightRules.ErrorBurst(
                        r.getString("source"), r.getInteger("event_id"), r.getInteger("recent"), number(r, "usual")));
            }
        }
        Map<UUID, InsightRules.Signals> out = new HashMap<>();
        for (UUID d : wanted) {
            Row q = quality.get(d);
            out.put(d, new InsightRules.Signals(integer(q, "samples"), number(q, "server_ms"), number(q, "server_loss"),
                    number(q, "gateway_ms"), number(q, "gateway_loss"), number(q, "usual_server_ms"),
                    programs.getOrDefault(d, List.of()), updates.getOrDefault(d, List.of()),
                    errors.getOrDefault(d, List.of())));
        }
        return out;
    }

    private static Double number(Row r, String column) {
        if (r == null) {
            return null;
        }
        Object v = r.values().get(column);
        return v == null ? null : ((Number) v).doubleValue();
    }

    private static Integer integer(Row r, String column) {
        if (r == null) {
            return null;
        }
        Object v = r.values().get(column);
        return v == null ? null : ((Number) v).intValue();
    }
}
