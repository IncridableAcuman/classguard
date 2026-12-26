package uz.classguard.platform.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;

/** The in-memory limit of D-159 / ADR-014: 10 failures per network in 15 minutes, atomic check and count. */
class SlidingWindowLimitTest {

    private static final class MovingClock extends Clock {
        Instant now = Instant.parse("2026-12-26T10:00:00Z");

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private final MovingClock clock = new MovingClock();
    private final SlidingWindowLimit limit = new SlidingWindowLimit(10, Duration.ofMinutes(15), 3, clock);

    @Test
    void theEleventhAttemptWithinTheWindowWaitsUntilTheOldestEnds() {
        for (int i = 0; i < 10; i++) {
            assertThat(limit.tryAcquire("198.51.100.7")).isEmpty();
            clock.now = clock.now.plusSeconds(30);
        }
        Optional<Duration> wait = limit.tryAcquire("198.51.100.7");
        // The first attempt was at 10:00:00, now is 10:05:00: 10 minutes remain.
        assertThat(wait).contains(Duration.ofMinutes(10));
        clock.now = Instant.parse("2026-12-26T10:15:00Z");
        assertThat(limit.tryAcquire("198.51.100.7")).isEmpty();
    }

    @Test
    void aReleasedAttemptDoesNotCount() {
        for (int i = 0; i < 20; i++) {
            assertThat(limit.tryAcquire("a")).isEmpty();
            limit.release("a");
        }
        assertThat(limit.keys()).isZero();
    }

    @Test
    void keysAreIndependent() {
        for (int i = 0; i < 10; i++) {
            limit.tryAcquire("a");
        }
        assertThat(limit.tryAcquire("a")).isPresent();
        assertThat(limit.tryAcquire("b")).isEmpty();
    }

    @Test
    void aFullTableFirstForgetsEndedKeysThenRefusesNewOnes() {
        limit.tryAcquire("a");
        limit.tryAcquire("b");
        limit.tryAcquire("c");
        assertThat(limit.tryAcquire("d")).contains(Duration.ofMinutes(15));
        clock.now = clock.now.plus(Duration.ofMinutes(16));
        assertThat(limit.tryAcquire("d")).isEmpty();
        assertThat(limit.keys()).isEqualTo(1);
    }

    /** Audit 2026-12-26: a full table is told apart (503, plan §6) and scanned at most once a second. */
    @Test
    void aFullTableIsReportedAsFullAndScannedAtMostOnceASecond() {
        Instant start = clock.now;
        limit.admit("a");
        clock.now = start.plus(Duration.ofMinutes(15)).minusMillis(500);
        limit.admit("b");
        limit.admit("c");
        assertThat(limit.admit("d")).contains(new SlidingWindowLimit.Refusal(Duration.ofMinutes(15), true));
        // "a" has ended, but the last scan was 600 ms ago: no new scan yet.
        clock.now = start.plus(Duration.ofMinutes(15)).plusMillis(100);
        assertThat(limit.admit("d")).hasValueSatisfying(r -> assertThat(r.full()).isTrue());
        clock.now = start.plus(Duration.ofMinutes(15)).plusMillis(600);
        assertThat(limit.admit("d")).isEmpty();
        // A used-up key is not "full".
        for (int i = 0; i < 9; i++) {
            limit.admit("d");
        }
        assertThat(limit.admit("d")).hasValueSatisfying(r -> assertThat(r.full()).isFalse());
    }

    @Test
    void parallelRequestsNeverPassTheLimitTogether() throws Exception {
        SlidingWindowLimit shared = new SlidingWindowLimit(10, Duration.ofMinutes(15), 10, Clock.systemUTC());
        ExecutorService pool = Executors.newFixedThreadPool(16);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Boolean>> results = new ArrayList<>();
        for (int i = 0; i < 64; i++) {
            results.add(pool.submit(() -> {
                start.await();
                return shared.tryAcquire("203.0.113.9").isEmpty();
            }));
        }
        start.countDown();
        int allowed = 0;
        for (Future<Boolean> r : results) {
            allowed += r.get() ? 1 : 0;
        }
        pool.shutdown();
        assertThat(allowed).isEqualTo(10);
    }

    @Test
    void theNetworkKeyIsTheAddressOrItsIpv6Slash64() {
        assertThat(SlidingWindowLimit.network("192.0.2.4")).isEqualTo("192.0.2.4");
        assertThat(SlidingWindowLimit.network("2001:db8:1:2:aaaa:bbbb:cccc:dddd")).isEqualTo("2001:db8:1:2:0:0:0:0/64");
        assertThat(SlidingWindowLimit.network("2001:db8:1:2::1")).isEqualTo(SlidingWindowLimit.network("2001:db8:1:2::ffff"));
        assertThat(SlidingWindowLimit.network("example.org")).isEqualTo("unknown");
        assertThat(SlidingWindowLimit.network(null)).isEqualTo("unknown");
    }
}
