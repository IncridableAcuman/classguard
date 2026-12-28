package uz.classguard.device.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The rules of AI IT operations part 1 (D-278) on numbers alone. */
class InsightRulesTest {

    private static final UUID ROOM = UUID.randomUUID();

    /** A healthy computer: modest load, a calm week, plenty of disk. */
    private static InsightRules.Stats calm(String name) {
        return new InsightRules.Stats(UUID.randomUUID(), name, "windows", "active", ROOM, "203",
                20.0, 6, 20.0, 4.0, 150, 50.0, 50.0, 3.0, 50 * InsightRules.MIB, 50 * InsightRules.MIB,
                20.0, 40.0, 50.0, 0.0, (long) (8 * InsightRules.GIB), (long) (100 * InsightRules.GIB),
                (long) (500 * InsightRules.GIB), 0.0, 0.0, 95, List.of(), Set.of());
    }

    @SuppressWarnings("unchecked")
    private static InsightRules.Stats with(InsightRules.Stats s, Map<String, Object> change) {
        return new InsightRules.Stats(s.id(), s.name(), s.os(), s.state(), s.roomId(), s.roomName(),
                (Double) change.getOrDefault("recentCpu", s.recentCpu()), s.recentHours(), s.baseCpu(), s.baseCpuSd(),
                s.baseHours(), (Double) change.getOrDefault("recentMemory", s.recentMemory()), s.baseMemory(),
                s.baseMemorySd(), (Double) change.getOrDefault("recentNet", s.recentNet()), s.baseNet(),
                (Double) change.getOrDefault("cpu30", s.cpu30()), s.cpuPeak30(),
                (Double) change.getOrDefault("memory30", s.memory30()),
                (Double) change.getOrDefault("memoryHigh", s.memoryHighShare30()),
                (Long) change.getOrDefault("memoryTotal", s.memoryTotal()),
                (Long) change.getOrDefault("diskUsed", s.diskUsed()), s.diskTotal(),
                (Double) change.getOrDefault("diskSlope", s.diskSlopePerDay()),
                (Double) change.getOrDefault("cpuTrend", s.cpuTrendPerDay()),
                (Integer) change.getOrDefault("battery", s.batteryHealth()),
                (List<InsightRules.DiskState>) change.getOrDefault("disks", s.disks()),
                (Set<String>) change.getOrDefault("alerts", s.alerts()));
    }

    private static List<String> kinds(InsightRules.DeviceHealth h) {
        return h.findings().stream().map(InsightRules.Finding::kind).toList();
    }

    @Test
    void aCalmComputerIsHealthy() {
        InsightRules.DeviceHealth h = InsightRules.health(calm("PC-1"));
        assertThat(h.findings()).isEmpty();
        assertThat(h.score()).isEqualTo(100);
        assertThat(h.level()).isEqualTo("good");
    }

    @Test
    void failingDisksAndTheFreeSpaceTrendArePredicted() {
        InsightRules.DeviceHealth h = InsightRules.health(with(calm("PC-1"), Map.of(
                "disks", List.of(new InsightRules.DiskState("Disk 0", "failing", 65, 92, 40_000)),
                "diskUsed", (long) (440 * InsightRules.GIB), "diskSlope", 4 * InsightRules.GIB, "battery", 40)));
        assertThat(kinds(h)).containsExactly("disk_failing", "disk_worn", "disk_hot", "disk_full_soon",
                "battery_worn", "disk_old");
        InsightRules.Finding full = h.findings().get(3);
        assertThat(full.values()).containsEntry("days", 15).containsEntry("freeGb", 60.0);
        assertThat(full.fixes()).containsExactly("clean_temp", "disk_space");
        assertThat(h.findings().get(0).advice()).contains("replace_disk");
        assertThat(h.score()).isEqualTo(10);
        assertThat(h.level()).isEqualTo("poor");
        // Already below 5 % free: low space, critical, instead of a forecast.
        assertThat(kinds(InsightRules.health(with(calm("PC-2"), Map.of("diskUsed", (long) (490 * InsightRules.GIB),
                "diskSlope", 2 * InsightRules.GIB))))).containsExactly("disk_low");
    }

