package uz.classguard.enrollment.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/** D-159, NFR-SEC-005: 10 failed enrollments per direct address in 15 minutes, then 429 with a waiting time. */
class FailureLimitTest {

    private static final class MovableClock extends Clock {
        Instant now = Instant.parse("2026-12-26T10:00:00Z");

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

    private final MovableClock clock = new MovableClock();
    private final FailureLimit limit = new FailureLimit(clock);

    private void fail(String address, int times) {
        for (int i = 0; i < times; i++) {
            FailureLimit.Decision d = limit.acquire(address);
            assertThat(d.allowed()).as("attempt %d", i + 1).isTrue();
            d.ticket().finish(true);
        }
    }

    @Test
    void theEleventhAttemptAfterTenFailuresWaitsUntilTheFirstFailureLeavesTheWindow() {
        fail("192.0.2.1", 10);
        FailureLimit.Decision refused = limit.acquire("192.0.2.1");
        assertThat(refused.allowed()).isFalse();
        assertThat(refused.retryAfterSeconds()).isBetween(1L, 15L * 60 + 1);
        clock.now = clock.now.plusSeconds(15 * 60);
        assertThat(limit.acquire("192.0.2.1").allowed()).isTrue();
    }

    @Test
    void successesAreNotCounted() {
        for (int i = 0; i < 50; i++) {
            FailureLimit.Decision d = limit.acquire("192.0.2.2");
            assertThat(d.allowed()).isTrue();
            d.ticket().finish(false);
        }
        assertThat(limit.tracked()).isZero();
    }

    @Test
    void otherAddressesAreNotAffectedButOneIpv6NetworkCountsOnce() {
        fail("2001:db8:1:2::1", 5);
        fail("2001:db8:1:2::ffff", 5);
        assertThat(limit.acquire("2001:db8:1:2:aaaa::9").allowed()).isFalse();
        assertThat(limit.acquire("2001:db8:1:3::1").allowed()).isTrue();
        assertThat(limit.acquire("192.0.2.3").allowed()).isTrue();
    }

    @Test
    void theKeyIsTheAddressNeverAName() {
        assertThat(FailureLimit.key("192.0.2.1")).isEqualTo("v4:c0000201");
        assertThat(FailureLimit.key("2001:db8::1")).isEqualTo(FailureLimit.key("2001:db8:0:0:ffff::1"));
        assertThat(FailureLimit.key("example.org")).isEqualTo("unknown");
        assertThat(FailureLimit.key(null)).isEqualTo("unknown");
    }

    @Test
    void parallelAttemptsNeverPassTheLimit() throws Exception {
        int threads = 40;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger allowed = new AtomicInteger();
        List<java.util.concurrent.Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                start.await();
                FailureLimit.Decision d = limit.acquire("192.0.2.9");
                if (d.allowed()) {
                    allowed.incrementAndGet();
                    Thread.sleep(20);
                    d.ticket().finish(true);
                }
                return null;
            }));
        }
        start.countDown();
        for (java.util.concurrent.Future<?> f : futures) {
            f.get(10, TimeUnit.SECONDS);
        }
        pool.shutdown();
        assertThat(allowed.get()).isLessThanOrEqualTo(FailureLimit.MAX_FAILURES);
        assertThat(limit.acquire("192.0.2.9").allowed()).isFalse();
    }

    @Test
    void finishingTwiceCountsOnce() {
        FailureLimit.Decision d = limit.acquire("192.0.2.4");
        d.ticket().finish(true);
        d.ticket().finish(true);
        fail("192.0.2.4", 9);
        assertThat(limit.acquire("192.0.2.4").allowed()).isFalse();
    }
}
