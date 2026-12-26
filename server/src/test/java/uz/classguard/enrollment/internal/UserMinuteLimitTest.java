package uz.classguard.enrollment.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** D-159, NFR-SEC-005: the token routes allow 300 requests per user per minute, then 429 until the next minute. */
class UserMinuteLimitTest {

    @Test
    void the301stRequestInAMinuteWaitsForTheNextMinuteAndOtherUsersAreFree() {
        UserMinuteLimit limit = new UserMinuteLimit(Clock.fixed(Instant.parse("2026-12-26T10:00:20Z"),
                ZoneOffset.UTC));
        UUID user = UUID.randomUUID();
        for (int i = 0; i < UserMinuteLimit.PER_MINUTE; i++) {
            assertThat(limit.tryAcquire(user)).isZero();
        }
        assertThat(limit.tryAcquire(user)).isEqualTo(40);
        assertThat(limit.tryAcquire(UUID.randomUUID())).isZero();
    }

    @Test
    void aNewMinuteStartsAgain() {
        UUID user = UUID.randomUUID();
        UserMinuteLimit first = new UserMinuteLimit(Clock.fixed(Instant.parse("2026-12-26T10:00:59Z"),
                ZoneOffset.UTC));
        for (int i = 0; i <= UserMinuteLimit.PER_MINUTE; i++) {
            first.tryAcquire(user);
        }
        assertThat(first.tryAcquire(user)).isEqualTo(1);
    }
}
