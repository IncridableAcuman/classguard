package uz.classguard.platform.internal.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;
import uz.classguard.platform.api.StartupSettings;

/** Map 18.1 (D-268): the startup settings show plain values and never the path of a secret file. */
class EnvironmentStartupSettingsTest {

    @Test
    void secretFilesAreOnlySetOrNotSet() {
        Map<String, String> file = Map.of(
                "classguard.server.port", "8443",
                "classguard.tls.private-key-file", "/etc/classguard/secrets/tls.key",
                "classguard.agent.server-name", "agent.school.uz");
        var entries = EnvironmentStartupSettings.read(file::get);
        assertThat(entries).extracting(StartupSettings.Entry::key)
                .containsExactlyElementsOf(EnvironmentStartupSettings.KEYS);
        assertThat(entries).filteredOn(e -> e.key().equals("classguard.server.port")).singleElement()
                .isEqualTo(new StartupSettings.Entry("classguard.server.port", "8443", true, false));
        assertThat(entries).filteredOn(e -> e.key().equals("classguard.tls.private-key-file")).singleElement()
                .isEqualTo(new StartupSettings.Entry("classguard.tls.private-key-file", null, true, true));
        assertThat(entries).filteredOn(e -> e.key().equals("classguard.monitoring.token-file")).singleElement()
                .isEqualTo(new StartupSettings.Entry("classguard.monitoring.token-file", null, false, true));
        assertThat(entries).extracting(StartupSettings.Entry::value).doesNotContain("/etc/classguard/secrets/tls.key");
    }

    @Test
    void everySettingThatNamesAKeyPasswordOrTokenFileIsSecret() {
        EnvironmentStartupSettings.KEYS.stream()
                .filter(k -> k.endsWith("key-file") || k.endsWith("password-file") || k.endsWith("token-file"))
                .forEach(k -> assertThat(EnvironmentStartupSettings.SECRETS).as(k).contains(k));
    }
}
