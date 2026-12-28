package uz.classguard.device.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Kinds, the fixed command catalog and the cleaning of agent text (D-200, D-201); no database. */
class DeviceTasksTest {

    @Test
    void onlyTypedKindsAndCatalogNamesAreAccepted() {
        assertThat(DeviceTasks.checkKind("lock", null, false)).isEmpty();
        assertThat(DeviceTasks.checkKind("command", "flush_dns", false)).isEmpty();
        assertThat(DeviceTasks.checkKind("command", "agent_log", false)).isEmpty();
        assertThat(DeviceTasks.checkKind("command", "clean_temp", false)).isEmpty();
        assertThat(DeviceTasks.checkKind("command", "restart_print_spooler", false)).isEmpty();
        assertThat(DeviceTasks.checkKind("command", "powershell -c whoami", false)).isEqualTo(Optional.of("command"));
        assertThat(DeviceTasks.checkKind("command", null, false)).isEqualTo(Optional.of("command"));
        assertThat(DeviceTasks.checkKind("diagnose", "disk_space", false)).isEqualTo(Optional.of("command"));
        assertThat(DeviceTasks.checkKind("script", null, false)).isEqualTo(Optional.of("kind"));
        assertThat(DeviceTasks.checkKind(null, null, false)).isEqualTo(Optional.of("kind"));
        // A room takes only the power and session actions.
        assertThat(DeviceTasks.checkKind("sign_out", null, true)).isEmpty();
        assertThat(DeviceTasks.checkKind("diagnose", null, true)).isEqualTo(Optional.of("kind"));
        assertThat(DeviceTasks.checkKind("command", "disk_space", true)).isEqualTo(Optional.of("kind"));
        assertThat(DeviceTasks.CATALOG).allMatch(name -> name.matches("^[a-z][a-z_]{1,39}$"));
    }

    @Test
    void agentTextIsCutAndControlCharactersAreDropped() {
        assertThat(DeviceTasks.clean(null, 10, true)).isNull();
        assertThat(DeviceTasks.clean("\u0000\u0007", 10, true)).isNull();
        assertThat(DeviceTasks.clean("a\tb\r\nc\u001b[0m", 100, true)).isEqualTo("a\tb\r\nc[0m");
        assertThat(DeviceTasks.clean("a\nb", 100, false)).isEqualTo("ab");
        assertThat(DeviceTasks.clean("x".repeat(20), 5, true)).isEqualTo("xxxxx");
        assertThat(DeviceTasks.clean("abcd\uD83D\uDE00", 5, true)).isEqualTo("abcd");
    }
}