    @Test
    void aDiskWearingFastIsPredictedFromItsHistory() {
        InsightRules.DeviceHealth h = InsightRules.health(with(calm("PC-1"), Map.of("disks", List.of(
                new InsightRules.DiskState("Disk 0", "ok", 40, 61, 9_000, 10.0),
                new InsightRules.DiskState("Disk 1", "ok", 40, 20, 9_000, 1.0)))));
        assertThat(kinds(h)).containsExactly("disk_wearing");
        assertThat(h.findings().get(0).values()).containsEntry("days", 87).containsEntry("perMonth", 10.0);
        assertThat(h.findings().get(0).advice()).containsExactly("plan_replacement");
    }

    @Test
    void anomaliesCompareTheLastHoursWithTheComputersOwnWeek() {
        // 85 % processor against a usual 20 % with a spread of 4: far outside; memory 95 % against 50 %.
        InsightRules.DeviceHealth h = InsightRules.health(with(calm("PC-1"), Map.of("recentCpu", 85.0,
                "recentMemory", 95.0, "recentNet", 900 * InsightRules.MIB)));
        assertThat(kinds(h)).containsExactlyInAnyOrder("anomaly_cpu", "anomaly_memory", "anomaly_network");
        assertThat(h.findings().get(0).values()).containsKeys("recent", "usual");
        // 45 % is unusual for this computer but not high enough to matter.
        assertThat(kinds(InsightRules.health(with(calm("PC-2"), Map.of("recentCpu", 45.0))))).isEmpty();
        assertThat(InsightRules.zScore(30.0, 20.0, 0.0, 5)).isEqualTo(2.0);
    }

    @Test
    void aSlowRoomIsExplainedByItsMostCommonAndMostSeriousCauses() {
        List<InsightRules.DeviceHealth> room = List.of(
                InsightRules.health(with(calm("PC-1"), Map.of("memory30", 91.0, "memoryTotal",
                        (long) (4 * InsightRules.GIB), "recentNet", 900 * InsightRules.MIB))),
                InsightRules.health(with(calm("PC-2"), Map.of("memoryHigh", 0.5, "recentNet",
                        900 * InsightRules.MIB))),
                InsightRules.health(with(calm("PC-3"), Map.of("memory30", 88.0, "disks",
                        List.of(new InsightRules.DiskState("Disk 0", "warning", null, null, null))))),
                InsightRules.health(calm("PC-4")));
        List<InsightRules.Cause> causes = InsightRules.causes(room);
        assertThat(causes).extracting(InsightRules.Cause::kind).containsExactly("memory_pressure",
                "room_memory_short", "shared_network", "disk_warning", "anomaly_network");
        InsightRules.Cause memory = causes.get(0);
        assertThat(memory.devices()).isEqualTo(3);
        assertThat(memory.of()).isEqualTo(4);
        assertThat(memory.fixes()).containsExactly("restart");
        assertThat(memory.examples()).containsExactly("PC-1", "PC-2", "PC-3");
        assertThat(room.get(0).findings().get(0).advice()).contains("add_ram");
        assertThat(room.get(1).findings().get(0).advice()).doesNotContain("add_ram");
    }

