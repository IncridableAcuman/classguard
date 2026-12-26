package uz.classguard.device.internal;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import uz.classguard.device.api.AgentIdentity;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;

/**
 * Technical metrics and health of devices (map section 10, D-205 to D-208).
 * <ul>
 * <li>{@code PUT /agent/v1/metrics}: every 5 minutes the agent sends processor use (average and highest of the
 * period), memory, system disk, network bytes of the period, system and agent uptime, and whether applying the
 * website rules fails (D-205; nothing about processes, sites, files or accounts). The device comes only from the key
 * of the TLS connection; only an active device that is not a suspected copy may send. A sample less than
 * {@link #MIN_GAP} after the last one is refused (429 with a waiting time), so a device stores at most 2,016 samples
 * in 7 days. The server time of receipt is the time of a sample.</li>
 * <li>Retention (D-206): a sample also adds to its hour; when the device reports, its samples older than
 * {@link #KEEP_SAMPLES} and hours older than {@link #KEEP_HOURS} are removed in the same transaction.</li>
 * <li>Health (D-207): rules on the latest data, computed when read: system disk free below 10 % (warning) or 5 %
 * (critical); memory or processor above 90 % in the last three samples (15 minutes); applying the rules fails; the
 * agent started three times or more in 24 hours; an online device without a sample for 15 minutes; offline for more
 * than 24 hours.</li>
 * <li>Reading needs {@code device.read}; a limited reader (D-186) sees only devices in rooms of its scope.</li>
 * </ul>
 */
public class DeviceMetrics {

    static final Duration MIN_GAP = Duration.ofMinutes(4);
    static final Duration KEEP_SAMPLES = Duration.ofDays(7);
    static final Duration KEEP_HOURS = Duration.ofDays(90);
    static final Duration FRESH = Duration.ofMinutes(20);
    static final Duration ONLINE_LIMIT = Duration.ofSeconds(90);
    static final long MAX_BYTES = 1L << 50;
    static final long MAX_UPTIME = 20L * 365 * 24 * 3600;

    /** One sample as the agent sends it; every value but the period may be absent (could not be read). */
    public record Sample(Integer periodSeconds, Double cpuAvg, Double cpuMax, Long memoryUsedBytes,
            Long memoryTotalBytes, Long diskUsedBytes, Long diskTotalBytes, Long netSentBytes, Long netReceivedBytes,
            Long uptimeSeconds, Long agentUptimeSeconds, Boolean rulesFailing) {
    }

    public sealed interface Outcome {
        record Stored() implements Outcome {
        }

        /** 429: the last sample is too recent; send again after {@code retryAfter}. */
        record TooSoon(Duration retryAfter) implements Outcome {
        }

        record NotActive() implements Outcome {
        }

        record Refused() implements Outcome {
        }

        record Suspended() implements Outcome {
        }

        record Invalid(String field) implements Outcome {
        }
    }

    /** One point of a series: a sample (24 hours) or an hour (7 and 90 days). */
    public record Point(Instant at, Double cpuAvg, Double cpuMax, Long memoryUsedBytes, Long memoryTotalBytes,
            Long diskUsedBytes, Long diskTotalBytes, Long netSentBytes, Long netReceivedBytes) {
    }

    /** One health finding: a kind of D-207 and its level ({@code warning} or {@code critical}). */
    public record Issue(String kind, String level) {
    }

    /** The latest state of a device. */
    public record Latest(Instant receivedAt, Long uptimeSeconds, Long agentUptimeSeconds, Boolean rulesFailing,
            Double cpuAvg, Long memoryUsedBytes, Long memoryTotalBytes, Long diskUsedBytes, Long diskTotalBytes) {
    }

    public record Series(String range, Latest latest, List<Issue> issues, List<Point> points) {
    }

    /** One device of the monitoring view. */
    public record Watched(UUID device, String name, String os, String state, String connection, Instant lastSeen,
            String agentVersion, UUID room, String roomName, UUID branch, String branchName, Latest latest,
            List<Issue> issues) {
    }

