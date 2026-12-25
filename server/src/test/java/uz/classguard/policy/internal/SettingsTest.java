package uz.classguard.policy.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** AT-060 and FR-POL-001/1: only defined settings with allowed values. */
class SettingsTest {

    private static Map<String, Object> map(Object... pairs) {
        Map<String, Object> m = new HashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            m.put((String) pairs[i], pairs[i + 1]);
        }
        return m;
    }

    @Test
    void allowedSettingsAreAccepted() {
        assertThat(Settings.parse(map("firewall", true, "screenLockMinutes", 1))).isEqualTo(new Settings(true, 1));
        assertThat(Settings.parse(map("screenLockMinutes", 60))).isEqualTo(new Settings(null, 60));
        assertThat(Settings.parse(map("firewall", null))).isEqualTo(Settings.NONE);
        assertThat(Settings.parse(null).isEmpty()).isTrue();
    }

    @Test
    void invalidAndUnknownSettingsName422WithTheField() {
        Object[][] bad = {{"screenLockMinutes", 0}, {"screenLockMinutes", 61}, {"screenLockMinutes", "10"},
            {"screenLockMinutes", 10.5}, {"screenLockMinutes", 10_000_000_000L}, {"firewall", false},
            {"firewall", "on"}, {"usbStorage", false}, {"shell", "rm -rf /"}};
        for (Object[] b : bad) {
            assertThatThrownBy(() -> Settings.parse(map(b[0], b[1]))).as("%s=%s", b[0], b[1])
                    .isInstanceOf(PolicyInvalid.class).extracting("field").isEqualTo("settings." + b[0]);
        }
    }

    @Test
    void changesBetweenVersionsNameEverySetting() {
        assertThat(Settings.changes(null, new Settings(true, 10))).containsExactly(
                new Settings.Change("firewall", null, true), new Settings.Change("screenLockMinutes", null, 10));
        assertThat(Settings.changes(new Settings(true, 10), new Settings(null, 5))).containsExactly(
                new Settings.Change("firewall", true, null), new Settings.Change("screenLockMinutes", 10, 5));
        assertThat(Settings.changes(new Settings(true, 10), new Settings(true, 10))).isEqualTo(List.of());
        assertThat(new Settings(true, 10).describe()).isEqualTo("firewall=on screenLockMinutes=10");
        assertThat(Settings.NONE.describe()).isEqualTo("none");
    }
}