    @Test
    void capacityNamesWhatARoomLacksAndWhenItsLoadReachesTheLimit() {
        List<InsightRules.Stats> stats = List.of(
                with(calm("PC-1"), Map.of("memory30", 90.0, "cpu30", 60.0, "cpuTrend", 0.2)),
                with(calm("PC-2"), Map.of("memory30", 89.0, "cpu30", 60.0, "cpuTrend", 0.2)));
        InsightRules.RoomCapacity c = InsightRules.capacity(ROOM, "203", stats,
                stats.stream().map(InsightRules::health).toList());
        assertThat(c.needs()).containsExactly("memory", "growing");
        assertThat(c.cpuLimitInDays()).isEqualTo(100);
        assertThat(c.memoryPressureShare()).isEqualTo(100);
        assertThat(InsightRules.capacity(ROOM, "204", List.of(), List.of()).needs()).containsExactly("no_computers");
        // Map 23.7: a room meant for 3 people with 2 computers lacks one.
        InsightRules.RoomCapacity seats = InsightRules.capacity(ROOM, "203", stats,
                stats.stream().map(InsightRules::health).toList(), 3);
        assertThat(seats.needs()).containsExactly("memory", "growing", "computers");
        assertThat(seats.missingComputers()).isEqualTo(1);
        assertThat(InsightRules.capacity(ROOM, "203", stats, stats.stream().map(InsightRules::health).toList(), 2)
                .needs()).doesNotContain("computers");
    }

    @Test
    void questionsInThreeLanguagesNameTheRoomOrComputerAndWhatTheyAsk() {
        UUID r203 = UUID.randomUUID();
        UUID r20 = UUID.randomUUID();
        UUID lab = UUID.randomUUID();
        UUID pc = UUID.randomUUID();
        Map<UUID, String> rooms = Map.of(r203, "203", r20, "20", lab, "Informatika");
        Map<UUID, String> devices = Map.of(pc, "PC-203-07");
        InsightRules.Question q = InsightRules.question("Nima sababdan 203-xonadagi kompyuterlar sekin ishlayapti?",
                rooms, devices);
        assertThat(q).isEqualTo(new InsightRules.Question("causes", r203, null));
        assertThat(InsightRules.question("Почему тормозят компьютеры в 203?", rooms, devices).roomId()).isEqualTo(r203);
        assertThat(InsightRules.question("Which disks will fail soon?", rooms, devices).intent()).isEqualTo("predictions");
        assertThat(InsightRules.question("Informatika xonasida resurs yetadimi?", rooms, devices))
                .isEqualTo(new InsightRules.Question("capacity", lab, null));
        assertThat(InsightRules.question("PC-203-07 da g‘ayritabiiy faollik bormi?", rooms, devices))
                .isEqualTo(new InsightRules.Question("anomalies", r203, pc));
        assertThat(InsightRules.question("Как состояние компьютеров?", rooms, devices).intent()).isEqualTo("health");
        assertThat(InsightRules.question("Salom", rooms, devices).intent()).isEqualTo("unknown");
    }

    private static InsightRules.Stats signals(InsightRules.Stats s, InsightRules.Signals x) {
        return new InsightRules.Stats(s.id(), s.name(), s.os(), s.state(), s.roomId(), s.roomName(), s.recentCpu(),
                s.recentHours(), s.baseCpu(), s.baseCpuSd(), s.baseHours(), s.recentMemory(), s.baseMemory(),
                s.baseMemorySd(), s.recentNet(), s.baseNet(), s.cpu30(), s.cpuPeak30(), s.memory30(),
                s.memoryHighShare30(), s.memoryTotal(), s.diskUsed(), s.diskTotal(), s.diskSlopePerDay(),
                s.cpuTrendPerDay(), s.batteryHealth(), s.disks(), s.alerts(), x);
    }

    private static InsightRules.Signals quiet() {
        return new InsightRules.Signals(6, 20.0, 0.0, 2.0, 0.0, 18.0, List.of(), List.of(), List.of());
    }