    public record Overview(Instant serverTime, List<Watched> devices) {
    }

    public static final List<String> RANGES = List.of("24h", "7d", "90d");

    private final Storage storage;
    private final AgentIdentity identity;

    public DeviceMetrics(Storage storage, AgentIdentity identity) {
        this.storage = storage;
        this.identity = identity;
    }

    // ---------------------------------------------------------------- receiving

    public Outcome report(Sample sample, Object connectionCertificates) {
        Optional<String> invalid = check(sample);
        if (invalid.isPresent()) {
            return new Outcome.Invalid(invalid.get());
        }
        Optional<AgentIdentity.Claim> claim = identity.claim(connectionCertificates);
        if (claim.isEmpty()) {
            return new Outcome.Refused();
        }
        OrganizationId organization = claim.get().organization();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> switch (identity.check(s, claim.get(),
                true)) {
            case AgentIdentity.Check.Refused r -> new Outcome.Refused();
            case AgentIdentity.Check.Suspended x -> new Outcome.Suspended();
            case AgentIdentity.Check.Valid v -> store(s, organization, v, sample);
        });
    }

    static Optional<String> check(Sample s) {
        if (s.periodSeconds() == null || s.periodSeconds() < 30 || s.periodSeconds() > 3600) {
            return Optional.of("periodSeconds");
        }
        if (!percent(s.cpuAvg())) {
            return Optional.of("cpuAvg");
        }
        if (!percent(s.cpuMax()) || (s.cpuMax() != null && s.cpuAvg() != null && s.cpuMax() < s.cpuAvg())) {
            return Optional.of("cpuMax");
        }
        if (!bytes(s.memoryTotalBytes(), false)) {
            return Optional.of("memoryTotalBytes");
        }
        if (!bytes(s.memoryUsedBytes(), true) || (s.memoryUsedBytes() != null && s.memoryTotalBytes() != null
                && s.memoryUsedBytes() > s.memoryTotalBytes())) {
            return Optional.of("memoryUsedBytes");
        }
        if (!bytes(s.diskTotalBytes(), false)) {
            return Optional.of("diskTotalBytes");
        }
        if (!bytes(s.diskUsedBytes(), true) || (s.diskUsedBytes() != null && s.diskTotalBytes() != null
                && s.diskUsedBytes() > s.diskTotalBytes())) {
            return Optional.of("diskUsedBytes");
        }
        if (!bytes(s.netSentBytes(), true)) {
            return Optional.of("netSentBytes");
        }
        if (!bytes(s.netReceivedBytes(), true)) {
            return Optional.of("netReceivedBytes");
        }
        if (s.uptimeSeconds() != null && (s.uptimeSeconds() < 0 || s.uptimeSeconds() > MAX_UPTIME)) {
            return Optional.of("uptimeSeconds");
        }
        if (s.agentUptimeSeconds() != null && (s.agentUptimeSeconds() < 0 || s.agentUptimeSeconds() > MAX_UPTIME)) {
            return Optional.of("agentUptimeSeconds");
        }
        return Optional.empty();
    }

    private static boolean percent(Double v) {
        return v == null || (!v.isNaN() && v >= 0 && v <= 100);
    }

    private static boolean bytes(Long v, boolean zeroAllowed) {
        return v == null || (v <= MAX_BYTES && (zeroAllowed ? v >= 0 : v > 0));
    }

    private Outcome store(StorageSession s, OrganizationId organization, AgentIdentity.Check.Valid device,
            Sample m) {
        boolean copy = s.queryOne("SELECT suspected_copy FROM app.device WHERE id = ?", device.device())
                .map(r -> Boolean.TRUE.equals(r.getBoolean("suspected_copy"))).orElse(true);
        if (!"active".equals(device.state()) || copy) {
            return new Outcome.NotActive();
        }
        Instant now = s.queryOne("SELECT now() AS now").map(r -> r.getInstant("now"))
                .orElseThrow(() -> new IllegalStateException("metrics: no database time"));
        Optional<Instant> last = s.queryOne("SELECT max(received_at) AS last FROM app.device_metric"
                + " WHERE device_id = ?", device.device()).map(r -> r.getInstant("last"));
        if (last.isPresent() && last.get() != null && last.get().plus(MIN_GAP).isAfter(now)) {
            Duration wait = Duration.between(now, last.get().plus(MIN_GAP));
            return new Outcome.TooSoon(wait.isNegative() || wait.isZero() ? Duration.ofSeconds(1) : wait);
        }
        s.update("INSERT INTO app.device_metric (organization_id, device_id, received_at, period_seconds, cpu_avg,"
                + " cpu_max, memory_used_bytes, memory_total_bytes, disk_used_bytes, disk_total_bytes, net_sent_bytes,"
                + " net_received_bytes, uptime_seconds, agent_uptime_seconds, rules_failing)"
                + " VALUES (?, ?, ?, ?, ?::float8, ?::float8, ?, ?, ?, ?, ?, ?, ?, ?, ?)", organization, device.device(),
                now, m.periodSeconds(), text(m.cpuAvg()), text(m.cpuMax()), m.memoryUsedBytes(), m.memoryTotalBytes(),
                m.diskUsedBytes(), m.diskTotalBytes(), m.netSentBytes(), m.netReceivedBytes(), m.uptimeSeconds(),
                m.agentUptimeSeconds(), m.rulesFailing());
        s.update("INSERT INTO app.device_metric_hour AS h (organization_id, device_id, hour_start, samples, cpu_sum,"
                + " cpu_count, cpu_max, memory_used_sum, memory_count, memory_used_max, memory_total_bytes,"
                + " disk_used_max, disk_total_bytes, net_sent_bytes, net_received_bytes)"
                + " VALUES (?, ?, date_trunc('hour', ?::timestamptz), 1, coalesce(?::float8, 0), ?, ?::float8,"
                + " coalesce(?::bigint, 0), ?, ?::bigint, ?::bigint, ?::bigint, ?::bigint, coalesce(?::bigint, 0),"
                + " coalesce(?::bigint, 0))"
                + " ON CONFLICT (organization_id, device_id, hour_start) DO UPDATE SET samples = h.samples + 1,"
                + " cpu_sum = h.cpu_sum + excluded.cpu_sum, cpu_count = h.cpu_count + excluded.cpu_count,"
                + " cpu_max = greatest(h.cpu_max, excluded.cpu_max),"
                + " memory_used_sum = h.memory_used_sum + excluded.memory_used_sum,"
                + " memory_count = h.memory_count + excluded.memory_count,"
                + " memory_used_max = greatest(h.memory_used_max, excluded.memory_used_max),"
                + " memory_total_bytes = coalesce(excluded.memory_total_bytes, h.memory_total_bytes),"
                + " disk_used_max = greatest(h.disk_used_max, excluded.disk_used_max),"
                + " disk_total_bytes = coalesce(excluded.disk_total_bytes, h.disk_total_bytes),"
                + " net_sent_bytes = least(h.net_sent_bytes + excluded.net_sent_bytes, " + MAX_BYTES + "),"
                + " net_received_bytes = least(h.net_received_bytes + excluded.net_received_bytes, " + MAX_BYTES + ")",
                organization, device.device(), now, text(m.cpuAvg()), m.cpuAvg() == null ? 0 : 1,
                text(m.cpuMax() != null ? m.cpuMax() : m.cpuAvg()), m.memoryUsedBytes(), m.memoryUsedBytes() == null ? 0 : 1,
                m.memoryUsedBytes(), m.memoryTotalBytes(), m.diskUsedBytes(), m.diskTotalBytes(), m.netSentBytes(),
                m.netReceivedBytes());
        s.update("DELETE FROM app.device_metric WHERE device_id = ? AND received_at < ?", device.device(),
                now.minus(KEEP_SAMPLES));
        s.update("DELETE FROM app.device_metric_hour WHERE device_id = ? AND hour_start < ?", device.device(),
                now.minus(KEEP_HOURS));
        return new Outcome.Stored();
    }

    // ---------------------------------------------------------------- reading

    /** The series of one device for a range of {@link #RANGES}; empty for an unknown or unreached device. */
    public Optional<Series> series(ConsolePrincipal reader, UUID device, String range) {
        OrganizationId organization = organization(reader);
        if (!RANGES.contains(range)) {
            throw new IllegalArgumentException("range");
        }
        return storage.inOrganization(organization, Access.READ_ONLY, s -> {
            Optional<Row> found = s.queryOne("SELECT d.id, d.state, d.last_seen_at, m.room_id FROM app.device d"
                    + " LEFT JOIN app.room_device m ON m.organization_id = d.organization_id AND m.device_id = d.id"
                    + " WHERE d.id = ?", device);
            if (found.isEmpty() || !reaches(reader, found.get().getUuid("room_id"))) {
                return Optional.<Series>empty();
            }
            Instant now = now(s);
            List<Point> points = new ArrayList<>();
            if ("24h".equals(range)) {
                for (Row r : s.query("SELECT received_at, cpu_avg, cpu_max, memory_used_bytes, memory_total_bytes,"
                        + " disk_used_bytes, disk_total_bytes, net_sent_bytes, net_received_bytes FROM app.device_metric"
                        + " WHERE device_id = ? AND received_at >= ? ORDER BY received_at", device,
                        now.minus(Duration.ofHours(24)))) {
                    points.add(new Point(r.getInstant("received_at"), number(r, "cpu_avg"), number(r, "cpu_max"),
                            r.getLong("memory_used_bytes"), r.getLong("memory_total_bytes"),
                            r.getLong("disk_used_bytes"), r.getLong("disk_total_bytes"), r.getLong("net_sent_bytes"),
                            r.getLong("net_received_bytes")));
                }
            } else {
                Duration span = "7d".equals(range) ? Duration.ofDays(7) : Duration.ofDays(90);
                for (Row r : s.query("SELECT hour_start, CASE WHEN cpu_count > 0 THEN cpu_sum / cpu_count END AS"
                        + " cpu_avg, cpu_max, CASE WHEN memory_count > 0 THEN round(memory_used_sum / memory_count)"
                        + "::bigint END AS memory_used, memory_total_bytes, disk_used_max, disk_total_bytes,"
                        + " net_sent_bytes, net_received_bytes FROM app.device_metric_hour WHERE device_id = ?"
                        + " AND hour_start >= ? ORDER BY hour_start", device, now.minus(span))) {
                    points.add(new Point(r.getInstant("hour_start"), number(r, "cpu_avg"), number(r, "cpu_max"),
                            r.getLong("memory_used"), r.getLong("memory_total_bytes"), r.getLong("disk_used_max"),
                            r.getLong("disk_total_bytes"), r.getLong("net_sent_bytes"),
                            r.getLong("net_received_bytes")));
                }
            }
            Recent recent = recent(s, List.of(device), now).getOrDefault(device, Recent.NONE);
            List<Issue> issues = issues(found.get().getString("state"), found.get().getInstant("last_seen_at"),
                    recent, now);
            return Optional.of(new Series(range, recent.latest(), issues, List.copyOf(points)));
        });
    }

    /** Every pending or active device the reader reaches, optionally of one branch or room, with its health. */
    public Overview overview(ConsolePrincipal reader, UUID branch, UUID room) {
        OrganizationId organization = organization(reader);
        return storage.inOrganization(organization, Access.READ_ONLY, s -> {
            Instant now = now(s);
            List<Row> rows = s.query("SELECT d.id, d.name, d.os, d.state, d.last_seen_at, d.agent_version,"
                    + " r.id AS room_id, r.name AS room_name, b.id AS branch_id, b.name AS branch_name"
                    + " FROM app.device d"
                    + " LEFT JOIN app.room_device m ON m.organization_id = d.organization_id AND m.device_id = d.id"
                    + " LEFT JOIN app.room r ON r.organization_id = m.organization_id AND r.id = m.room_id"
                    + " LEFT JOIN app.branch b ON b.organization_id = r.organization_id AND b.id = r.branch_id"
                    + " WHERE d.state IN ('pending', 'active') ORDER BY lower(d.name), d.id");
            List<Row> shown = rows.stream().filter(r -> reaches(reader, r.getUuid("room_id"))
                    && (branch == null || branch.equals(r.getUuid("branch_id")))
                    && (room == null || room.equals(r.getUuid("room_id")))).toList();
            Map<UUID, Recent> recent = recent(s, shown.stream().map(r -> r.getUuid("id")).toList(), now);
            List<Watched> devices = new ArrayList<>();
            for (Row r : shown) {
                Recent rc = recent.getOrDefault(r.getUuid("id"), Recent.NONE);
                Instant lastSeen = r.getInstant("last_seen_at");
                devices.add(new Watched(r.getUuid("id"), r.getString("name"), r.getString("os"), r.getString("state"),
                        connection(lastSeen, now), lastSeen, r.getString("agent_version"), r.getUuid("room_id"),
                        r.getString("room_name"), r.getUuid("branch_id"), r.getString("branch_name"), rc.latest(),
                        issues(r.getString("state"), lastSeen, rc, now)));
            }
            return new Overview(now, List.copyOf(devices));
        });
    }

    /**
     * The D-207 findings of every active device of the organization, in the caller's transaction (organization
     * context); a device without findings is left out. Used by the alert job (map section 12).
     */
    static Map<UUID, List<Issue>> healthOfAll(StorageSession s, Instant now) {
        List<Row> rows = s.query("SELECT id, state, last_seen_at FROM app.device WHERE state = 'active'");
        Map<UUID, Recent> recent = recent(s, rows.stream().map(r -> r.getUuid("id")).toList(), now);
        Map<UUID, List<Issue>> found = new LinkedHashMap<>();
        for (Row r : rows) {
            List<Issue> issues = issues(r.getString("state"), r.getInstant("last_seen_at"),
                    recent.getOrDefault(r.getUuid("id"), Recent.NONE), now);
            if (!issues.isEmpty()) {
                found.put(r.getUuid("id"), issues);
            }
        }
        return found;
    }

    // ---------------------------------------------------------------- health

    /** The last three samples of a device (newest first) and how often its agent started in 24 hours. */
    record Recent(List<Row> lastThree, int agentStarts) {
        static final Recent NONE = new Recent(List.of(), 0);

        Latest latest() {
            if (lastThree.isEmpty()) {
                return null;
            }
            Row r = lastThree.get(0);
            return new Latest(r.getInstant("received_at"), r.getLong("uptime_seconds"),
                    r.getLong("agent_uptime_seconds"), r.getBoolean("rules_failing"), number(r, "cpu_avg"),
                    r.getLong("memory_used_bytes"), r.getLong("memory_total_bytes"), r.getLong("disk_used_bytes"),
                    r.getLong("disk_total_bytes"));
        }
    }

    private static Map<UUID, Recent> recent(StorageSession s, List<UUID> devices, Instant now) {
        Map<UUID, Recent> found = new LinkedHashMap<>();
        if (devices.isEmpty()) {
            return found;
        }
        Map<UUID, List<Row>> last = new LinkedHashMap<>();
        for (Row r : s.query("SELECT * FROM (SELECT device_id, received_at, period_seconds, cpu_avg, memory_used_bytes,"
                + " memory_total_bytes, disk_used_bytes, disk_total_bytes, uptime_seconds, agent_uptime_seconds,"
                + " rules_failing, row_number() OVER (PARTITION BY device_id ORDER BY received_at DESC) AS n"
                + " FROM app.device_metric WHERE received_at >= ?) x WHERE n <= 3 ORDER BY device_id, n",
                now.minus(Duration.ofDays(1)))) {
            last.computeIfAbsent(r.getUuid("device_id"), d -> new ArrayList<>()).add(r);
        }
        Map<UUID, Integer> starts = new LinkedHashMap<>();
        // An agent that has run for less than its period plus a minute started within that period.
        for (Row r : s.query("SELECT device_id, count(*) AS n FROM app.device_metric WHERE received_at >= ?"
                + " AND agent_uptime_seconds IS NOT NULL AND agent_uptime_seconds < period_seconds + 60"
                + " GROUP BY device_id", now.minus(Duration.ofDays(1)))) {
            starts.put(r.getUuid("device_id"), r.getLong("n").intValue());
        }
        java.util.Set<UUID> wanted = new java.util.HashSet<>(devices);
        for (UUID d : wanted) {
            List<Row> rows = last.getOrDefault(d, List.of());
            found.put(d, new Recent(List.copyOf(rows), starts.getOrDefault(d, 0)));
        }
        return found;
    }

    /** D-207 on the latest data. */
    static List<Issue> issues(String state, Instant lastSeen, Recent recent, Instant now) {
        List<Issue> issues = new ArrayList<>();
        String connection = connection(lastSeen, now);
        if (!"active".equals(state)) {
            return List.of();
        }
        if ("offline".equals(connection) && lastSeen.plus(Duration.ofHours(24)).isBefore(now)) {
            issues.add(new Issue("offline_long", "warning"));
        }
        List<Row> fresh = recent.lastThree().stream()
                .filter(r -> !r.getInstant("received_at").plus(FRESH).isBefore(now)).toList();
        if ("online".equals(connection) && (recent.lastThree().isEmpty()
                || recent.lastThree().get(0).getInstant("received_at").plus(Duration.ofMinutes(15)).isBefore(now))) {
            issues.add(new Issue("metrics_missing", "warning"));
        }
        if (!fresh.isEmpty()) {
            Row latest = fresh.get(0);
            Long used = latest.getLong("disk_used_bytes");
            Long total = latest.getLong("disk_total_bytes");
            if (used != null && total != null && total > 0) {
                double free = (total - used) * 100.0 / total;
                if (free < 5) {
                    issues.add(new Issue("disk_low", "critical"));
                } else if (free < 10) {
                    issues.add(new Issue("disk_low", "warning"));
                }
            }
            if (fresh.size() == 3 && fresh.stream().allMatch(r -> {
                Long u = r.getLong("memory_used_bytes");
                Long t = r.getLong("memory_total_bytes");
                return u != null && t != null && t > 0 && u * 100.0 / t > 90;
            })) {
                issues.add(new Issue("memory_high", "warning"));
            }
            if (fresh.size() == 3 && fresh.stream().allMatch(r -> {
                Double c = number(r, "cpu_avg");
                return c != null && c > 90;
            })) {
                issues.add(new Issue("cpu_high", "warning"));
            }
            if (Boolean.TRUE.equals(latest.getBoolean("rules_failing"))) {
                issues.add(new Issue("rules_failing", "critical"));
            }
        }
        if (recent.agentStarts() >= 3) {
            issues.add(new Issue("agent_restarts", "warning"));
        }
        return List.copyOf(issues);
    }

    static String connection(Instant lastSeen, Instant now) {
        if (lastSeen == null) {
            return "never_connected";
        }
        return lastSeen.plus(ONLINE_LIMIT).isBefore(now) ? "offline" : "online";
    }

    // ---------------------------------------------------------------- helpers

    /** The storage takes no floating-point parameter: a checked finite number goes as text and is cast in SQL. */
    private static String text(Double v) {
        return v == null ? null : Double.toString(v);
    }

    private static Double number(Row r, String column) {
        Object v = r.values().get(column);
        return v == null ? null : ((Number) v).doubleValue();
    }

    private static Instant now(StorageSession s) {
        return s.queryOne("SELECT now() AS now").map(r -> r.getInstant("now"))
                .orElseThrow(() -> new IllegalStateException("metrics: no database time"));
    }

    private static boolean reaches(ConsolePrincipal reader, UUID room) {
        return reader.scope().organizationWide() || (room != null && reader.scope().reachesRoom(room));
    }

    private static OrganizationId organization(ConsolePrincipal p) {
        if (p == null || p.organization() == null || !p.permissions().contains("device.read")) {
            throw new IllegalStateException("metrics: not a user with device.read");
        }
        return p.organization();
    }
}
