package uz.classguard.identity.internal.password;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** D-52, D-58, D-63: parallel limit, longest wait, queue limit, and the end of the overload state. */
class PasswordGateTest {

    private final ExecutorService pool = Executors.newCachedThreadPool();

    @AfterEach
    void stop() {
        pool.shutdownNow();
    }

    /** Occupies every place until {@code release} opens. */
    private List<Future<Integer>> occupy(PasswordGate gate, int n, CountDownLatch started, CountDownLatch release) {
        List<Future<Integer>> held = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            held.add(pool.submit(() -> gate.run(() -> {
                started.countDown();
                try {
                    release.await(30, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return 1;
            })));
        }
        return held;
    }

    @Test
    void aWaitLongerThanTheLimitIsOverload() throws Exception {
        PasswordGate gate = new PasswordGate(2, Duration.ofMillis(200), 10);
        CountDownLatch started = new CountDownLatch(2);
        CountDownLatch release = new CountDownLatch(1);
        List<Future<Integer>> held = occupy(gate, 2, started, release);
        assertThat(started.await(10, TimeUnit.SECONDS)).isTrue();
        assertThat(gate.busy()).isTrue();

        long start = System.nanoTime();
        assertThatThrownBy(() -> gate.run(() -> 1)).isInstanceOf(PasswordGate.Overloaded.class)
                .hasNoCause().hasMessage("password calculation overloaded");
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isBetween(Duration.ofMillis(150),
                Duration.ofSeconds(2));
        assertThat(gate.overloadCount()).isOne();

        release.countDown();
        for (Future<Integer> f : held) {
            assertThat(f.get(10, TimeUnit.SECONDS)).isOne();
        }
        assertThat(gate.busy()).as("the state ends when a place is free and nobody waits").isFalse();
        assertThat(gate.run(() -> 7)).isEqualTo(7);
    }

    @Test
    void aFullQueueIsOverloadAtOnce() throws Exception {
        PasswordGate gate = new PasswordGate(1, Duration.ofSeconds(5), 1);
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        occupy(gate, 1, started, release);
        assertThat(started.await(10, TimeUnit.SECONDS)).isTrue();
        Future<Integer> waiter = pool.submit(() -> gate.run(() -> 2));
        while (!gate.busy()) {
            Thread.onSpinWait();
        }
        Thread.sleep(100);
        long start = System.nanoTime();
        assertThatThrownBy(() -> gate.run(() -> 3)).isInstanceOf(PasswordGate.Overloaded.class);
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofMillis(500));
        release.countDown();
        assertThat(waiter.get(10, TimeUnit.SECONDS)).isEqualTo(2);
    }

    @Test
    void neverMoreThanTheParallelLimitAtOnce() throws Exception {
        PasswordGate gate = new PasswordGate(4, Duration.ofSeconds(10), 100);
        java.util.concurrent.atomic.AtomicInteger now = new java.util.concurrent.atomic.AtomicInteger();
        java.util.concurrent.atomic.AtomicInteger highest = new java.util.concurrent.atomic.AtomicInteger();
        List<Future<Integer>> all = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            all.add(pool.submit(() -> gate.run(() -> {
                highest.accumulateAndGet(now.incrementAndGet(), Math::max);
                try {
                    Thread.sleep(20);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                now.decrementAndGet();
                return 1;
            })));
        }
        for (Future<Integer> f : all) {
            f.get(30, TimeUnit.SECONDS);
        }
        assertThat(highest.get()).isLessThanOrEqualTo(4);
        assertThat(gate.overloadCount()).isZero();
    }

    @Test
    void refusesInvalidLimits() {
        assertThatThrownBy(() -> new PasswordGate(0, Duration.ofSeconds(1), 1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PasswordGate(1, Duration.ofSeconds(-1), 1))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
