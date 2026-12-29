package uz.classguard.platform.internal.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;

/** classguard.database.connect-timeout: 5 s when not set; a whole number of seconds from 1 to 120 otherwise. */
class PoolSettingsConnectTimeoutTest {

    @Test
    void defaultsWhenNotSet() {
        assertThat(StorageConfiguration.poolSettingsFor(null)).isEqualTo(PoolSettings.defaults());
        assertThat(StorageConfiguration.poolSettingsFor(" ")).isEqualTo(PoolSettings.defaults());
    }

    @Test
    void takesWholeSeconds() {
        PoolSettings settings = StorageConfiguration.poolSettingsFor("30");
        assertThat(settings.connectTimeout()).isEqualTo(Duration.ofSeconds(30));
        assertThat(settings.withConnectTimeout(PoolSettings.defaults().connectTimeout()))
                .isEqualTo(PoolSettings.defaults());
    }

    @Test
    void theSharedCheckNamesTheKeyOnly() {
        assertThat(PoolSettings.connectTimeoutProblem("k", null)).isNull();
        assertThat(PoolSettings.connectTimeoutProblem("k", "120")).isNull();
        assertThat(PoolSettings.connectTimeoutProblem("k", "1")).isNull();
        assertThat(PoolSettings.connectTimeoutProblem("k", "x9")).isEqualTo("k: a whole number of seconds from 1 to 120");
        assertThat(PoolSettings.defaults().withMaximumPoolSize(1).withConnectTimeout("7").connectTimeout())
                .isEqualTo(Duration.ofSeconds(7));
    }

    @Test
    void refusesOtherValuesWithoutShowingThem() {
        for (String value : new String[] {"0", "121", "-1", "5s", "1000", "abc"}) {
            assertThatThrownBy(() -> StorageConfiguration.poolSettingsFor(value)).as(value)
                    .isInstanceOf(DatabaseStartupException.class)
                    .hasMessage("classguard.database.connect-timeout: a whole number of seconds from 1 to 120");
        }
    }
}
