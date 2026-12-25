package uz.classguard.platform.internal.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static uz.classguard.support.TestSchema.ORG_A;
import static uz.classguard.support.TestSchema.ORG_B;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.StorageException;
import uz.classguard.platform.api.StorageSession;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestSchema;

/**
 * Part 3, B-STORE against a real PostgreSQL 18.7 (AT-200 b, c1, f; AT-204; transactions; context leak).
 * The pool has one connection, so every call reuses the same database session: this is the case in which
 * a context could leak.
 */
class StorageIntegrationTest {

    private static final OrganizationId A = new OrganizationId(UUID.fromString(ORG_A));
    private static final OrganizationId B = new OrganizationId(UUID.fromString(ORG_B));

    private static TestMaterial material;
    private static java.nio.file.Path password;
    private static StorageTestSupport support;
    private static JdbcStorage storage;

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        TestSchema.prepare(TestDatabase.shared());
        password = StorageTestSupport.newPassword(TestDatabase.shared(), material);
        support = new StorageTestSupport(TestDatabase.shared(), password,
                PoolSettings.defaults().withMaximumPoolSize(1).withConnectionTimeout(Duration.ofSeconds(1)));
        storage = support.storage;
    }

    @AfterAll
    static void stop() {
        support.close();
        material.close();
    }

    @BeforeEach
    void clear() {
        TestDatabase.shared().admin("classguard", "TRUNCATE cgt_rls.notes;");
    }

    @Test
    void connectsAsTheApplicationAccountOverTls13() {
        Row row = storage.inPlatform(Access.READ_ONLY, s -> s.queryOne(
                "SELECT current_user AS who, s.ssl, s.version FROM pg_stat_ssl s WHERE s.pid = pg_backend_pid()")
                .orElseThrow());
        assertThat(row.getString("who")).isEqualTo("classguard_app");
        assertThat(row.getBoolean("ssl")).isTrue();
        assertThat(row.getString("version")).isEqualTo("TLSv1.3");
    }

    @Test
    void organizationSeesOnlyItsOwnRows() {
        insert(A, 1, "a1");
        insert(B, 1, "b1");
        insert(B, 2, "b2");
        assertThat(texts(A)).containsExactly("a1");
        assertThat(texts(B)).containsExactly("b1", "b2");
        // a row of another organization cannot be written (WITH CHECK)
        assertThatThrownBy(() -> storage.inOrganization(A, Access.READ_WRITE, s -> s.update(
                "INSERT INTO cgt_rls.notes (org, id, text) VALUES (?, 9, 'x')", B)))
                .isInstanceOf(StorageException.NotPermitted.class);
        // and not changed or deleted
        assertThat(storage.<Integer>inOrganization(A, Access.READ_WRITE,
                s -> s.update("DELETE FROM cgt_rls.notes WHERE org = ?", B))).isZero();
        assertThat(texts(B)).hasSize(2);
    }

    @Test
    void withoutOrganizationNoOrganizationRowIsVisible() {
        insert(A, 1, "a1");
        assertThat(storage.<List<Row>>inPlatform(Access.READ_ONLY, s -> s.query("SELECT * FROM cgt_rls.notes"))).isEmpty();
        assertThatThrownBy(() -> storage.inPlatform(Access.READ_WRITE, s -> s.update(
                "INSERT INTO cgt_rls.notes (org, id, text) VALUES (?, 2, 'x')", A)))
                .isInstanceOf(StorageException.NotPermitted.class);
    }

    @Test
    void contextEndsWithTheTransactionAndNeverReachesTheNextUserOfTheConnection() {
        insert(A, 1, "a1");
        Row inA = storage.inOrganization(A, Access.READ_ONLY, StorageIntegrationTest::sessionState);
        Row after = storage.inPlatform(Access.READ_ONLY, StorageIntegrationTest::sessionState);
        assertThat(inA.getString("org")).isEqualTo(ORG_A);
        assertThat(inA.getString("ctx")).isEqualTo("organization");
        assertThat(after.getLong("pid")).as("same pooled connection").isEqualTo(inA.getLong("pid"));
        assertThat(after.getString("org")).isEmpty();
        assertThat(after.getString("ctx")).isEqualTo("platform");
        assertThat(storage.<List<Row>>inPlatform(Access.READ_ONLY, s -> s.query("SELECT * FROM cgt_rls.notes"))).isEmpty();

        // also after a rollback
        assertThatThrownBy(() -> storage.inOrganization(A, Access.READ_ONLY, s -> {
            throw new IllegalStateException("work failed");
        })).isInstanceOf(IllegalStateException.class);
        Row afterRollback = storage.inPlatform(Access.READ_ONLY, StorageIntegrationTest::sessionState);
        assertThat(afterRollback.getLong("pid")).isEqualTo(inA.getLong("pid"));
        assertThat(afterRollback.getString("org")).isEmpty();
    }

    @Test
    void commitsAndRollsBack() {
        storage.inOrganization(A, Access.READ_WRITE, s -> s.update(
                "INSERT INTO cgt_rls.notes (org, id, text) VALUES (?, 1, 'kept')", A));
        assertThatThrownBy(() -> storage.inOrganization(A, Access.READ_WRITE, s -> {
            s.update("INSERT INTO cgt_rls.notes (org, id, text) VALUES (?, 2, 'undone')", A);
            throw new IllegalArgumentException("module error");
        })).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> storage.inOrganization(A, Access.READ_WRITE, s -> {
            s.update("INSERT INTO cgt_rls.notes (org, id, text) VALUES (?, 3, 'undone')", A);
            return s.update("INSERT INTO cgt_rls.notes (org, id, text) VALUES (?, 1, 'duplicate')", A);
        })).isInstanceOf(StorageException.Conflict.class);
        assertThat(texts(A)).containsExactly("kept");
    }

    @Test
    void readOnlyAccessRefusesWrites() {
        assertThatThrownBy(() -> storage.inOrganization(A, Access.READ_ONLY, s -> s.update(
                "INSERT INTO cgt_rls.notes (org, id, text) VALUES (?, 1, 'x')", A)))
                .isInstanceOf(StorageException.Failed.class)
                .satisfies(e -> assertThat(((StorageException) e).sqlState()).isEqualTo("25006"));
    }

    @Test
    void sessionIsUsableOnlyInsideTheCallAndOnItsThread() throws Exception {
        AtomicReference<StorageSession> kept = new AtomicReference<>();
        storage.inOrganization(A, Access.READ_ONLY, s -> {
            kept.set(s);
            return null;
        });
        assertThatThrownBy(() -> kept.get().query("SELECT 1")).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("after its transaction");

        ExecutorService other = Executors.newSingleThreadExecutor();
        try {
            storage.inOrganization(A, Access.READ_ONLY, s -> {
                Future<?> use = other.submit(() -> s.query("SELECT 1"));
                assertThatThrownBy(use::get).hasCauseInstanceOf(IllegalStateException.class)
                        .hasMessageContaining("another thread");
                return null;
            });
        } finally {
            other.shutdownNow();
        }
    }

    @Test
    void nestedCallsAndContextChangingSqlAreRefused() {
        assertThatThrownBy(() -> storage.inOrganization(A, Access.READ_ONLY,
                s -> storage.inOrganization(B, Access.READ_ONLY, t -> 1)))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("nested");
        assertThatThrownBy(() -> storage.inOrganization(A, Access.READ_ONLY, s -> s.query(
                "SELECT set_config('classguard.organization_id', '" + ORG_B + "', true)")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> storage.inOrganization(A, Access.READ_ONLY, s -> s.query("SELECT ?", 1.5)))
                .isInstanceOf(IllegalArgumentException.class);
        // The same check for update(): a type that is not allowed never becomes a database failure (decision A).
        assertThatThrownBy(() -> storage.inOrganization(A, Access.READ_WRITE,
                s -> s.update("UPDATE cgt_rls.notes SET text = ? WHERE id = 0", 1.5)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("type not allowed");
    }

    @Test
    void sessionRefusesUseAfterAFailedStatement() {
        assertThatThrownBy(() -> storage.inOrganization(A, Access.READ_ONLY, s -> {
            try {
                s.query("SELECT * FROM cgt_rls.no_such_table");
            } catch (StorageException e) {
                // a module that ignores the failure cannot go on in the broken transaction
            }
            return s.query("SELECT 1");
        })).isInstanceOf(IllegalStateException.class).hasMessageContaining("failed statement");
    }

    @Test
    void transactionTimeLimitEndsALongStatement() {
        try (StorageTestSupport shortLimit = new StorageTestSupport(TestDatabase.shared(), password,
                        PoolSettings.defaults().withMaximumPoolSize(1).withTransactionTimeout(Duration.ofSeconds(1)))) {
            long started = System.nanoTime();
            assertThatThrownBy(() -> shortLimit.storage.inPlatform(Access.READ_ONLY,
                    s -> s.query("SELECT pg_sleep(5)"))).isInstanceOf(StorageException.Timeout.class);
            assertThat(Duration.ofNanos(System.nanoTime() - started)).isLessThan(Duration.ofSeconds(4));
            assertThat(shortLimit.storage.<List<Row>>inPlatform(Access.READ_ONLY, s -> s.query("SELECT 1"))).hasSize(1);
        }
    }

    /** AT-204: all connections busy; the next call fails with Unavailable after the waiting time, no hang. */
    @Test
    void poolExhaustionGivesUnavailableAndRecovers() throws Exception {
        try (StorageTestSupport two = new StorageTestSupport(TestDatabase.shared(), password,
                        PoolSettings.defaults().withMaximumPoolSize(2).withConnectionTimeout(Duration.ofSeconds(1)))) {
            CountDownLatch holding = new CountDownLatch(2);
            CountDownLatch release = new CountDownLatch(1);
            ExecutorService pool = Executors.newFixedThreadPool(2);
            try {
                List<Future<Object>> held = List.of(
                        pool.submit(() -> hold(two.storage, holding, release)),
                        pool.submit(() -> hold(two.storage, holding, release)));
                assertThat(holding.await(10, TimeUnit.SECONDS)).isTrue();
                long started = System.nanoTime();
                assertThatThrownBy(() -> two.storage.inPlatform(Access.READ_ONLY, s -> s.query("SELECT 1")))
                        .isInstanceOf(StorageException.Unavailable.class);
                Duration waited = Duration.ofNanos(System.nanoTime() - started);
                assertThat(waited).isBetween(Duration.ofMillis(900), Duration.ofSeconds(3));
                release.countDown();
                for (Future<Object> f : held) {
                    f.get(10, TimeUnit.SECONDS);
                }
                assertThat(two.storage.<List<Row>>inPlatform(Access.READ_ONLY, s -> s.query("SELECT 1"))).hasSize(1);
            } finally {
                release.countDown();
                pool.shutdownNow();
            }
        }
    }

    private static Object hold(JdbcStorage storage, CountDownLatch holding, CountDownLatch release) {
        return storage.inPlatform(Access.READ_ONLY, s -> {
            s.query("SELECT 1");
            holding.countDown();
            try {
                release.await(20, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return null;
        });
    }

    private static Row sessionState(StorageSession s) {
        return s.queryOne("SELECT pg_backend_pid() AS pid,"
                + " current_setting('classguard.organization_id', true) AS org,"
                + " current_setting('classguard.context', true) AS ctx").orElseThrow();
    }

    private static void insert(OrganizationId org, int id, String text) {
        storage.inOrganization(org, Access.READ_WRITE, s -> s.update(
                "INSERT INTO cgt_rls.notes (org, id, text) VALUES (?, ?, ?)", org, id, text));
    }

    private static List<String> texts(OrganizationId org) {
        return storage.inOrganization(org, Access.READ_ONLY,
                s -> s.query("SELECT text FROM cgt_rls.notes ORDER BY id").stream().map(r -> r.getString("text"))
                        .toList());
    }
}
