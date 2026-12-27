package uz.classguard.device.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import uz.classguard.device.api.DeviceRegistration;

/** The checks of an inventory report (FR-INV-001 alternative flow, FR-INV-003, SRS §7.3). */
class DeviceInventoryTest {

    private static final Instant NOW = Instant.parse("2026-12-26T10:00:00Z");

    private static DeviceInventory.Facts facts(String model, Integer cores, Long disk, Long free,
            Map<String, String> unknown) {
        return new DeviceInventory.Facts(" PC-12 ", "Dell", model, null, "", cores, 8L << 30, disk, free, "Ubuntu",
                "24.04", null, "amd64", unknown);
    }

    private static String field(DeviceInventory.Report r) {
        try {
            DeviceInventory.check(r);
            return "valid";
        } catch (DeviceRegistration.InvalidFact e) {
            return e.field();
        }
    }

    @Test
    void textsAreStrippedAndBlankValuesAreAbsent() {
        DeviceInventory.Report r = DeviceInventory.check(new DeviceInventory.Report(NOW, false,
                facts("M", 4, 100L, 50L, null)));
        assertThat(r.facts().hostName()).isEqualTo("PC-12");
        assertThat(r.facts().processor()).isNull();
        assertThat(r.facts().unknown()).isEmpty();
    }

    @Test
    void invalidValuesAreNamed() {
        assertThat(field(new DeviceInventory.Report(null, true, null))).isEqualTo("collectedAt");
        assertThat(field(new DeviceInventory.Report(NOW, false, null))).isEqualTo("unchanged");
        assertThat(field(new DeviceInventory.Report(NOW, true, facts("M", 4, 1L, 1L, null)))).isEqualTo("unchanged");
        assertThat(field(new DeviceInventory.Report(NOW, false, facts("M\u0007", 4, 1L, 1L, null))))
                .isEqualTo("model");
        assertThat(field(new DeviceInventory.Report(NOW, false, facts("x".repeat(201), 4, 1L, 1L, null))))
                .isEqualTo("model");
        assertThat(field(new DeviceInventory.Report(NOW, false, facts("M", 0, 1L, 1L, null))))
                .isEqualTo("processorCores");
        assertThat(field(new DeviceInventory.Report(NOW, false, facts("M", 4, 0L, null, null))))
                .isEqualTo("diskBytes");
        assertThat(field(new DeviceInventory.Report(NOW, false, facts("M", 4, 10L, 11L, null))))
                .isEqualTo("diskFreeBytes");
        assertThat(field(new DeviceInventory.Report(NOW, false, facts("M", 4, null, 1L, null))))
                .isEqualTo("diskFreeBytes");
    }

    @Test
    void aReasonIsOnlyForAKnownFieldWithoutAValue() {
        assertThat(field(new DeviceInventory.Report(NOW, false, facts("M", 4, 1L, 1L,
                Map.of("serialNumber", "access denied"))))).isEqualTo("valid");
        assertThat(field(new DeviceInventory.Report(NOW, false, facts("M", 4, 1L, 1L,
                Map.of("processor", "not readable"))))).isEqualTo("valid");
        assertThat(field(new DeviceInventory.Report(NOW, false, facts("M", 4, 1L, 1L, Map.of("model", "x")))))
                .isEqualTo("unknown.model");
        assertThat(field(new DeviceInventory.Report(NOW, false, facts("M", 4, 1L, 1L, Map.of("mac", "x")))))
                .isEqualTo("unknown.field");
        assertThat(field(new DeviceInventory.Report(NOW, false, facts("M", 4, 1L, 1L,
                Map.of("serialNumber", " "))))).isEqualTo("unknown.serialNumber");
    }

    @Test
    void changesNameThePartsAndLeaveOutTheFreeSpace() {
        DeviceInventory.Facts before = DeviceInventory.check(new DeviceInventory.Report(NOW, false,
                facts("A", 4, 100L, 50L, null))).facts();
        DeviceInventory.Facts after = DeviceInventory.check(new DeviceInventory.Report(NOW, false,
                facts("B", 8, 100L, 10L, null))).facts();
        assertThat(DeviceInventory.changes(before, before)).isEmpty();
        assertThat(DeviceInventory.changes(before, after)).isEqualTo(List.of("model", "processor cores"));
    }

    @Test
    void theCheckRefusesNull() {
        assertThatThrownBy(() -> DeviceInventory.check(null)).isInstanceOf(DeviceRegistration.InvalidFact.class);
    }

    private static DeviceInventory.Program p(String name, String version) {
        return new DeviceInventory.Program(name, version, null);
    }