    @Test
    void theNetworkQualityTellsTheLocalNetworkFromThePathToTheServer() {
        assertThat(InsightRules.health(signals(calm("PC-1"), quiet())).findings()).isEmpty();
        // The gateway loses echoes: the room's own network.
        InsightRules.DeviceHealth local = InsightRules.health(signals(calm("PC-1"),
                new InsightRules.Signals(6, 400.0, 30.0, 40.0, 33.0, 18.0, List.of(), List.of(), List.of())));
        assertThat(kinds(local)).containsExactly("network_local");
        assertThat(local.findings().get(0).advice()).containsExactly("check_cable", "check_switch");
        // The gateway answers quickly, the server is slow against its usual time: beyond the school.
        InsightRules.DeviceHealth far = InsightRules.health(signals(calm("PC-1"),
                new InsightRules.Signals(6, 120.0, 0.0, 2.0, 0.0, 20.0, List.of(), List.of(), List.of())));
        assertThat(kinds(far)).containsExactly("network_server");
        assertThat(far.findings().get(0).fixes()).containsExactly("flush_dns", "diagnose");
        // Too few samples say nothing.
        assertThat(InsightRules.health(signals(calm("PC-1"),
                new InsightRules.Signals(2, 900.0, 100.0, null, null, null, List.of(), List.of(), List.of())))
                .findings()).isEmpty();
    }

    @Test
    void programsErrorsAndARecentUpdateExplainASlowRoom() {
        InsightRules.Signals busy = new InsightRules.Signals(6, 20.0, 0.0, 2.0, 0.0, 18.0,
                List.of(new InsightRules.ProgramUse("game.exe", 55, 1L << 30),
                        new InsightRules.ProgramUse("chrome.exe", 4, 3L << 30)),
                List.of(new InsightRules.RecentUpdate("KB5048667", 1.2), new InsightRules.RecentUpdate("KB1", 6)),
                List.of(new InsightRules.ErrorBurst("Application Error", 1000, 4, 0.2),
                        new InsightRules.ErrorBurst("Microsoft-Windows-Kernel-Power", 41, 1, 0),
                        new InsightRules.ErrorBurst("disk", 153, 2, 0),
                        new InsightRules.ErrorBurst("Service Control Manager", 7000, 60, 1)));
        InsightRules.DeviceHealth h = InsightRules.health(signals(calm("PC-1"), busy));
        assertThat(kinds(h)).containsExactly("disk_errors", "system_crashes", "heavy_program", "app_crashes",
                "error_burst", "recent_update");
        InsightRules.Finding update = h.findings().get(5);
        assertThat(update.values()).containsEntry("update", "KB5048667").containsEntry("count", 1L);
        assertThat(h.findings().get(4).values()).containsEntry("count", 67).containsEntry("source",
                "Service Control Manager");
        // An update with nothing wrong after it is no finding; a program using much memory is.
        InsightRules.DeviceHealth memory = InsightRules.health(signals(calm("PC-2"), new InsightRules.Signals(6, 20.0,
                0.0, 2.0, 0.0, 18.0, List.of(new InsightRules.ProgramUse("java.exe", 3, 4L << 30)),
                List.of(), List.of())));
        assertThat(kinds(memory)).containsExactly("heavy_program");
        assertThat(InsightRules.health(signals(calm("PC-3"), new InsightRules.Signals(6, 20.0, 0.0, 2.0, 0.0, 18.0,
                List.of(), List.of(new InsightRules.RecentUpdate("KB2", 0.5)), List.of()))).findings()).isEmpty();
        // Three computers with the same game and the same update: causes of the room.
        List<InsightRules.DeviceHealth> room = List.of(h, InsightRules.health(signals(calm("PC-4"), busy)),
                InsightRules.health(signals(calm("PC-5"), busy)), InsightRules.health(calm("PC-6")));
        List<InsightRules.Cause> causes = InsightRules.causes(room);
        assertThat(causes).extracting(InsightRules.Cause::kind).contains("room_heavy_program", "room_recent_update");
        assertThat(causes.stream().filter(c -> c.kind().equals("room_heavy_program")).findFirst().orElseThrow()
                .values()).containsEntry("program", "game.exe");
        assertThat(causes.stream().filter(c -> c.kind().equals("heavy_program")).findFirst().orElseThrow().values())
                .isEmpty();
    }
}
