package uz.classguard.platform.internal.storage;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;

/** DatabaseHealth without a database: result, time limit, reuse of a result, one check at a time. */
class DatabaseHealthTest {

    private final AtomicLong now = new AtomicLong();
    private final AtomicInteger connections = new AtomicInteger();

    /** A data source whose connection answers the version query with {@code version} or throws. */
    private DataSource source(Supplier<Integer> version) {
        return proxy(DataSource.class, (m, a) -> {
            if (m.equals("getConnection")) {
                connections.incrementAndGet();
                Integer v = version.get();
                return proxy(Connection.class, (cm, ca) -> switch (cm) {
                    case "prepareStatement" -> proxy(PreparedStatement.class, (sm, sa) -> switch (sm) {
                        case "executeQuery" -> rows(v);
                        default -> null;
                    });
                    default -> null;
                });
            }
            throw new UnsupportedOperationException(m);
        });
    }

    private static ResultSet rows(int version) {
        AtomicInteger read = new AtomicInteger();
        return proxy(ResultSet.class, (m, a) -> switch (m) {
            case "next" -> read.getAndIncrement() == 0;
            case "getInt" -> version;
            default -> null;
        });
    }

    interface Call {
        Object call(String method, Object[] arguments) throws Exception;
    }

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, Call call) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type},
                (p, method, arguments) -> method.getReturnType() == boolean.class && !method.getName().equals("next")
                        ? Boolean.FALSE : call.call(method.getName(), arguments));
    }

    private DatabaseHealth health(DataSource source, Duration limit) {
        return new DatabaseHealth(source, now::get, Duration.ofSeconds(2), limit);
    }

    @Test
    void healthyOnlyWithTheExpectedStructureVersion() {
        try (DatabaseHealth ok = health(source(() -> StructureVersion.EXPECTED), Duration.ofSeconds(3));
                DatabaseHealth older = health(source(() -> StructureVersion.EXPECTED - 1), Duration.ofSeconds(3));
                DatabaseHealth down = health(source(() -> {
                    throw new IllegalStateException(new SQLException("down", "08001"));
                }), Duration.ofSeconds(3))) {
            assertThat(ok.healthy()).isTrue();
            assertThat(older.healthy()).isFalse();
            assertThat(down.healthy()).isFalse();
        }
    }

    @Test
    void aHangingDatabaseIsReportedWithinTheLimit() {
        CountDownLatch release = new CountDownLatch(1);
        try (DatabaseHealth hanging = health(source(() -> {
            try {
                release.await(30, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return StructureVersion.EXPECTED;
        }), Duration.ofMillis(300))) {
            long start = System.nanoTime();
            assertThat(hanging.healthy()).isFalse();
            assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(2));
            now.addAndGet(Duration.ofSeconds(3).toNanos());
            assertThat(hanging.healthy()).as("the hanging check is not started again").isFalse();
            assertThat(connections.get()).isEqualTo(1);
            release.countDown();
        }
    }

    @Test
    void aResultIsReusedForTwoSecondsThenCheckedAgain() {
        AtomicInteger version = new AtomicInteger(StructureVersion.EXPECTED);
        try (DatabaseHealth health = health(source(version::get), Duration.ofSeconds(3))) {
            assertThat(health.healthy()).isTrue();
            version.set(0);
            now.addAndGet(Duration.ofMillis(1500).toNanos());
            assertThat(health.healthy()).as("reused").isTrue();
            assertThat(connections.get()).isEqualTo(1);
            now.addAndGet(Duration.ofMillis(600).toNanos());
            assertThat(health.healthy()).as("checked again").isFalse();
            assertThat(connections.get()).isEqualTo(2);
        }
    }

    @Test
    void manyParallelRequestsMakeOneCheck() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        ExecutorService callers = Executors.newFixedThreadPool(20);
        try (DatabaseHealth health = health(source(() -> {
            try {
                release.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return StructureVersion.EXPECTED;
        }), Duration.ofSeconds(3))) {
            java.util.List<Future<Boolean>> answers = new java.util.ArrayList<>();
            for (int i = 0; i < 20; i++) {
                answers.add(callers.submit(health::healthy));
            }
            Thread.sleep(200);
            release.countDown();
            for (Future<Boolean> answer : answers) {
                assertThat(answer.get(5, TimeUnit.SECONDS)).isTrue();
            }
            assertThat(connections.get()).isEqualTo(1);
        } finally {
            callers.shutdownNow();
        }
    }
}
