package uz.classguard.device.internal;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The analysis of AI IT operations, part 1 (D-278): health score, predictions, anomalies, causes and capacity from the
 * data the agents already send (hourly metrics of D-205, disk and battery health of D-271, open alerts of D-207); part 2
 * (D-281) adds the network quality, the busiest programs, the recent updates and the error counts. Pure
 * rules on numbers: no outside service, no learning that could not be explained. Every finding names the values it
 * came from, and every fix is one of {@link #FIXES}: existing safe device tasks an administrator confirms.
 */
public final class InsightRules {

    /** Fixes an administrator may confirm: an existing device task kind, or a read-only command of D-201. */
    static final Map<String, String[]> FIXES = Map.of(
            "restart", new String[] {"restart", null},
            "flush_dns", new String[] {"command", "flush_dns"},
            "disk_space", new String[] {"command", "disk_space"},
            "clean_temp", new String[] {"command", "clean_temp"},
            "diagnose", new String[] {"diagnose", null},
            "inventory", new String[] {"inventory", null});

    static final double MIB = 1024d * 1024d;
    static final double GIB = MIB * 1024d;

    // Thresholds; each is shown in the decision D-278.
    static final int DISK_WEAR = 90;
    static final int DISK_HOT_C = 60;
    static final int DISK_OLD_HOURS = 35_000;
    /** Map 23.2: a disk whose wear reaches {@link #DISK_WEAR} within this many days at its pace is worn soon. */
    static final int DISK_WEAR_SOON_DAYS = 180;
    static final int DISK_FULL_DAYS = 30;
    static final int BATTERY_WORN = 60;
    static final double MEMORY_HIGH = 85;
    static final double MEMORY_HIGH_SHARE = 0.3;
    static final double SMALL_MEMORY = 4 * GIB;
    static final double CPU_SUSTAINED = 70;
    static final double CPU_PEAK = 95;
    static final double ANOMALY_Z = 3;
    static final int ANOMALY_RECENT_HOURS = 3;
    static final int ANOMALY_BASE_HOURS = 24;
    static final double NETWORK_RATIO = 3;
    static final double NETWORK_FLOOR = 200 * MIB;
    static final double CAPACITY_CPU = 80;
    static final int CAPACITY_DAYS = 180;
    // D-281.
    static final int QUALITY_SAMPLES = 3;
    static final double LOSS_BAD = 20;
    static final double GATEWAY_SLOW_MS = 30;
    static final double SERVER_SLOW_MS = 300;
    static final double SERVER_USUAL_FLOOR_MS = 30;
    static final double HEAVY_CPU = 25;
    static final double HEAVY_MEMORY_SHARE = 0.4;
    static final double RECENT_UPDATE_DAYS = 3;
    static final int APP_CRASHES = 3;
    static final int ERROR_BURST = 50;
    static final double ERROR_RATIO = 3;

    /** Event sources and numbers that mean a program stopped, the system stopped, or a disk failed to read or write. */
    static final Set<String> APP_CRASH_EVENTS = Set.of("application error/1000", "application hang/1002");
    static final Set<String> SYSTEM_CRASH_EVENTS = Set.of("microsoft-windows-kernel-power/41", "bugcheck/1001",
            "microsoft-windows-wer-systemerrorreporting/1001", "eventlog/6008");
    static final Set<String> DISK_ERROR_EVENTS = Set.of("disk/7", "disk/11", "disk/51", "disk/153", "ntfs/55",
            "microsoft-windows-ntfs/55");
    /** Findings an update may have caused. */
    static final Set<String> AFTER_UPDATE = Set.of("cpu_sustained", "anomaly_cpu", "anomaly_memory", "memory_pressure",
            "app_crashes", "system_crashes", "error_burst", "heavy_program");

    /** Numbers of one device, as {@link DeviceInsights} reads them; null means not known. */
    public record Stats(UUID id, String name, String os, String state, UUID roomId, String roomName,
            Double recentCpu, Integer recentHours, Double baseCpu, Double baseCpuSd, Integer baseHours,
            Double recentMemory, Double baseMemory, Double baseMemorySd,
            Double recentNet, Double baseNet,
            Double cpu30, Double cpuPeak30, Double memory30, Double memoryHighShare30, Long memoryTotal,
            Long diskUsed, Long diskTotal, Double diskSlopePerDay, Double cpuTrendPerDay,
            Integer batteryHealth, List<DiskState> disks, Set<String> alerts, Signals signals) {

        /** Numbers without the data of D-281. */
        public Stats(UUID id, String name, String os, String state, UUID roomId, String roomName,
                Double recentCpu, Integer recentHours, Double baseCpu, Double baseCpuSd, Integer baseHours,
                Double recentMemory, Double baseMemory, Double baseMemorySd,
                Double recentNet, Double baseNet,
                Double cpu30, Double cpuPeak30, Double memory30, Double memoryHighShare30, Long memoryTotal,
                Long diskUsed, Long diskTotal, Double diskSlopePerDay, Double cpuTrendPerDay,
                Integer batteryHealth, List<DiskState> disks, Set<String> alerts) {
            this(id, name, os, state, roomId, roomName, recentCpu, recentHours, baseCpu, baseCpuSd, baseHours,
                    recentMemory, baseMemory, baseMemorySd, recentNet, baseNet, cpu30, cpuPeak30, memory30,
                    memoryHighShare30, memoryTotal, diskUsed, diskTotal, diskSlopePerDay, cpuTrendPerDay, batteryHealth,
                    disks, alerts, null);
        }
    }

    /**
     * D-281: the last 6 hours of network quality (averages of the samples) against the usual connection time of the
     * week, the busiest programs of the last 6 hours, the updates of the last days and the error counts of the last
     * 24 hours against a usual day of the week before.
     */
    public record Signals(Integer qualitySamples, Double serverMs, Double serverLoss, Double gatewayMs,
            Double gatewayLoss, Double usualServerMs, List<ProgramUse> programs, List<RecentUpdate> updates,
            List<ErrorBurst> errors) {
    }

    /** A program's average processor percent and memory over the samples of the last 6 hours. */
    public record ProgramUse(String name, double cpu, long memoryBytes) {
    }

    public record RecentUpdate(String name, double daysAgo) {
    }

    /** Errors of one source and number: in the last 24 hours, and on a usual day of the week before. */
    public record ErrorBurst(String source, int id, int recent, double usualPerDay) {
    }

    /** A disk now; {@code wearPerMonth} is the growth of its wear over the stored days (map 23.2), null when unknown. */
    public record DiskState(String name, String status, Integer temperatureC, Integer wearPercent, Integer powerOnHours,
            Double wearPerMonth) {

        public DiskState(String name, String status, Integer temperatureC, Integer wearPercent, Integer powerOnHours) {
            this(name, status, temperatureC, wearPercent, powerOnHours, null);
        }
    }

    /** One finding of one device. */
    public record Finding(String kind, String severity, int weight, Map<String, Object> values, List<String> fixes,
            List<String> advice) {
    }

    /** One device with its score and findings. */
    public record DeviceHealth(UUID id, String name, UUID roomId, String roomName, int score, String level,
            List<Finding> findings) {
    }

    /** A likely cause over several devices. */
    public record Cause(String kind, String severity, int devices, int of, List<String> examples, List<UUID> deviceIds,
            List<String> fixes, List<String> advice, Map<String, Object> values) {
    }

    /**
     * The resources of one room; {@code seats} is the room's capacity (people it is meant for, map 22.1), null when not
     * set, and {@code missingComputers} how many computers fewer than seats it has.
     */
    public record RoomCapacity(UUID roomId, String roomName, int devices, int measured, Double cpu30, Double memory30,
            Integer memoryPressureShare, Integer diskShortShare, Integer cpuLimitInDays, Integer seats,
            Integer missingComputers, List<String> needs) {
    }

    private InsightRules() {
    }

    // ---------------------------------------------------------------- device health

    static DeviceHealth health(Stats s) {
        List<Finding> found = findings(s);
        int score = Math.max(0, 100 - found.stream().mapToInt(Finding::weight).sum());
        String level = score >= 80 ? "good" : score >= 50 ? "fair" : "poor";
        return new DeviceHealth(s.id(), s.name(), s.roomId(), s.roomName(), score, level, found);
    }

    static List<Finding> findings(Stats s) {
        List<Finding> out = new ArrayList<>();
        // Disks (SMART verdicts of D-271).
        for (DiskState d : s.disks() == null ? List.<DiskState>of() : s.disks()) {
            if ("failing".equals(d.status())) {
                out.add(finding("disk_failing", "critical", 40, values("disk", d.name()), List.of(),
                        List.of("back_up", "replace_disk")));
            } else if ("warning".equals(d.status())) {
                out.add(finding("disk_warning", "warning", 20, values("disk", d.name()), List.of(),
                        List.of("back_up", "replace_disk")));
            }
            if (d.wearPercent() != null && d.wearPercent() >= DISK_WEAR) {
                out.add(finding("disk_worn", "warning", 15, values("disk", d.name(), "wear", d.wearPercent()),
                        List.of(), List.of("replace_disk")));
            }
            if (d.wearPercent() != null && d.wearPercent() < DISK_WEAR && d.wearPerMonth() != null
                    && d.wearPerMonth() > 0) {
                int days = (int) Math.floor((DISK_WEAR - d.wearPercent()) / d.wearPerMonth() * 30);
                if (days <= DISK_WEAR_SOON_DAYS) {
                    out.add(finding("disk_wearing", "warning", 10, values("disk", d.name(), "wear", d.wearPercent(),
                            "perMonth", round(d.wearPerMonth()), "days", days), List.of(),
                            List.of("plan_replacement")));
                }
            }
            if (d.temperatureC() != null && d.temperatureC() >= DISK_HOT_C) {
                out.add(finding("disk_hot", "warning", 10, values("disk", d.name(), "temperature", d.temperatureC()),
                        List.of(), List.of("check_cooling")));
            }
            if (d.powerOnHours() != null && d.powerOnHours() >= DISK_OLD_HOURS) {
                out.add(finding("disk_old", "info", 5, values("disk", d.name(), "hours", d.powerOnHours()),
                        List.of(), List.of("plan_replacement")));
            }
        }
        // Free space now and its trend.
        if (s.diskUsed() != null && s.diskTotal() != null && s.diskTotal() > 0) {
            double free = s.diskTotal() - (double) s.diskUsed();
            double freePct = round(free * 100 / s.diskTotal());
            if (freePct < 10) {
                boolean critical = freePct < 5;
                out.add(finding("disk_low", critical ? "critical" : "warning", critical ? 25 : 15,
                        values("freePercent", freePct, "freeGb", round(free / GIB)), List.of("clean_temp", "disk_space"),
                        List.of("free_disk")));
            } else if (s.diskSlopePerDay() != null && s.diskSlopePerDay() > 0) {
                int days = (int) Math.floor(free / s.diskSlopePerDay());
                if (days <= DISK_FULL_DAYS) {
                    out.add(finding("disk_full_soon", days <= 7 ? "critical" : "warning", days <= 7 ? 20 : 10,
                            values("days", days, "freeGb", round(free / GIB),
                                    "growthGbPerDay", round(s.diskSlopePerDay() / GIB)),
                            List.of("clean_temp", "disk_space"), List.of("free_disk")));
                }
            }
        }
        if (s.batteryHealth() != null && s.batteryHealth() < BATTERY_WORN) {
            out.add(finding("battery_worn", "warning", 10, values("health", s.batteryHealth()), List.of(),
                    List.of("replace_battery")));
        }
        // Sustained load over 30 days.
        boolean pressure = (s.memory30() != null && s.memory30() >= MEMORY_HIGH)
                || (s.memoryHighShare30() != null && s.memoryHighShare30() >= MEMORY_HIGH_SHARE);
        if (pressure) {
            boolean small = s.memoryTotal() != null && s.memoryTotal() <= SMALL_MEMORY;
            out.add(finding("memory_pressure", "warning", 15, values("average", round1(s.memory30()),
                    "highShare", percent(s.memoryHighShare30()), "totalGb",
                    s.memoryTotal() == null ? null : round(s.memoryTotal() / GIB)),
                    List.of("restart"), small ? List.of("add_ram", "close_programs") : List.of("close_programs")));
        }
        if ((s.cpu30() != null && s.cpu30() >= CPU_SUSTAINED) || (s.cpuPeak30() != null && s.cpuPeak30() >= CPU_PEAK)) {
            out.add(finding("cpu_sustained", "warning", 15, values("average", round1(s.cpu30()), "peak",
                    round1(s.cpuPeak30())), List.of("restart"), List.of("close_programs", "check_startup")));
        }
        // Anomalies: the last hours against the device's own week.
        if (enough(s)) {
            double z = zScore(s.recentCpu(), s.baseCpu(), s.baseCpuSd(), 5);
            if (s.recentCpu() != null && s.recentCpu() >= 50 && z >= ANOMALY_Z) {
                out.add(finding("anomaly_cpu", "warning", 10, values("recent", round1(s.recentCpu()), "usual",
                        round1(s.baseCpu())), List.of("restart"), List.of("close_programs")));
            }
            double zm = zScore(s.recentMemory(), s.baseMemory(), s.baseMemorySd(), 3);
            if (s.recentMemory() != null && s.recentMemory() >= 80 && zm >= ANOMALY_Z) {
                out.add(finding("anomaly_memory", "warning", 10, values("recent", round1(s.recentMemory()), "usual",
                        round1(s.baseMemory())), List.of("restart"), List.of("close_programs")));
            }
            if (s.recentNet() != null && s.baseNet() != null && s.recentNet() >= NETWORK_FLOOR
                    && s.recentNet() >= NETWORK_RATIO * Math.max(s.baseNet(), 1)) {
                out.add(finding("anomaly_network", "info", 5, values("recentMbPerHour", round(s.recentNet() / MIB),
                        "usualMbPerHour", round(s.baseNet() / MIB)), List.of("diagnose"), List.of("check_network")));
            }
        }
        // Open problems of the agent (D-207).
        Set<String> alerts = s.alerts() == null ? Set.of() : s.alerts();
        if (alerts.contains("offline_long")) {
            out.add(finding("offline_long", "warning", 10, Map.of(), List.of(), List.of("check_power")));
        }
        if (alerts.contains("agent_restarts")) {
            out.add(finding("agent_restarts", "warning", 10, Map.of(), List.of("restart", "diagnose"),
                    List.of()));
        }
        if (alerts.contains("rules_failing")) {
            out.add(finding("rules_failing", "warning", 10, Map.of(), List.of("diagnose", "inventory"), List.of()));
        }
        if (alerts.contains("metrics_missing")) {
            out.add(finding("metrics_missing", "info", 5, Map.of(), List.of("diagnose"), List.of()));
        }
        if (s.signals() != null) {
            signals(s, s.signals(), out);
        }
        out.sort(Comparator.comparingInt((Finding f) -> rank(f.severity())).reversed()
                .thenComparing(Comparator.comparingInt(Finding::weight).reversed()));
        return List.copyOf(out);
    }

    /** D-281 findings: network quality, programs, errors and, last, an update that may explain the rest. */
    private static void signals(Stats s, Signals x, List<Finding> out) {
        if (x.qualitySamples() != null && x.qualitySamples() >= QUALITY_SAMPLES) {
            Map<String, Object> v = values("serverMs", round1(x.serverMs()), "serverLoss", round1(x.serverLoss()),
                    "gatewayMs", round1(x.gatewayMs()), "gatewayLoss", round1(x.gatewayLoss()), "usualServerMs",
                    round1(x.usualServerMs()));
            boolean local = (x.gatewayLoss() != null && x.gatewayLoss() >= LOSS_BAD)
                    || (x.gatewayMs() != null && x.gatewayMs() >= GATEWAY_SLOW_MS);
            boolean server = (x.serverLoss() != null && x.serverLoss() >= LOSS_BAD) || (x.serverMs() != null
                    && (x.serverMs() >= SERVER_SLOW_MS || (x.usualServerMs() != null
                            && x.serverMs() >= NETWORK_RATIO * Math.max(x.usualServerMs(), SERVER_USUAL_FLOOR_MS))));
            if (local) {
                out.add(finding("network_local", "warning", 15, v, List.of("diagnose"),
                        List.of("check_cable", "check_switch")));
            } else if (server) {
                out.add(finding("network_server", "warning", 10, v, List.of("flush_dns", "diagnose"),
                        List.of("check_internet")));
            }
        }
        List<ProgramUse> programs = x.programs() == null ? List.of() : x.programs();
        ProgramUse busiest = programs.stream().max(Comparator.comparingDouble(ProgramUse::cpu)).orElse(null);
        ProgramUse biggest = programs.stream().max(Comparator.comparingLong(ProgramUse::memoryBytes)).orElse(null);
        ProgramUse heavy = busiest != null && busiest.cpu() >= HEAVY_CPU ? busiest
                : biggest != null && s.memoryTotal() != null && s.memoryTotal() > 0
                        && biggest.memoryBytes() >= HEAVY_MEMORY_SHARE * s.memoryTotal() ? biggest : null;
        if (heavy != null) {
            out.add(finding("heavy_program", "warning", 10, values("program", heavy.name(), "cpu", round(heavy.cpu()),
                    "memoryGb", round(heavy.memoryBytes() / GIB)), List.of("restart"), List.of("close_program")));
        }
        int apps = 0;
        int system = 0;
        int disk = 0;
        int all = 0;
        double usual = 0;
        String top = null;
        int topCount = 0;
        for (ErrorBurst e : x.errors() == null ? List.<ErrorBurst>of() : x.errors()) {
            String key = e.source().toLowerCase(Locale.ROOT) + "/" + e.id();
            if (APP_CRASH_EVENTS.contains(key)) {
                apps += e.recent();
            } else if (SYSTEM_CRASH_EVENTS.contains(key)) {
                system += e.recent();
            } else if (DISK_ERROR_EVENTS.contains(key)) {
                disk += e.recent();
            }
            all += e.recent();
            usual += e.usualPerDay();
            if (e.recent() > topCount) {
                top = e.source();
                topCount = e.recent();
            }
        }
        if (disk > 0) {
            out.add(finding("disk_errors", "warning", 15, values("count", disk), List.of("diagnose"),
                    List.of("back_up", "replace_disk")));
        }
        if (system > 0) {
            out.add(finding("system_crashes", "warning", 15, values("count", system), List.of("diagnose"),
                    List.of("check_power", "check_drivers")));
        }
        if (apps >= APP_CRASHES) {
            out.add(finding("app_crashes", "warning", 10, values("count", apps), List.of("restart"),
                    List.of("reinstall_program")));
        }
        if (all >= ERROR_BURST && all >= ERROR_RATIO * Math.max(usual, 1)) {
            out.add(finding("error_burst", "info", 5, values("count", all, "usualPerDay", round(usual), "source", top),
                    List.of("diagnose"), List.of()));
        }
        RecentUpdate newest = (x.updates() == null ? List.<RecentUpdate>of() : x.updates()).stream()
                .filter(u -> u.daysAgo() <= RECENT_UPDATE_DAYS).min(Comparator.comparingDouble(RecentUpdate::daysAgo))
                .orElse(null);
        if (newest != null && out.stream().anyMatch(f -> AFTER_UPDATE.contains(f.kind()))) {
            long count = x.updates().stream().filter(u -> u.daysAgo() <= RECENT_UPDATE_DAYS).count();
            out.add(finding("recent_update", "info", 5, values("update", newest.name(), "days",
                    round(newest.daysAgo()), "count", count), List.of(), List.of("check_update")));
        }
    }

    private static boolean enough(Stats s) {
        return s.recentHours() != null && s.recentHours() >= ANOMALY_RECENT_HOURS && s.baseHours() != null
                && s.baseHours() >= ANOMALY_BASE_HOURS;
    }

    static double zScore(Double recent, Double base, Double sd, double floor) {
        if (recent == null || base == null) {
            return 0;
        }
        double spread = Math.max(sd == null || sd.isNaN() ? 0 : sd, floor);
        return (recent - base) / spread;
    }

    // ---------------------------------------------------------------- causes

    /** The likely causes over the devices, most serious and most common first. */
    static List<Cause> causes(List<DeviceHealth> devices) {
        Map<String, List<DeviceHealth>> byKind = new LinkedHashMap<>();
        Map<String, Finding> sample = new LinkedHashMap<>();
        for (DeviceHealth d : devices) {
            for (Finding f : d.findings()) {
                List<DeviceHealth> list = byKind.computeIfAbsent(f.kind(), k -> new ArrayList<>());
                if (!list.contains(d)) {
                    list.add(d);
                }
                sample.putIfAbsent(f.kind(), f);
            }
        }
        int total = devices.size();
        List<Cause> out = new ArrayList<>();
        for (Map.Entry<String, List<DeviceHealth>> e : byKind.entrySet()) {
            Finding f = sample.get(e.getKey());
            // One computer: the finding's own values (which program, which update) belong to the cause.
            out.add(cause(e.getKey(), f.severity(), e.getValue(), total, f.fixes(), f.advice(),
                    e.getValue().size() == 1 ? f.values() : Map.of()));
        }
        // The room together: many computers using much more network than usual point at the shared network.
        List<DeviceHealth> net = byKind.getOrDefault("anomaly_network", List.of());
        if (total >= 3 && net.size() * 2 >= total) {
            out.add(cause("shared_network", "warning", net, total, List.of("diagnose"),
                    List.of("check_network", "check_downloads"), Map.of()));
        }
        List<DeviceHealth> memory = byKind.getOrDefault("memory_pressure", List.of());
        if (total >= 3 && memory.size() * 2 >= total) {
            out.add(cause("room_memory_short", "warning", memory, total, List.of(), List.of("add_ram"), Map.of()));
        }
        // D-281: the room's own network equipment, one program or one update on many computers.
        List<DeviceHealth> local = byKind.getOrDefault("network_local", List.of());
        if (total >= 3 && local.size() >= 2 && local.size() * 2 >= total) {
            out.add(cause("room_network_local", "critical", local, total, List.of("diagnose"),
                    List.of("check_switch"), Map.of()));
        }
        shared(devices, "heavy_program", "program", total).forEach((name, list) -> out.add(cause("room_heavy_program",
                "warning", list, total, List.of("restart"), List.of("close_program"), Map.of("program", name))));
        shared(devices, "recent_update", "update", total).forEach((name, list) -> out.add(cause("room_recent_update",
                "warning", list, total, List.of(), List.of("check_update"), Map.of("update", name))));
        out.sort(Comparator.comparingInt((Cause c) -> rank(c.severity())).reversed()
                .thenComparing(Comparator.comparingInt(Cause::devices).reversed())
                .thenComparing(Cause::kind));
        return List.copyOf(out);
    }

    /** The values of one finding kind that half the room (at least 3 computers, at least 2 with it) shares. */
    private static Map<String, List<DeviceHealth>> shared(List<DeviceHealth> devices, String kind, String key,
            int total) {
        Map<String, List<DeviceHealth>> by = new LinkedHashMap<>();
        for (DeviceHealth d : devices) {
            for (Finding f : d.findings()) {
                if (f.kind().equals(kind) && f.values().get(key) instanceof String v) {
                    by.computeIfAbsent(v, k -> new ArrayList<>()).add(d);
                }
            }
        }
        by.values().removeIf(list -> total < 3 || list.size() < 2 || list.size() * 2 < total);
        return by;
    }

    private static Cause cause(String kind, String severity, List<DeviceHealth> devices, int total,
            List<String> fixes, List<String> advice, Map<String, Object> values) {
        return new Cause(kind, severity, devices.size(), total,
                devices.stream().map(DeviceHealth::name).limit(5).toList(),
                devices.stream().map(DeviceHealth::id).toList(), fixes, advice, values);
    }

    // ---------------------------------------------------------------- capacity

    /** The resources of one room over 30 days and the trend of its processor load. */
    static RoomCapacity capacity(UUID room, String name, List<Stats> stats, List<DeviceHealth> health) {
        return capacity(room, name, stats, health, null);
    }

    /** As above with the room's seats: fewer active computers than seats is "too few computers" (map 23.7). */
    static RoomCapacity capacity(UUID room, String name, List<Stats> stats, List<DeviceHealth> health, Integer seats) {
        List<Stats> measured = stats.stream().filter(s -> s.cpu30() != null).toList();
        Double cpu = average(measured.stream().map(Stats::cpu30).toList());
        Double memory = average(measured.stream().map(Stats::memory30).filter(v -> v != null).toList());
        long pressure = health.stream().filter(h -> has(h, "memory_pressure")).count();
        long diskShort = health.stream().filter(h -> has(h, "disk_low") || has(h, "disk_full_soon")).count();
        long cpuShort = health.stream().filter(h -> has(h, "cpu_sustained")).count();
        Double trend = average(measured.stream().map(Stats::cpuTrendPerDay).filter(v -> v != null).toList());
        Integer limitIn = null;
        if (cpu != null && trend != null && trend > 0.01 && cpu < CAPACITY_CPU) {
            limitIn = (int) Math.ceil((CAPACITY_CPU - cpu) / trend);
        }
        int n = stats.size();
        List<String> needs = new ArrayList<>();
        if (n == 0) {
            needs.add("no_computers");
        } else {
            if (pressure * 2 >= n && pressure > 0) {
                needs.add("memory");
            }
            if ((cpu != null && cpu >= CPU_SUSTAINED) || (cpuShort * 2 >= n && cpuShort > 0)) {
                needs.add("processor");
            }
            if (diskShort * 10 >= n * 3L && diskShort > 0) {
                needs.add("disk");
            }
            if (limitIn != null && limitIn <= CAPACITY_DAYS) {
                needs.add("growing");
            }
            if (seats != null && n < seats) {
                needs.add("computers");
            }
        }
        Integer missing = seats == null ? null : Math.max(0, seats - n);
        return new RoomCapacity(room, name, n, measured.size(), round1(cpu), round1(memory),
                n == 0 ? null : percent((double) pressure / n), n == 0 ? null : percent((double) diskShort / n),
                limitIn, seats, missing, List.copyOf(needs));
    }

    private static boolean has(DeviceHealth h, String kind) {
        return h.findings().stream().anyMatch(f -> f.kind().equals(kind));
    }

    // ---------------------------------------------------------------- questions

    /** What a question asks; the console turns the answer into sentences in the user's language. */
    public record Question(String intent, UUID roomId, UUID deviceId) {
    }

    private static final List<String> SLOW = List.of("sekin", "qot", "tormoz", "osil", "медлен", "тормоз", "завис",
            "лаг", "slow", "lag", "freez", "sabab", "nega", "nima uchun", "почему", "why", "muammo", "проблем",
            "problem", "tuzat", "исправ", "fix");
    private static final List<String> PREDICT = List.of("buzil", "nosoz", "ishdan chiq", "prognoz", "oldindan",
            "almashtir", "сломает", "выйдет из строя", "прогноз", "заменить", "fail", "predict", "replace", "break");
    private static final List<String> ANOMALY = List.of("g'ayritabiiy", "gayritabiiy", "odatiy emas", "g'alati",
            "anomal", "аномал", "необычн", "странн", "unusual", "spike", "strange");
    private static final List<String> CAPACITY = List.of("yetish", "yetmay", "yetarli", "resurs", "sig'im",
            "kengaytir", "не хватает", "нехват", "хватит", "ресурс", "ёмкост", "емкост", "capacity", "enough",
            "upgrade", "resource");
    private static final List<String> HEALTH = List.of("holat", "sog'l", "ahvol", "qanday", "состояни", "здоров",
            "как дела", "health", "status", "state", "overview");

    /**
     * Reads a question in Uzbek, Russian or English: which room or computer it names, and what it asks. A question
     * naming a place without a known intent asks for causes.
     */
    static Question question(String text, Map<UUID, String> rooms, Map<UUID, String> devices) {
        String q = normal(text);
        List<String> tokens = List.of(q.split("[^\\p{L}\\p{N}']+"));
        UUID device = null;
        int best = 0;
        for (Map.Entry<UUID, String> d : devices.entrySet()) {
            String name = normal(d.getValue());
            if (name.length() >= 3 && q.contains(name) && name.length() > best) {
                device = d.getKey();
                best = name.length();
            }
        }
        UUID room = null;
        best = 0;
        for (Map.Entry<UUID, String> r : rooms.entrySet()) {
            List<String> parts = List.of(normal(r.getValue()).split("[^\\p{L}\\p{N}']+")).stream()
                    .filter(p -> !p.isEmpty()).toList();
            if (!parts.isEmpty() && tokens.containsAll(parts) && String.join(" ", parts).length() > best) {
                room = r.getKey();
                best = String.join(" ", parts).length();
            } else if (!parts.isEmpty() && parts.size() == 1 && parts.get(0).chars().allMatch(Character::isDigit)
                    && tokens.stream().anyMatch(t -> t.startsWith(parts.get(0)) && t.length() > parts.get(0).length()
                            && !Character.isDigit(t.charAt(parts.get(0).length())))
                    && parts.get(0).length() > best) {
                room = r.getKey(); // "203-xonadagi" splits as "203" anyway; "203xona" is caught here
                best = parts.get(0).length();
            }
        }
        String intent;
        if (any(q, ANOMALY)) {
            intent = "anomalies";
        } else if (any(q, PREDICT)) {
            intent = "predictions";
        } else if (any(q, CAPACITY)) {
            intent = "capacity";
        } else if (any(q, SLOW)) {
            intent = "causes";
        } else if (any(q, HEALTH)) {
            intent = "health";
        } else if (room != null || device != null) {
            intent = "causes";
        } else {
            intent = "unknown";
        }
        return new Question(intent, room, device);
    }

    static String normal(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).replace('‘', '\'').replace('’', '\'')
                .replace('ʻ', '\'').replace('ʼ', '\'').replace('`', '\'').replace('ё', 'е').strip();
    }

    private static boolean any(String q, List<String> words) {
        return words.stream().anyMatch(q::contains);
    }

    // ---------------------------------------------------------------- helpers

    static int rank(String severity) {
        return switch (severity) {
            case "critical" -> 3;
            case "warning" -> 2;
            default -> 1;
        };
    }

    private static Finding finding(String kind, String severity, int weight, Map<String, Object> values,
            List<String> fixes, List<String> advice) {
        return new Finding(kind, severity, weight, values, fixes, advice);
    }

    /** Values without nulls, in the given order. */
    static Map<String, Object> values(Object... pairs) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            if (pairs[i + 1] != null) {
                m.put((String) pairs[i], pairs[i + 1]);
            }
        }
        return m;
    }

    private static Double average(List<Double> values) {
        return values.isEmpty() ? null : values.stream().mapToDouble(Double::doubleValue).average().orElse(0);
    }

    static double round(double v) {
        return Math.round(v * 10) / 10d;
    }

    static Double round1(Double v) {
        return v == null ? null : round(v);
    }

    private static Integer percent(Double share) {
        return share == null ? null : (int) Math.round(share * 100);
    }
}
