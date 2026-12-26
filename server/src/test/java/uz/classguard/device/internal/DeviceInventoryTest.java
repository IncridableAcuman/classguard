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
}
