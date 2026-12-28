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
            Long uptimeSeconds, Long agentUptimeSeconds, Boolean rulesFailing, Health health, Insight insight) {

        /** A sample without the data of D-281. */
        public Sample(Integer periodSeconds, Double cpuAvg, Double cpuMax, Long memoryUsedBytes, Long memoryTotalBytes,
                Long diskUsedBytes, Long diskTotalBytes, Long netSentBytes, Long netReceivedBytes, Long uptimeSeconds,
                Long agentUptimeSeconds, Boolean rulesFailing, Health health) {
            this(periodSeconds, cpuAvg, cpuMax, memoryUsedBytes, memoryTotalBytes, diskUsedBytes, diskTotalBytes,
                    netSentBytes, netReceivedBytes, uptimeSeconds, agentUptimeSeconds, rulesFailing, health, null);
        }

        /** A sample without a disk and battery reading. */
        public Sample(Integer periodSeconds, Double cpuAvg, Double cpuMax, Long memoryUsedBytes, Long memoryTotalBytes,
                Long diskUsedBytes, Long diskTotalBytes, Long netSentBytes, Long netReceivedBytes, Long uptimeSeconds,
                Long agentUptimeSeconds, Boolean rulesFailing) {
            this(periodSeconds, cpuAvg, cpuMax, memoryUsedBytes, memoryTotalBytes, diskUsedBytes, diskTotalBytes,
                    netSentBytes, netReceivedBytes, uptimeSeconds, agentUptimeSeconds, rulesFailing, null, null);
        }
    }

    /**
     * Map 23 part 2 (D-281): the network quality of the sample, the busiest programs of the period and, about once an
     * hour, the updates and error counts; each part may be absent.
     */
    public record Insight(Quality quality, List<BusyProgram> programs, Events events) {
    }

    /** Connection time (milliseconds) and the percent of failed attempts to the server and to the gateway. */
    public record Quality(Double serverMs, Integer serverLoss, Double gatewayMs, Integer gatewayLoss) {
    }

    /** One of the busiest programs, by name only, with its processor percent and memory. */
    public record BusyProgram(String name, Double cpu, Long memoryBytes) {
    }

    /** The updates of the last 30 days and the error counts from {@code since} to {@code until}. */
    public record Events(Instant since, Instant until, List<Update> updates, List<ErrorCount> errors) {
    }

    public record Update(String name, Instant installedAt) {
    }

    public record ErrorCount(String source, Integer id, Integer count) {
    }

    static final int MAX_BUSY_PROGRAMS = 8;
    static final int MAX_UPDATES = 20;
    static final int MAX_ERROR_SOURCES = 30;
    static final Duration KEEP_UPDATES = Duration.ofDays(90);
    static final Duration KEEP_ERRORS = Duration.ofDays(30);

    /** Map 10.9 (D-271): the disks and the battery as the computer's system reports them; absent parts unknown. */
    public record Health(List<Disk> disks, Battery battery) {
    }

    /** One physical disk: its own verdict ({@link #DISK_STATES}), temperature, wear and power-on hours. */
    public record Disk(String name, String model, String status, Integer temperatureC, Integer wearPercent,
            Integer powerOnHours) {
    }

    public record Battery(Integer chargePercent, Integer healthPercent, Integer cycles, Boolean onPower) {
    }

    /** The latest stored reading of a device. */
    public record HealthState(Instant readAt, Battery battery, List<Disk> disks) {
    }

    public static final List<String> DISK_STATES = List.of("ok", "warning", "failing", "unknown");
    /** A reading older than this raises no problem any more. */
    static final Duration HEALTH_FRESH = Duration.ofDays(3);
    static final int WORN_DISK = 90;
    static final int HOT_DISK = 70;
    static final int WORN_BATTERY = 50;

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

    public record Series(String range, Latest latest, List<Issue> issues, List<Point> points, HealthState health) {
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
        if (s.health() != null) {
            Optional<String> bad = check(s.health());
            if (bad.isPresent()) {
                return bad;
            }
        }
        return s.insight() == null ? Optional.empty() : check(s.insight());
    }

    static Optional<String> check(Insight x) {
        Quality q = x.quality();
        if (q != null && (!milliseconds(q.serverMs()) || !within(q.serverLoss(), 0, 100)
                || !milliseconds(q.gatewayMs()) || !within(q.gatewayLoss(), 0, 100))) {
            return Optional.of("quality");
        }
        List<BusyProgram> programs = x.programs() == null ? List.of() : x.programs();
        if (programs.size() > MAX_BUSY_PROGRAMS) {
            return Optional.of("programs");
        }
        java.util.Set<String> names = new java.util.HashSet<>();
        for (int i = 0; i < programs.size(); i++) {
            BusyProgram p = programs.get(i);
            if (p == null || !name(p.name()) || !names.add(p.name().strip()) || p.cpu() == null || !percent(p.cpu())
                    || p.memoryBytes() == null || !bytes(p.memoryBytes(), true)) {
                return Optional.of("programs[" + (i + 1) + "]");
            }
        }
        Events e = x.events();
        if (e == null) {
            return Optional.empty();
        }
        if (e.since() == null || e.until() == null || e.since().isAfter(e.until())
                || Duration.between(e.since(), e.until()).compareTo(Duration.ofHours(25)) > 0) {
            return Optional.of("events");
        }
        List<Update> updates = e.updates() == null ? List.of() : e.updates();
        if (updates.size() > MAX_UPDATES) {
            return Optional.of("events.updates");
        }
        for (int i = 0; i < updates.size(); i++) {
            Update u = updates.get(i);
            if (u == null || !name(u.name()) || u.installedAt() == null) {
                return Optional.of("events.updates[" + (i + 1) + "]");
            }
        }
        List<ErrorCount> errors = e.errors() == null ? List.of() : e.errors();
        if (errors.size() > MAX_ERROR_SOURCES) {
            return Optional.of("events.errors");
        }
        java.util.Set<String> keys = new java.util.HashSet<>();
        for (int i = 0; i < errors.size(); i++) {
            ErrorCount c = errors.get(i);
            if (c == null || !name(c.source()) || c.id() == null || c.id() < 0 || c.count() == null || c.count() < 1
                    || c.count() > 1_000_000 || !keys.add(c.source().strip() + "\u0000" + c.id())) {
                return Optional.of("events.errors[" + (i + 1) + "]");
            }
        }
        return Optional.empty();
    }

    private static boolean name(String v) {
        return v != null && !v.isBlank() && v.strip().length() <= 100 && v.chars().noneMatch(c -> c < 0x20 || c == 0x7f);
    }

    private static boolean milliseconds(Double v) {
        return v == null || (!v.isNaN() && v >= 0 && v <= 60_000);
    }

    static Optional<String> check(Health h) {
        List<Disk> disks = h.disks() == null ? List.of() : h.disks();
        if (disks.size() > 16) {
            return Optional.of("health.disks");
        }
        for (int i = 0; i < disks.size(); i++) {
            Disk d = disks.get(i);
            if (d == null || d.name() == null || d.name().isBlank() || d.name().length() > 100
                    || (d.model() != null && d.model().length() > 100) || !DISK_STATES.contains(d.status())
                    || !within(d.temperatureC(), -40, 150) || !within(d.wearPercent(), 0, 100)
                    || !within(d.powerOnHours(), 0, 1_000_000)) {
                return Optional.of("health.disks[" + (i + 1) + "]");
            }
        }
        Battery b = h.battery();
        if (b != null && (!within(b.chargePercent(), 0, 100) || !within(b.healthPercent(), 0, 100)
                || !within(b.cycles(), 1, 100_000))) {
            return Optional.of("health.battery");
        }
        return Optional.empty();
    }

    private static boolean within(Integer v, int lo, int hi) {
        return v == null || (v >= lo && v <= hi);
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
                + " net_received_bytes, uptime_seconds, agent_uptime_seconds, rules_failing, server_ms, server_loss,"
                + " gateway_ms, gateway_loss)"
                + " VALUES (?, ?, ?, ?, ?::float8, ?::float8, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?::real, ?, ?::real, ?)",
                organization, device.device(), now, m.periodSeconds(), text(m.cpuAvg()), text(m.cpuMax()),
                m.memoryUsedBytes(), m.memoryTotalBytes(), m.diskUsedBytes(), m.diskTotalBytes(), m.netSentBytes(),
                m.netReceivedBytes(), m.uptimeSeconds(), m.agentUptimeSeconds(), m.rulesFailing(),
                text(quality(m) == null ? null : quality(m).serverMs()), quality(m) == null ? null : quality(m).serverLoss(),
                text(quality(m) == null ? null : quality(m).gatewayMs()),
                quality(m) == null ? null : quality(m).gatewayLoss());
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
        if (m.health() != null) {
            storeHealth(s, organization, device.device(), m.health(), now);
        }
        if (m.insight() != null) {
            storeInsight(s, organization, device.device(), m.insight(), now);
        }
        s.update("DELETE FROM app.device_program_sample WHERE device_id = ? AND received_at < ?", device.device(),
                now.minus(KEEP_SAMPLES));
        s.update("DELETE FROM app.device_error_count WHERE device_id = ? AND received_at < ?", device.device(),
                now.minus(KEEP_ERRORS));
        s.update("DELETE FROM app.device_update WHERE device_id = ? AND installed_at < ?", device.device(),
                now.minus(KEEP_UPDATES));
        s.update("DELETE FROM app.device_metric WHERE device_id = ? AND received_at < ?", device.device(),
                now.minus(KEEP_SAMPLES));
        s.update("DELETE FROM app.device_metric_hour WHERE device_id = ? AND hour_start < ?", device.device(),
                now.minus(KEEP_HOURS));
        return new Outcome.Stored();
    }

    private static Quality quality(Sample m) {
        return m.insight() == null ? null : m.insight().quality();
    }

    /** D-281: the programs of the sample, the error counts of the span and the updates not known yet. */
    private static void storeInsight(StorageSession s, OrganizationId organization, UUID device, Insight x,
            Instant now) {
        for (BusyProgram p : x.programs() == null ? List.<BusyProgram>of() : x.programs()) {
            s.update("INSERT INTO app.device_program_sample (organization_id, device_id, received_at, name, cpu,"
                    + " memory_bytes) VALUES (?, ?, ?, ?, ?::real, ?)", organization, device, now, p.name().strip(),
                    text(p.cpu()), p.memoryBytes());
        }
        Events e = x.events();
        if (e == null) {
            return;
        }
        Instant start = e.since().isAfter(now) ? now : e.since();
        for (ErrorCount c : e.errors() == null ? List.<ErrorCount>of() : e.errors()) {
            s.update("INSERT INTO app.device_error_count (organization_id, device_id, received_at, span_start, source,"
                    + " event_id, count) VALUES (?, ?, ?, ?, ?, ?, ?)", organization, device, now, start,
                    c.source().strip(), c.id(), c.count());
        }
        for (Update u : e.updates() == null ? List.<Update>of() : e.updates()) {
            Instant at = u.installedAt().isAfter(now) ? now : u.installedAt();
            s.update("INSERT INTO app.device_update (organization_id, device_id, name, installed_at)"
                    + " VALUES (?, ?, ?, ?) ON CONFLICT (organization_id, device_id, name) DO NOTHING", organization,
                    device, u.name().strip(), at);
        }
    }

    /** A new reading replaces the earlier one (D-271). */
    private static void storeHealth(StorageSession s, OrganizationId organization, UUID device, Health h, Instant now) {
        s.update("DELETE FROM app.device_disk_health WHERE device_id = ?", device);
        s.update("DELETE FROM app.device_health WHERE device_id = ?", device);
        Battery b = h.battery();
        s.update("INSERT INTO app.device_health (organization_id, device_id, read_at, battery_charge, battery_health,"
                + " battery_cycles, battery_on_power) VALUES (?, ?, ?, ?, ?, ?, ?)", organization, device, now,
                b == null ? null : b.chargePercent(), b == null ? null : b.healthPercent(),
                b == null ? null : b.cycles(), b == null ? null : b.onPower());
        List<Disk> disks = h.disks() == null ? List.of() : h.disks();
        for (int i = 0; i < disks.size(); i++) {
            Disk d = disks.get(i);
            s.update("INSERT INTO app.device_disk_health (organization_id, device_id, position, name, model, status,"
                    + " temperature_c, wear_percent, power_on_hours) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)", organization,
                    device, i, d.name().strip(), d.model() == null || d.model().isBlank() ? null : d.model().strip(),
                    d.status(), d.temperatureC(), d.wearPercent(), d.powerOnHours());
            // Map 23.2: the day's last reading of each disk, kept DISK_DAYS.
            s.update("INSERT INTO app.device_disk_day AS t (organization_id, device_id, day, name, status,"
                    + " temperature_c, wear_percent, power_on_hours) VALUES (?, ?, ?::date, ?, ?, ?, ?, ?)"
                    + " ON CONFLICT (organization_id, device_id, name, day) DO UPDATE SET status = excluded.status,"
                    + " temperature_c = excluded.temperature_c, wear_percent = excluded.wear_percent,"
                    + " power_on_hours = excluded.power_on_hours", organization, device,
                    now.atZone(java.time.ZoneOffset.UTC).toLocalDate().toString(), d.name().strip(), d.status(),
                    d.temperatureC(), d.wearPercent(), d.powerOnHours());
        }
        s.update("DELETE FROM app.device_disk_day WHERE device_id = ? AND day < ?::date", device,
                now.atZone(java.time.ZoneOffset.UTC).toLocalDate().minusDays(DISK_DAYS).toString());
    }

    /** Days of disk history kept (map 23.2). */
    static final int DISK_DAYS = 365;

    public record DiskDay(String day, String status, Integer temperatureC, Integer wearPercent, Integer powerOnHours) {
    }

    public record DiskHistory(String name, List<DiskDay> days) {
    }

    /**
     * The daily disk readings of one device for the last {@code days} days (30, 90 or 365), one list per disk name;
     * empty for an unknown or unreached device (map 23.2).
     */
    public Optional<List<DiskHistory>> diskHistory(ConsolePrincipal reader, UUID device, int days) {
        OrganizationId organization = organization(reader);
        if (days != 30 && days != 90 && days != 365) {
            throw new IllegalArgumentException("days");
        }
        return storage.inOrganization(organization, Access.READ_ONLY, s -> {
            Optional<Row> found = s.queryOne("SELECT d.id, m.room_id FROM app.device d LEFT JOIN app.room_device m"
                    + " ON m.organization_id = d.organization_id AND m.device_id = d.id WHERE d.id = ?", device);
            if (found.isEmpty() || !reaches(reader, found.get().getUuid("room_id"))) {
                return Optional.<List<DiskHistory>>empty();
            }
            Map<String, List<DiskDay>> byName = new LinkedHashMap<>();
            for (Row r : s.query("SELECT name, to_char(day, 'YYYY-MM-DD') AS day, status, temperature_c, wear_percent,"
                    + " power_on_hours FROM app.device_disk_day WHERE device_id = ? AND day > current_date - ?"
                    + " ORDER BY name, day", device, days)) {
                byName.computeIfAbsent(r.getString("name"), k -> new ArrayList<>()).add(new DiskDay(
                        r.getString("day"), r.getString("status"), r.getInteger("temperature_c"),
                        r.getInteger("wear_percent"), r.getInteger("power_on_hours")));
            }
            List<DiskHistory> out = new ArrayList<>();
            byName.forEach((n, l) -> out.add(new DiskHistory(n, List.copyOf(l))));
            return Optional.of(List.copyOf(out));
        });
    }

    /** The latest readings of the devices (D-271). */
    private static Map<UUID, HealthState> health(StorageSession s, List<UUID> devices) {
        Map<UUID, HealthState> found = new LinkedHashMap<>();
        if (devices.isEmpty()) {
            return found;
        }
        java.util.Set<UUID> wanted = new java.util.HashSet<>(devices);
        Map<UUID, List<Disk>> disks = new LinkedHashMap<>();
        for (Row r : s.query("SELECT * FROM app.device_disk_health ORDER BY device_id, position")) {
            if (wanted.contains(r.getUuid("device_id"))) {
                disks.computeIfAbsent(r.getUuid("device_id"), d -> new ArrayList<>()).add(new Disk(r.getString("name"),
                        r.getString("model"), r.getString("status"), r.getInteger("temperature_c"),
                        r.getInteger("wear_percent"), r.getInteger("power_on_hours")));
            }
        }
        for (Row r : s.query("SELECT * FROM app.device_health")) {
            UUID d = r.getUuid("device_id");
            if (!wanted.contains(d)) {
                continue;
            }
            Integer charge = r.getInteger("battery_charge");
            Integer health = r.getInteger("battery_health");
            Integer cycles = r.getInteger("battery_cycles");
            Boolean power = r.getBoolean("battery_on_power");
            Battery battery = charge == null && health == null && cycles == null && power == null ? null
                    : new Battery(charge, health, cycles, power);
            found.put(d, new HealthState(r.getInstant("read_at"), battery,
                    List.copyOf(disks.getOrDefault(d, List.of()))));
        }
        return found;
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
            return Optional.of(new Series(range, recent.latest(), issues, List.copyOf(points), recent.health()));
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
    record Recent(List<Row> lastThree, int agentStarts, HealthState health) {
        static final Recent NONE = new Recent(List.of(), 0, null);

        Recent(List<Row> lastThree, int agentStarts) {
            this(lastThree, agentStarts, null);
        }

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
        Map<UUID, HealthState> health = health(s, devices);
        for (UUID d : wanted) {
            List<Row> rows = last.getOrDefault(d, List.of());
            found.put(d, new Recent(List.copyOf(rows), starts.getOrDefault(d, 0), health.get(d)));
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
        issues.addAll(healthIssues(recent.health(), now));
        return List.copyOf(issues);
    }

    /**
     * D-271: a disk that reports failing is critical; one that warns, has used 90 % of its rated life or is at 70 °C or
     * more is a warning ({@code disk_health}); a battery below half its design capacity is a warning
     * ({@code battery_worn}). A reading older than 3 days raises nothing.
     */
    static List<Issue> healthIssues(HealthState h, Instant now) {
        if (h == null || h.readAt().plus(HEALTH_FRESH).isBefore(now)) {
            return List.of();
        }
        List<Issue> found = new ArrayList<>();
        if (h.disks().stream().anyMatch(d -> "failing".equals(d.status()))) {
            found.add(new Issue("disk_health", "critical"));
        } else if (h.disks().stream().anyMatch(d -> "warning".equals(d.status())
                || (d.wearPercent() != null && d.wearPercent() >= WORN_DISK)
                || (d.temperatureC() != null && d.temperatureC() >= HOT_DISK))) {
            found.add(new Issue("disk_health", "warning"));
        }
        if (h.battery() != null && h.battery().healthPercent() != null && h.battery().healthPercent() < WORN_BATTERY) {
            found.add(new Issue("battery_worn", "warning"));
        }
        return found;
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
