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
 * data the agents already send (hourly metrics of D-205, disk and battery health of D-271, open alerts of D-207). Pure
 * rules on numbers: no outside service, no learning that could not be explained. Every finding names the values it
 * came from, and every fix is one of {@link #FIXES}: existing safe device tasks an administrator confirms.
 */
public final class InsightRules {

    /** Fixes an administrator may confirm: an existing device task kind, or a read-only command of D-201. */
    static final Map<String, String[]> FIXES = Map.of(
            "restart", new String[] {"restart", null},
            "flush_dns", new String[] {"command", "flush_dns"},
            "disk_space", new String[] {"command", "disk_space"},
            "diagnose", new String[] {"diagnose", null},
            "inventory", new String[] {"inventory", null});

    static final double MIB = 1024d * 1024d;
    static final double GIB = MIB * 1024d;

    // Thresholds; each is shown in the decision D-278.
    static final int DISK_WEAR = 90;
    static final int DISK_HOT_C = 60;
    static final int DISK_OLD_HOURS = 35_000;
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

    /** Numbers of one device, as {@link DeviceInsights} reads them; null means not known. */
    public record Stats(UUID id, String name, String os, String state, UUID roomId, String roomName,
            Double recentCpu, Integer recentHours, Double baseCpu, Double baseCpuSd, Integer baseHours,
            Double recentMemory, Double baseMemory, Double baseMemorySd,
            Double recentNet, Double baseNet,
            Double cpu30, Double cpuPeak30, Double memory30, Double memoryHighShare30, Long memoryTotal,
            Long diskUsed, Long diskTotal, Double diskSlopePerDay, Double cpuTrendPerDay,
            Integer batteryHealth, List<DiskState> disks, Set<String> alerts) {
    }

    public record DiskState(String name, String status, Integer temperatureC, Integer wearPercent, Integer powerOnHours) {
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

    /** The resources of one room. */
    public record RoomCapacity(UUID roomId, String roomName, int devices, int measured, Double cpu30, Double memory30,
            Integer memoryPressureShare, Integer diskShortShare, Integer cpuLimitInDays, List<String> needs) {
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
                        values("freePercent", freePct, "freeGb", round(free / GIB)), List.of("disk_space"),
                        List.of("free_disk")));
            } else if (s.diskSlopePerDay() != null && s.diskSlopePerDay() > 0) {
                int days = (int) Math.floor(free / s.diskSlopePerDay());
                if (days <= DISK_FULL_DAYS) {
                    out.add(finding("disk_full_soon", days <= 7 ? "critical" : "warning", days <= 7 ? 20 : 10,
                            values("days", days, "freeGb", round(free / GIB),
                                    "growthGbPerDay", round(s.diskSlopePerDay() / GIB)),
                            List.of("disk_space"), List.of("free_disk")));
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
        out.sort(Comparator.comparingInt((Finding f) -> rank(f.severity())).reversed()
                .thenComparing(Comparator.comparingInt(Finding::weight).reversed()));
        return List.copyOf(out);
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
            out.add(cause(e.getKey(), f.severity(), e.getValue(), total, f.fixes(), f.advice(), Map.of()));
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
        out.sort(Comparator.comparingInt((Cause c) -> rank(c.severity())).reversed()
                .thenComparing(Comparator.comparingInt(Cause::devices).reversed())
                .thenComparing(Cause::kind));
        return List.copyOf(out);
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
        }
        return new RoomCapacity(room, name, n, measured.size(), round1(cpu), round1(memory),
                n == 0 ? null : percent((double) pressure / n), n == 0 ? null : percent((double) diskShort / n),
                limitIn, List.copyOf(needs));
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