    @Test
    void aSoftwareListIsNormalizedAndCheckedProgramByProgram() {
        DeviceInventory.Report r = DeviceInventory.check(new DeviceInventory.Report(NOW, false,
                facts("M", 4, 100L, 50L, null), java.util.Arrays.asList(
                        new DeviceInventory.Program(" Zoom ", " 6.1 ", " "), p("7-Zip", null), p("Zoom", "6.1"))));
        assertThat(r.software()).containsExactly(p("7-Zip", ""), p("Zoom", "6.1"));
        assertThat(field(new DeviceInventory.Report(NOW, false, facts("M", 4, 100L, 50L, null),
                java.util.List.of(p("A", "1"), p(" ", "1"))))).isEqualTo("software[2].name");
        assertThat(field(new DeviceInventory.Report(NOW, false, facts("M", 4, 100L, 50L, null),
                java.util.List.of(p("A", "1\n2"))))).isEqualTo("software[1].version");
        assertThat(field(new DeviceInventory.Report(NOW, false, facts("M", 4, 100L, 50L, null),
                java.util.Collections.nCopies(DeviceInventory.MAX_PROGRAMS + 1, p("A", "1"))))).isEqualTo("software");
        assertThat(field(new DeviceInventory.Report(NOW, true, null, java.util.List.of()))).isEqualTo("unchanged");
        // A reason for the software only when no list is sent.
        assertThat(field(new DeviceInventory.Report(NOW, false, facts("M", 4, 100L, 50L,
                Map.of("software", "registry not readable")), null))).isEqualTo("valid");
        assertThat(field(new DeviceInventory.Report(NOW, false, facts("M", 4, 100L, 50L,
                Map.of("software", "registry not readable")), java.util.List.of()))).isEqualTo("unknown.software");
    }

    @Test
    void softwareChangesNameInstallsUpdatesAndRemovals() {
        assertThat(DeviceInventory.softwareChanges(java.util.List.of(p("Zoom", "6.1")),
                java.util.List.of(p("zoom", "6.1")))).isNull();
        assertThat(DeviceInventory.softwareChanges(
                java.util.List.of(p("Chrome", "130"), p("Roblox", ""), p("Zoom", "6.1")),
                java.util.List.of(p("Chrome", "131"), p("Steam", "2.10"), p("Zoom", "6.1"))))
                .isEqualTo("Software changed: installed Steam 2.10; updated Chrome 130 → 131; removed Roblox.");
        java.util.List<DeviceInventory.Program> many = new java.util.ArrayList<>();
        for (int i = 0; i < 100; i++) {
            many.add(p("Program number " + i, "1.0"));
        }
        String text = DeviceInventory.softwareChanges(java.util.List.of(), many);
        assertThat(text.length()).isLessThanOrEqualTo(DeviceInventory.MAX_SUMMARY);
        assertThat(text).startsWith("Software changed: installed Program number 0 1.0;").matches(".* \\(\\+\\d+ more\\)\\.");
    }

    private static String protection(DeviceInventory.Protection p) {
        return field(new DeviceInventory.Report(NOW, false, facts("M", 4, 100L, 50L, null), null, p));
    }

    /** FR-INV-002, FR-INV-004 (D-239): only on, off or absent; a count with its time; a reason only when absent. */
    @Test
    void theProtectionPartIsChecked() {
        Map<String, String> none = Map.of();
        assertThat(protection(new DeviceInventory.Protection("on", "off", null, 2, NOW.minusSeconds(60),
                Map.of("screenLock", "can be changed by the user")))).isEqualTo("valid");
        assertThat(protection(new DeviceInventory.Protection("ON", null, null, null, null, none)))
                .isEqualTo("protection.diskEncryption");
        assertThat(protection(new DeviceInventory.Protection(null, "yes", null, null, null, none)))
                .isEqualTo("protection.firewall");
        assertThat(protection(new DeviceInventory.Protection(null, null, null, 2, null, none)))
                .isEqualTo("protection.updatesMissing");
        assertThat(protection(new DeviceInventory.Protection(null, null, null, -1, NOW, none)))
                .isEqualTo("protection.updatesMissing");
        assertThat(protection(new DeviceInventory.Protection(null, null, null, 1, NOW.plusSeconds(1), none)))
                .isEqualTo("protection.updatesCheckedAt");
        assertThat(protection(new DeviceInventory.Protection("on", null, null, null, null, Map.of("diskEncryption",
                "x")))).isEqualTo("protection.unknown.diskEncryption");
        assertThat(protection(new DeviceInventory.Protection(null, null, null, null, null, Map.of("bios", "x"))))
                .isEqualTo("protection.unknown.field");
        // "unchanged" carries no protection part.
        assertThat(field(new DeviceInventory.Report(NOW, true, null, null,
                new DeviceInventory.Protection(null, null, null, null, null, none)))).isEqualTo("unchanged");
    }

    @Test
    void protectionChangesNameEachChangedPartOrNothing() {
        DeviceInventory.Protection a = new DeviceInventory.Protection("on", "on", null, 3, NOW, Map.of());
        assertThat(DeviceInventory.protectionChanges(a, a)).isNull();
        assertThat(DeviceInventory.protectionChanges(a, new DeviceInventory.Protection("off", "on", "on", null,
                null, Map.of()))).isEqualTo("Protection changed: disk encryption on → off, screen lock unknown → on,"
                        + " missing updates 3 → unknown.");
    }
}
