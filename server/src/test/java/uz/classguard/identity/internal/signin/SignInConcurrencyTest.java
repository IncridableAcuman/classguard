package uz.classguard.identity.internal.signin;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import uz.classguard.audit.internal.TestAuditLogs;
import uz.classguard.identity.internal.password.PasswordGate;
import uz.classguard.identity.internal.password.PasswordHashing;
import uz.classguard.organization.api.CreationResult;
import uz.classguard.organization.api.NewOrganization;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.organization.internal.TestOrganizations;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Storage;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/**
 * FR-AUD-004/7, FR-IAM-003/1, /2, /5, AT-006 with the real PostgreSQL 18.7 and READ COMMITTED: the decision of T1
 * (D-132) under the lock of {@code app.sign_in_serial}. Covers the race found on 2026-12-25 (a waiting time
 * committed between two reads of T1 let a sixth attempt be calculated): the decision is now one statement. The
 * states of the table are set exactly; other transactions hold the lock or commit while an attempt waits.
 */
class SignInConcurrencyTest {

    private static final String PASSWORD = "long enough password 1";
    private static final String EMAIL = "user@example.org";
    private static final FailureKey KEY = new FailureKey(new byte[32]);
    private static final PasswordHashing HASHING = new PasswordHashing();

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static String passwordHash;
    private static int counter;

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        passwordHash = HASHING.hash(PASSWORD);
    }

    @AfterAll
    static void stop() {
        testStorage.close();
        database.close();
        material.close();
    }

    @BeforeEach
    void empty() {
        sql("TRUNCATE app.sign_in_failure, app.platform_audit_window;");
    }

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    private static String organization() {
        String name = "race-" + (++counter);
        OrganizationId id = ((CreationResult.Created) TestOrganizations.creation(storage, TestAuditLogs.real())
                .create(new NewOrganization("R", name, "owner@example.org", null),
                        new OperatorActor(UUID.randomUUID(), "Operator", null, "setup"))).organization();
        for (int i = 0; i < 3; i++) {
            String email = i == 0 ? EMAIL : "user" + i + "@example.org";
            storage.inOrganization(id, Access.READ_WRITE, s -> s.update("INSERT INTO app.user_account"
                    + " (organization_id, id, email, name, role, state, password_hash, created_at, revision)"
                    + " VALUES (?, ?, ?, 'User', 'owner', 'active', ?, now(), 1)", id, UUID.randomUUID(), email,
                    passwordHash));
        }
        return name;
    }

    private static SignInService service(int queue) {
        Clock clock = Clock.systemUTC();
        return new SignInService(storage, TestAuditLogs.real(), HASHING,
                new PasswordGate(4, Duration.ofSeconds(20), queue), new StorageState(storage, TestAuditLogs.real(),
                        clock), KEY, SignInSettings.defaults(), clock,
                new PasswordOnlyCompletion(TestAuditLogs.real(), clock));
    }

    private static SignInResult signIn(SignInService service, String name, String email, String password,
            String address) {
        return service.signIn(new SignInService.Attempt(name, email, password, address, "req-" + UUID.randomUUID()));
    }

    private static String key(String name, String email) {
        return KEY.accountHash(name, email);
    }

    /** Adds rows of the counting table directly: {@code count} rows of {@code kind}, {@code ago} in the past. */
    private static void rows(String key, String address, int count, String state, String ago) {
        sql("INSERT INTO app.sign_in_failure (id, key_hash, network, occurred_at, kind, state) SELECT"
                + " gen_random_uuid(), '" + key + "', '" + FailureKey.network(address) + "', now() - interval '" + ago
                + "', 'password', '" + state + "' FROM generate_series(1, " + count + ");");
    }

    private static void waitStart(String key, String address, String limit, String ago) {
        sql("INSERT INTO app.sign_in_failure (id, key_hash, network, occurred_at, kind, wait_limit, state) VALUES"
                + " (gen_random_uuid(), '" + key + "', '" + FailureKey.network(address) + "', now() - interval '" + ago
                + "', 'wait_start', '" + limit + "', 'failure');");
    }

    private static int calculations(String key) {
        return Integer.parseInt(sql("SELECT count(*) FROM app.sign_in_failure WHERE kind = 'password' AND key_hash = '"
                + key + "';"));
    }

    // ----- exact states: no limit passed, no wrong block

    @Test
    void fourEarlierFailuresStillLetTheCorrectPasswordIn() {
        String name = organization();
        rows(key(name, EMAIL), "198.51.100.1", 4, "failure", "1 minute");
        assertThat(signIn(service(16), name, EMAIL, PASSWORD, "198.51.100.1"))
                .isInstanceOf(SignInResult.SignedIn.class);
    }

    /** The state between T1 and T2 of the fifth attempt: five rows, no waiting time yet. */
    @Test
    void fivePendingAttemptsWithoutAWaitingTimeBlockBeforeAnyCalculation() {
        String name = organization();
        rows(key(name, EMAIL), "198.51.100.2", 5, "pending", "1 second");
        assertThat(signIn(service(16), name, EMAIL, PASSWORD, "198.51.100.2")).isEqualTo(new SignInResult.Refused());
        assertThat(calculations(key(name, EMAIL))).as("no sixth row").isEqualTo(5);
    }

    /** A waiting time whose counts are already before its start (counting starts again after its end). */
    @Test
    void aRunningWaitingTimeAloneBlocks() {
        String name = organization();
        waitStart(key(name, EMAIL), "198.51.100.3", "account_address", "1 minute");
        assertThat(signIn(service(16), name, EMAIL, PASSWORD, "198.51.100.3")).isEqualTo(new SignInResult.Refused());
        assertThat(calculations(key(name, EMAIL))).isZero();
    }

    /** FR-IAM-003/5: failures before the end of a waiting time do not count again after it. */
    @Test
    void failuresBeforeTheEndOfAWaitingTimeDoNotBlockAfterIt() {
        String name = organization();
        String key = key(name, EMAIL);
        for (int i = 0; i < 50; i++) {
            rows(key, "10.1." + i + ".1", 1, "failure", (25 + i % 5) + " minutes");
        }
        waitStart(key, "10.1.0.1", "account", "20 minutes");
        assertThat(signIn(service(16), name, EMAIL, PASSWORD, "10.9.9.9")).isInstanceOf(SignInResult.SignedIn.class);
    }

    // ----- same account, other networks; other accounts, same network

    @Test
    void limitAIsPerNetworkAndLimitCSpansAllNetworks() {
        String name = organization();
        String key = key(name, EMAIL);
        rows(key, "198.51.100.10", 5, "failure", "1 minute");
        assertThat(signIn(service(16), name, EMAIL, PASSWORD, "198.51.100.11"))
                .as("(a) holds only for its network").isInstanceOf(SignInResult.SignedIn.class);

        sql("TRUNCATE app.sign_in_failure;");
        for (int i = 0; i < 49; i++) {
            rows(key, "10.2." + i + ".1", 1, "failure", "10 minutes");
        }
        assertThat(signIn(service(16), name, EMAIL, PASSWORD, "10.3.0.1")).as("49: below (c)")
                .isInstanceOf(SignInResult.SignedIn.class);
        rows(key, "10.2.99.1", 1, "failure", "10 minutes");
        assertThat(signIn(service(16), name, EMAIL, PASSWORD, "10.3.0.2")).as("50: (c) over all networks")
                .isEqualTo(new SignInResult.Refused());
    }

    @Test
    void limitBSpansAllAccountsOfOneNetwork() {
        String name = organization();
        for (int i = 0; i < 49; i++) {
            rows(key(name, "invented" + i + "@example.org"), "192.0.2.50", 1, "failure", "1 minute");
        }
        assertThat(signIn(service(16), name, EMAIL, PASSWORD, "192.0.2.50")).as("49: below (b)")
                .isInstanceOf(SignInResult.SignedIn.class);
        sql("TRUNCATE app.sign_in_failure;");
        for (int i = 0; i < 50; i++) {
            rows(key(name, "invented" + i + "@example.org"), "192.0.2.51", 1, "failure", "1 minute");
        }
        assertThat(signIn(service(16), name, "user1@example.org", PASSWORD, "192.0.2.51"))
                .as("50: (b) for every account of the network").isEqualTo(new SignInResult.Refused());
        assertThat(signIn(service(16), name, "user1@example.org", PASSWORD, "192.0.2.52"))
                .isInstanceOf(SignInResult.SignedIn.class);
    }

    // ----- transactions that hold the lock or commit while an attempt waits

    /**
     * Another T1 holds the lock and adds the fifth row; the attempt waits for the lock, then sees the committed row
     * (READ COMMITTED, new snapshot per statement) and is blocked without a calculation.
     */
    @Test
    void anAttemptWaitsForTheLockAndSeesTheRowCommittedMeanwhile() throws Exception {
        String name = organization();
        String key = key(name, EMAIL);
        String network = FailureKey.network("198.51.100.20");
        rows(key, "198.51.100.20", 4, "failure", "1 minute");
        assertThat(blockedWhileAnotherTransactionHoldsTheLock(name, "198.51.100.20", () -> storage
                .inPlatform(Access.READ_WRITE, s -> s.update("INSERT INTO app.sign_in_failure (id, key_hash,"
                        + " network, occurred_at, kind, state) VALUES (gen_random_uuid(), ?, ?, now(), 'password',"
                        + " 'pending')", key, network)))).isEqualTo(new SignInResult.Refused());
        assertThat(calculations(key)).as("4 + the row of the other transaction, no sixth").isEqualTo(5);
    }

    /**
     * The race of 2026-12-25: a T2 commits the waiting time while the attempt waits. The counts before that waiting
     * time no longer count (they lie before its end), so only the waiting time can block; it must be seen.
     */
    @Test
    void aWaitingTimeCommittedWhileTheAttemptWaitsIsSeen() throws Exception {
        String name = organization();
        String key = key(name, EMAIL);
        rows(key, "198.51.100.21", 5, "failure", "1 minute");
        assertThat(blockedWhileAnotherTransactionHoldsTheLock(name, "198.51.100.21", () -> {
            waitStart(key, "198.51.100.21", "account_address", "0 seconds");
            return 0;
        })).isEqualTo(new SignInResult.Refused());
        assertThat(calculations(key)).isEqualTo(5);
    }

    /**
     * Holds the lock of T1 in another transaction, starts the attempt, checks that it waits, runs {@code meanwhile}
     * (committed in its own transaction before the lock is freed), frees the lock and returns the attempt's result.
     */
    private static SignInResult blockedWhileAnotherTransactionHoldsTheLock(String name, String address,
            java.util.concurrent.Callable<Integer> meanwhile) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        try {
            Future<?> holder = pool.submit(() -> storage.inPlatform(Access.READ_WRITE, s -> {
                s.queryOne("SELECT singleton FROM app.sign_in_serial FOR UPDATE").orElseThrow();
                locked.countDown();
                try {
                    assertThat(release.await(8, TimeUnit.SECONDS)).isTrue();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return null;
            }));
            assertThat(locked.await(5, TimeUnit.SECONDS)).isTrue();
            Future<SignInResult> attempt = pool.submit(() -> signIn(service(16), name, EMAIL, PASSWORD, address));
            Thread.sleep(500);
            assertThat(attempt.isDone()).as("the attempt waits for the lock").isFalse();
            meanwhile.call();
            release.countDown();
            holder.get(10, TimeUnit.SECONDS);
            return attempt.get(10, TimeUnit.SECONDS);
        } finally {
            release.countDown();
            pool.shutdown();
        }
    }

    /**
     * Regression of the race of 2026-12-25, step by step in one READ COMMITTED transaction: the former decision
     * read the waiting time and the limits in two statements. A waiting time committed by another connection
     * between them is missed by the first read and makes the second read count from its end (0): the attempt would
     * be calculated although its limit was reached. The decision of one statement blocks in the same state.
     */
    @Test
    void theFormerTwoReadDecisionMissedAWaitingTimeCommittedBetweenItsReads() {
        String name = organization();
        String key = key(name, EMAIL);
        String network = FailureKey.network("198.51.100.30");
        rows(key, "198.51.100.30", 5, "failure", "1 minute");
        SignInService service = service(16);
        storage.inPlatform(Access.READ_WRITE, s -> {
            // At the start the limit is reached and no waiting time exists.
            assertThat(service.reachedLimit(s, key, network)).isPresent();
            assertThat(service.waitingTimeRuns(s, key, network)).as("former first read").isFalse();
            waitStart(key, "198.51.100.30", "account_address", "0 seconds"); // commits in another connection
            assertThat(service.reachedLimit(s, key, network)).as("former second read: the race").isEmpty();
            assertThat(service.blockedInOneRead(s, key, network)).as("one statement").isTrue();
            return null;
        });
    }

    // ----- many parallel attempts over accounts and networks

    /** 3 accounts x 2 networks x 30 parallel wrong attempts: no pair is calculated more than 5 times. */
    @RepeatedTest(5)
    void parallelAttemptsOverAccountsAndNetworksNeverPassALimit() throws Exception {
        String name = organization();
        List<String> emails = List.of(EMAIL, "user1@example.org", "user2@example.org");
        List<String> addresses = List.of("203.0.113.70", "203.0.113.71");
        SignInService service = service(256);
        ExecutorService pool = Executors.newFixedThreadPool(64);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<SignInResult>> results = new ArrayList<>();
        try {
            for (int i = 0; i < 30; i++) {
                for (String email : emails) {
                    for (String address : addresses) {
                        results.add(pool.submit(() -> {
                            start.await();
                            return signIn(service, name, email, "wrong", address);
                        }));
                    }
                }
            }
            start.countDown();
            for (Future<SignInResult> result : results) {
                assertThat(result.get(120, TimeUnit.SECONDS)).isEqualTo(new SignInResult.Refused());
            }
        } finally {
            pool.shutdown();
        }
        assertThat(sql("SELECT coalesce(max(n), 0) FROM (SELECT count(*) AS n FROM app.sign_in_failure"
                + " WHERE kind = 'password' GROUP BY key_hash, network) pairs;")).isEqualTo("5");
        assertThat(sql("SELECT count(*) FROM app.sign_in_failure WHERE kind = 'password';")).isEqualTo("30");
        for (String email : emails) {
            for (String address : addresses) {
                assertThat(signIn(service, name, email, PASSWORD, address)).as(email + " " + address)
                        .isEqualTo(new SignInResult.Refused());
            }
        }
    }
}
