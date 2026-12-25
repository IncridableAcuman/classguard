package uz.classguard.device.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;

/** FR-MON-002/1, /2 and the alternative flow: limits from the server's own time only. */
class ConnectionTest {

    private static final Instant NOW = Instant.parse("2026-12-25T10:00:00Z");

    @Test
    void onlineUpTo180SecondsThenOffline() {
        assertThat(Connection.of(null, NOW)).isEqualTo(Connection.NEVER_CONNECTED);
        assertThat(Connection.of(NOW.minusSeconds(180), NOW)).isEqualTo(Connection.ONLINE);
        assertThat(Connection.of(NOW.minusSeconds(181), NOW)).isEqualTo(Connection.OFFLINE);
        // A stored time slightly ahead (several server nodes, clock steps) never makes a device offline.
        assertThat(Connection.of(NOW.plusSeconds(5), NOW)).isEqualTo(Connection.ONLINE);
    }

    @Test
    void staleAfter30DaysWithoutContactAlsoForNeverConnected() {
        assertThat(Connection.stale(NOW.minusSeconds(30L * 86_400), null, NOW)).isFalse();
        assertThat(Connection.stale(NOW.minusSeconds(30L * 86_400 + 1), null, NOW)).isTrue();
        assertThat(Connection.stale(null, NOW.minusSeconds(31L * 86_400), NOW)).isTrue();
        assertThat(Connection.stale(null, NOW.minusSeconds(86_400), NOW)).isFalse();
    }

    @Test
    void apiCodes() {
        assertThat(Connection.parse("never_connected")).isEqualTo(Connection.NEVER_CONNECTED);
        assertThat(Connection.parse("checking")).isEqualTo(Connection.CHECKING);
        assertThat(Connection.parse("ONLINE")).isNull();
    }
}
