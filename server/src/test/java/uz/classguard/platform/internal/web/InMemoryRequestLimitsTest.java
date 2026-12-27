package uz.classguard.platform.internal.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import uz.classguard.platform.api.RequestLimits.Limit;
import uz.classguard.platform.api.RequestLimits.Status;

/** Map 18.7: refusals per limit, this hour and the last 24 hours; older hours drop out. */
class InMemoryRequestLimitsTest {

    /** A clock the test moves. */
    private static final class MovingClock extends Clock {
        Instant now = Instant.parse("2026-12-27T10:30:00Z");

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private static Status of(List<Status> all, Limit limit) {
        return all.stream().filter(s -> s.limit() == limit).findFirst().orElseThrow();
    }

    @Test
    void countsPerLimitAndHourAndForgetsAfter24Hours() {
        MovingClock clock = new MovingClock();
        InMemoryRequestLimits limits = new InMemoryRequestLimits(clock);
        limits.refused(Limit.CONSOLE);
        limits.refused(Limit.CONSOLE);
        limits.refused(Limit.AGENT);
        assertThat(of(limits.status(), Limit.CONSOLE)).isEqualTo(new Status(Limit.CONSOLE, 2, 2));
        assertThat(of(limits.status(), Limit.ENROLLMENT)).isEqualTo(new Status(Limit.ENROLLMENT, 0, 0));

        clock.now = clock.now.plus(Duration.ofHours(1));
        limits.refused(Limit.CONSOLE);
        assertThat(of(limits.status(), Limit.CONSOLE)).isEqualTo(new Status(Limit.CONSOLE, 1, 3));
        assertThat(of(limits.status(), Limit.AGENT)).isEqualTo(new Status(Limit.AGENT, 0, 1));

        clock.now = clock.now.plus(Duration.ofHours(23));
        assertThat(of(limits.status(), Limit.CONSOLE)).isEqualTo(new Status(Limit.CONSOLE, 0, 1));
        clock.now = clock.now.plus(Duration.ofHours(1));
        assertThat(of(limits.status(), Limit.CONSOLE)).isEqualTo(new Status(Limit.CONSOLE, 0, 0));
        assertThat(limits.status()).extracting(Status::limit).containsExactly(Limit.values());
    }
}
