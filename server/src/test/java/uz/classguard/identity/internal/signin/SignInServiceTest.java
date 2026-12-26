package uz.classguard.identity.internal.signin;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.CountedKind;
import uz.classguard.audit.api.StoredAuditRecord;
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
import uz.classguard.platform.api.RefusedRequests;
import uz.classguard.platform.api.StorageException;
import uz.classguard.platform.api.StorageSession;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/** Password step of FR-IAM-001, FR-IAM-003, FR-AUD-004/1, /2 in the order of D-132, with the real database. */
class SignInServiceTest {

    private static final String PASSWORD = "long enough password 1";
    private static final FailureKey KEY = new FailureKey(new byte[32]);

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static final PasswordHashing HASHING = new PasswordHashing();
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
        database.admin("classguard", "TRUNCATE app.sign_in_failure, app.platform_audit_window;");
    }

    private record Org(OrganizationId id, String name, UUID user) {
    }

    private static Org organization(String userState) {
        String name = "signin-" + (++counter);
        OrganizationId id = ((CreationResult.Created) TestOrganizations.creation(storage, TestAuditLogs.real())
                .create(new NewOrganization("S", name, "owner@example.org", null),
                        new OperatorActor(UUID.randomUUID(), "Operator", null, "setup"))).organization();
        UUID user = UUID.randomUUID();
        storage.inOrganization(id, Access.READ_WRITE, s -> s.update("INSERT INTO app.user_account (organization_id,"
                + " id, email, name, role, state, password_hash, created_at, disabled_at, revision) VALUES (?, ?,"
                + " 'user@example.org', 'User', 'owner', ?, ?, now(), ?, 1)", id, user, userState, passwordHash,
                "disabled".equals(userState) ? Instant.now() : null));
        return new Org(id, name, user);
    }

    /** Refused sign-ins counted for the telemetry (NFR-OBS-004, D-135). */
    private static final java.util.Map<RefusedRequests.Kind, java.util.concurrent.atomic.AtomicInteger> REFUSED =
            new java.util.concurrent.ConcurrentHashMap<>();
    private static final RefusedRequests COUNTER = kind -> REFUSED
            .computeIfAbsent(kind, k -> new java.util.concurrent.atomic.AtomicInteger()).incrementAndGet();

    private static int refused(RefusedRequests.Kind kind) {
        return REFUSED.computeIfAbsent(kind, k -> new java.util.concurrent.atomic.AtomicInteger()).get();
    }

    private static SignInService service(AuditLog audit, PasswordGate gate, SignInSettings settings, Clock clock) {
        return new SignInService(storage, audit, HASHING, gate, new StorageState(storage, audit, clock), KEY,
                settings, clock, new PasswordOnlyCompletion(audit, clock), COUNTER);
    }

    private static SignInService service() {
        return service(TestAuditLogs.real(), new PasswordGate(4, Duration.ofSeconds(2), 16), SignInSettings.defaults(),
                Clock.systemUTC());
    }

    private static SignInService.Attempt attempt(String name, String email, String password, String address) {
        return new SignInService.Attempt(name, email, password, address, "req-" + UUID.randomUUID());
    }

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    @Test
    void correctPasswordOpensASessionWithItsRecordAndClosesTheAttempt() {
        Org org = organization("active");
        SignInService.Attempt attempt = attempt(org.name().toUpperCase(), "User@Example.org", PASSWORD, "192.0.2.1");
        SignInResult.SignedIn signedIn = (SignInResult.SignedIn) service().signIn(attempt);

        assertThat(signedIn.organization()).isEqualTo(org.id());
        assertThat(signedIn.user()).isEqualTo(org.user());
        assertThat(sql("SELECT token_hash, user_id FROM app.user_session WHERE id = '" + signedIn.session() + "';"))
                .isEqualTo(signedIn.token().hash() + "|" + org.user());
        assertThat(sql("SELECT action, result, request_id, target_id FROM audit.organization_record"
                + " WHERE organization_id = '" + org.id().value() + "' AND action LIKE 'signin.%';"))
                .isEqualTo("signin.succeeded|success|" + attempt.requestId() + "|" + org.user());
        assertThat(sql("SELECT state, request_id FROM app.sign_in_failure;"))
                .isEqualTo("success|" + attempt.requestId());
        assertThat(sql("SELECT count(*) FROM audit.organization_record r WHERE r::text LIKE '%"
                + signedIn.token().reveal() + "%' OR r::text LIKE '%" + signedIn.token().hash() + "%';"))
                .isEqualTo("0");
    }

    /** SECURITY_ARCHITECTURE §2.2: the normal program opens no session without the second factor. */
    @Test
    void theNormalProgramOpensNoSessionAfterTheCorrectPassword() {
        Org org = organization("active");
        SignInService normal = new SignInService(storage, TestAuditLogs.real(), HASHING,
                new PasswordGate(4, Duration.ofSeconds(2), 16),
                new StorageState(storage, TestAuditLogs.real(), Clock.systemUTC()), KEY, SignInSettings.defaults(),
                Clock.systemUTC(), new SignInCompletion.SecondFactorRequired(
                        new SecondFactors(FactorCipher.derivedFrom(new byte[32]), HASHING)));
        SignInService.Attempt attempt = attempt(org.name(), "user@example.org", PASSWORD, "192.0.2.20");
        SignInResult result = normal.signIn(attempt);
        assertThat(result).isInstanceOf(SignInResult.FactorNeeded.class);
        assertThat(((SignInResult.FactorNeeded) result).step()).isEqualTo(SignInResult.FactorNeeded.REGISTER);
        assertThat(((SignInResult.FactorNeeded) result).challenge()).isNotNull();
        // D-181 Q3: the pending second step is stored, by hash only.
        assertThat(sql("SELECT step || ' ' || (token_hash = '" + ((SignInResult.FactorNeeded) result).challenge()
                .hash() + "') FROM app.sign_in_challenge WHERE organization_id = '" + org.id().value() + "';"))
                .isEqualTo("register true");
        assertThat(sql("SELECT count(*) FROM app.user_session WHERE organization_id = '" + org.id().value() + "';"))
                .isEqualTo("0");
        assertThat(sql("SELECT count(*) FROM audit.organization_record WHERE request_id = '" + attempt.requestId()
                + "';")).isEqualTo("0");
        assertThat(sql("SELECT state FROM app.sign_in_failure WHERE request_id = '" + attempt.requestId() + "';"))
                .isEqualTo("success");
    }

    @Test
    void everyRefusalIsTheSameAndRecordsOnlyTheReason() {
        Org active = organization("active");
        Org disabled = organization("disabled");
        record Case(SignInService.Attempt attempt, String log, String reason) {
        }
        java.util.List<Case> cases = java.util.List.of(
                new Case(attempt(active.name(), "user@example.org", "wrong password", "192.0.2.2"), "org", "wrong_password"),
                new Case(attempt(active.name(), "nobody@example.org", PASSWORD, "192.0.2.3"), "org", "unknown_account"),
                new Case(attempt(disabled.name(), "user@example.org", PASSWORD, "192.0.2.4"), "org", "disabled_account"),
                new Case(attempt("no-such-org", "user@example.org", PASSWORD, "192.0.2.5"), "platform", "unknown_organization"),
                new Case(attempt("Typed Secret!", "user@example.org", PASSWORD, "192.0.2.6"), "platform", "wrong_form"));
        SignInService service = service();
        for (Case c : cases) {
            assertThat(service.signIn(c.attempt())).as(c.reason()).isEqualTo(new SignInResult.Refused());
            String table = c.log().equals("org") ? "audit.organization_record" : "audit.platform_record";
            assertThat(sql("SELECT action, details, network_address FROM " + table + " WHERE request_id = '"
                    + c.attempt().requestId() + "';")).as(c.reason())
                    .isEqualTo("signin.failed|{\"reason\": \"" + c.reason() + "\"}|" + c.attempt().networkAddress());
        }
        assertThat(sql("SELECT string_agg(r::text, ' ') FROM audit.platform_record r;"))
                .doesNotContain("Typed Secret").doesNotContain("no-such-org").doesNotContain("user@example.org");
        assertThat(sql("SELECT count(*) FROM app.sign_in_failure WHERE state = 'failure';")).isEqualTo("5");
        assertThat(sql("SELECT count(*) FROM app.user_session WHERE organization_id IN ('" + active.id().value()
                + "', '" + disabled.id().value() + "');")).isEqualTo("0");
    }

    /** D-183: new browser and new network is unusual; the first sign-in and a known network are not. */
    @Test
    void anUnusualSignInIsRecordedAndNoticedWithoutRefusingIt() {
        Org org = organization("active");
        String unusual = "SELECT count(*) FROM audit.organization_record WHERE organization_id = '" + org.id().value()
                + "' AND action = 'access.unusual_sign_in';";
        String notices = "SELECT count(*) FROM app.user_notice WHERE organization_id = '" + org.id().value()
                + "' AND kind = 'unusual_sign_in';";
        assertThat(service().signIn(attempt(org.name(), "user@example.org", PASSWORD, "192.0.2.10")))
                .isInstanceOf(SignInResult.SignedIn.class);
        assertThat(service().signIn(attempt(org.name(), "user@example.org", PASSWORD, "192.0.2.77")))
                .isInstanceOf(SignInResult.SignedIn.class);
        assertThat(sql(unusual)).isEqualTo("0");
        assertThat(service().signIn(attempt(org.name(), "user@example.org", PASSWORD, "198.51.100.5")))
                .isInstanceOf(SignInResult.SignedIn.class);
        assertThat(sql(unusual)).isEqualTo("1");
        // The user is also the only active owner: one notice, with the network and no secret.
        assertThat(sql(notices)).isEqualTo("1");
        assertThat(sql("SELECT details->>'network' FROM app.user_notice WHERE organization_id = '"
                + org.id().value() + "';")).isEqualTo("198.51.100.0/24");
        assertThat(service().signIn(attempt(org.name(), "user@example.org", PASSWORD, "198.51.100.6")))
                .isInstanceOf(SignInResult.SignedIn.class);
        assertThat(sql(unusual)).isEqualTo("1");
        assertThat(sql("SELECT string_agg(network, ',' ORDER BY network) FROM app.user_sign_in_network WHERE"
                + " organization_id = '" + org.id().value() + "';")).isEqualTo("192.0.2.0/24,198.51.100.0/24");
    }

    @Test
    void networksAreIpv4Slash24AndIpv6Slash64() {
        assertThat(UnusualSignIn.network("203.0.113.200")).isEqualTo("203.0.113.0/24");
        assertThat(UnusualSignIn.network("2001:db8:1:2:3:4:5:6")).isEqualTo("2001:db8:1:2::/64");
        assertThat(UnusualSignIn.network("::1")).isEqualTo("0:0:0:0::/64");
        assertThat(UnusualSignIn.network("example.org")).isNull();
        assertThat(UnusualSignIn.network(null)).isNull();
    }

    @Test
    void suspendedOrganizationIsNamedOnlyAfterTheCorrectPassword() {
        Org org = organization("active");
        storage.inOrganization(org.id(), Access.READ_WRITE,
                s -> s.update("UPDATE app.organization SET state = 'suspended'"));
        // D-192: the correct password learns of the suspension, a wrong one gets the neutral refusal.
        assertThat(service().signIn(attempt(org.name(), "user@example.org", PASSWORD, "192.0.2.7")))
                .isEqualTo(new SignInResult.OrganizationSuspended());
        assertThat(service().signIn(attempt(org.name(), "user@example.org", "wrong password", "192.0.2.7")))
                .isEqualTo(new SignInResult.Refused());
        assertThat(sql("SELECT count(*) FROM app.user_session WHERE organization_id = '" + org.id().value() + "';"))
                .isEqualTo("0");
        assertThat(sql("SELECT count(*) FROM audit.organization_record WHERE organization_id = '" + org.id().value()
                + "' AND action = 'signin.failed' AND details->>'reason' = 'suspended_organization';"))
                .isEqualTo("2"); // both attempts keep the true reason in the record, only the answers differ
    }

    /** FR-IAM-003/1 (a), /2, /5: the 5th failure starts a waiting time; then even the correct password is refused. */
    @Test
    void fiveFailuresStartAWaitingTimeAndBlockedAttemptsAreOnlyCounted() {
        Org org = organization("active");
        SignInService service = service();
        for (int i = 0; i < 5; i++) {
            assertThat(service.signIn(attempt(org.name(), "user@example.org", "wrong " + i, "198.51.100.1")))
                    .isEqualTo(new SignInResult.Refused());
        }
        assertThat(sql("SELECT wait_limit FROM app.sign_in_failure WHERE kind = 'wait_start';"))
                .isEqualTo("account_address");
        assertThat(sql("SELECT count(*) FROM audit.organization_record WHERE organization_id = '" + org.id().value()
                + "' AND action = 'signin.wait_started';")).isEqualTo("1");

        assertThat(service.signIn(attempt(org.name(), "user@example.org", PASSWORD, "198.51.100.1")))
                .isEqualTo(new SignInResult.Refused());
        assertThat(sql("SELECT count(*) FROM app.sign_in_failure WHERE kind = 'password';")).as("not counted")
                .isEqualTo("5");
        assertThat(sql("SELECT blocked, (SELECT count(*) FROM app.organization_audit_window_account a"
                + " WHERE a.organization_id = w.organization_id) FROM app.organization_audit_window w"
                + " WHERE organization_id = '" + org.id().value() + "';")).isEqualTo("1|1");
        assertThat(service.signIn(attempt(org.name(), "user@example.org", PASSWORD, "198.51.100.2")))
                .as("another address is not limited by (a)").isInstanceOf(SignInResult.SignedIn.class);
    }

    /** A clock that the test moves (controlled clock of AT-006). */
    private static final class Moving extends Clock {
        private Instant now = Instant.now();

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public java.time.ZoneId getZone() {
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

    private static SignInService service(Clock clock) {
        return service(TestAuditLogs.real(), new PasswordGate(4, Duration.ofSeconds(2), 16), SignInSettings.defaults(),
                clock);
    }

    /** AT-006, FR-IAM-003/1 (a), /2: after the waiting time of 15 minutes the correct password works again. */
    @Test
    void afterTheWaitingTimeTheCorrectPasswordWorksAgain() {
        Org org = organization("active");
        Moving clock = new Moving();
        SignInService service = service(clock);
        for (int i = 0; i < 5; i++) {
            service.signIn(attempt(org.name(), "user@example.org", "wrong " + i, "198.51.100.7"));
        }
        assertThat(service.signIn(attempt(org.name(), "user@example.org", PASSWORD, "198.51.100.7")))
                .as("the sixth attempt, even with the correct password").isEqualTo(new SignInResult.Refused());
        clock.advance(Duration.ofMinutes(14));
        assertThat(service.signIn(attempt(org.name(), "user@example.org", PASSWORD, "198.51.100.7")))
                .isEqualTo(new SignInResult.Refused());
        clock.advance(Duration.ofMinutes(1).plusSeconds(1));
        assertThat(service.signIn(attempt(org.name(), "user@example.org", PASSWORD, "198.51.100.7")))
                .isInstanceOf(SignInResult.SignedIn.class);
    }

    /** FR-IAM-003/1 (b): 50 failures of one address in 15 minutes, over any accounts, stop every account there. */
    @Test
    void fiftyFailuresOfOneAddressStopEveryAccountFromThatAddress() {
        Org org = organization("active");
        SignInService service = service(Clock.systemUTC());
        for (int i = 0; i < 50; i++) {
            assertThat(service.signIn(attempt(org.name(), "invented" + i + "@example.org", "wrong", "192.0.2.77")))
                    .isEqualTo(new SignInResult.Refused());
        }
        assertThat(sql("SELECT wait_limit FROM app.sign_in_failure WHERE kind = 'wait_start';")).isEqualTo("address");
        assertThat(service.signIn(attempt(org.name(), "user@example.org", PASSWORD, "192.0.2.77")))
                .as("a real account with the correct password").isEqualTo(new SignInResult.Refused());
        assertThat(service.signIn(attempt(org.name(), "user@example.org", PASSWORD, "192.0.2.78")))
                .isInstanceOf(SignInResult.SignedIn.class);
    }

    /** FR-IAM-003/1 (c): 50 password failures of one account in one hour, over all addresses, stop the account. */
    @Test
    void fiftyFailuresOfOneAccountOverAllAddressesStopTheAccount() {
        Org org = organization("active");
        SignInService service = service(Clock.systemUTC());
        for (int i = 0; i < 50; i++) {
            assertThat(service.signIn(attempt(org.name(), "user@example.org", "wrong", "10.20." + (i / 4) + "."
                    + i))).isEqualTo(new SignInResult.Refused());
        }
        assertThat(sql("SELECT wait_limit FROM app.sign_in_failure WHERE kind = 'wait_start';")).isEqualTo("account");
        assertThat(service.signIn(attempt(org.name(), "user@example.org", PASSWORD, "10.99.0.1")))
                .as("a new address with the correct password").isEqualTo(new SignInResult.Refused());
    }

    /** AT-006: of 50 parallel wrong attempts for one account from one address, at most 5 are calculated. */
    @org.junit.jupiter.api.RepeatedTest(10)
    void ofFiftyParallelAttemptsAtMostFiveAreCalculated() throws Exception {
        Org org = organization("active");
        SignInService service = service(TestAuditLogs.real(), new PasswordGate(4, Duration.ofSeconds(10), 64),
                SignInSettings.defaults(), Clock.systemUTC());
        ExecutorService pool = Executors.newFixedThreadPool(50);
        CountDownLatch start = new CountDownLatch(1);
        try {
            java.util.List<java.util.concurrent.Future<SignInResult>> results = new java.util.ArrayList<>();
            for (int i = 0; i < 50; i++) {
                results.add(pool.submit(() -> {
                    start.await();
                    return service.signIn(attempt(org.name(), "user@example.org", "wrong", "198.51.100.50"));
                }));
            }
            start.countDown();
            for (var result : results) {
                assertThat(result.get(60, TimeUnit.SECONDS)).isEqualTo(new SignInResult.Refused());
            }
        } finally {
            pool.shutdown();
        }
        assertThat(Integer.parseInt(sql("SELECT count(*) FROM app.sign_in_failure WHERE kind = 'password';")))
                .as("password calculations (one pending row each)").isLessThanOrEqualTo(5);
    }

    /** FR-AUD-004/1, /2: above the limit of single records, failures are counted in the window. */
    @Test
    void failuresAboveTheRecordLimitAreCounted() {
        Org org = organization("active");
        SignInSettings few = new SignInSettings(100, 100, 100, Duration.ofMinutes(15), Duration.ofHours(1),
                Duration.ofMinutes(15), 2, 2000, Duration.ZERO, 1);
        SignInService service = service(TestAuditLogs.real(), new PasswordGate(4, Duration.ofSeconds(2), 16), few,
                Clock.systemUTC());
        long before = Long.parseLong(sql("SELECT count(*) FROM audit.organization_record WHERE organization_id = '"
                + org.id().value() + "' AND action = 'signin.failed';"));
        for (int i = 0; i < 4; i++) {
            service.signIn(attempt(org.name(), "user@example.org", "wrong", "203.0.113." + (10 + i)));
        }
        assertThat(sql("SELECT count(*) FROM audit.organization_record WHERE organization_id = '" + org.id().value()
                + "' AND action = 'signin.failed';")).isEqualTo(String.valueOf(before + 2));
        assertThat(sql("SELECT over_limit FROM app.organization_audit_window WHERE organization_id = '"
                + org.id().value() + "';")).isEqualTo("2");
    }

    /** D-52, D-63: overload comes first; such a request is not an attempt and leaves nothing. */
    @Test
    void overloadGivesThe503BeforeAnyCheckAndLeavesNoAttempt() throws Exception {
        Org org = organization("active");
        PasswordGate gate = new PasswordGate(1, Duration.ofMillis(50), 0);
        CountDownLatch busy = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            pool.submit(() -> gate.run(() -> {
                busy.countDown();
                try {
                    release.await(10, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return 0;
            }));
            assertThat(busy.await(5, TimeUnit.SECONDS)).isTrue();
            SignInService service = service(TestAuditLogs.real(), gate, SignInSettings.defaults(), Clock.systemUTC());
            int overloaded = refused(RefusedRequests.Kind.OVERLOADED);
            assertThat(service.signIn(attempt(org.name(), "user@example.org", PASSWORD, "192.0.2.9")))
                    .isEqualTo(new SignInResult.Unavailable());
            assertThat(gate.overloaded()).isTrue();
            assertThat(service.signIn(attempt("no-such-org", "x@example.org", "x", "192.0.2.9")))
                    .as("overload first, for everybody").isEqualTo(new SignInResult.Unavailable());
            assertThat(sql("SELECT count(*) FROM app.sign_in_failure;")).isEqualTo("0");
            assertThat(refused(RefusedRequests.Kind.OVERLOADED)).as("NFR-OBS-004: counted, not stored per request")
                    .isEqualTo(overloaded + 2);
        } finally {
            release.countDown();
            pool.shutdown();
        }
    }

    /** FR-IAM-001/8, D-132: a failure in T2 gives the 503, no session; the pending row still counts. */
    @Test
    void aFailureInTheClosingTransactionGivesThe503AndStartsTheStorageState() {
        Org org = organization("active");
        AuditLog real = TestAuditLogs.real();
        AuditLog failing = new AuditLog() {
            @Override
            public void startOrganizationChain(StorageSession session) {
                real.startOrganizationChain(session);
            }

            @Override
            public StoredAuditRecord recordInOrganization(StorageSession session, AuditRecord record) {
                throw new StorageException.StorageFull("53100");
            }

            @Override
            public StoredAuditRecord recordInPlatform(StorageSession session, AuditRecord record) {
                return real.recordInPlatform(session, record);
            }

            @Override
            public java.util.Optional<StoredAuditRecord> recordFailureWithinLimit(StorageSession session,
                    AuditRecord record, int perHour, int perDay) {
                throw new StorageException.StorageFull("53100");
            }

            @Override
            public void count(StorageSession session, CountedKind kind, UUID existingAccount) {
                throw new StorageException.StorageFull("53100");
            }
        };
        StorageState state = new StorageState(storage, failing, Clock.systemUTC());
        SignInService service = new SignInService(storage, failing, HASHING,
                new PasswordGate(4, Duration.ofSeconds(2), 16), state, KEY, SignInSettings.defaults(),
                Clock.systemUTC(), new PasswordOnlyCompletion(failing, Clock.systemUTC()), COUNTER);
        int storageRefusals = refused(RefusedRequests.Kind.STORAGE);

        assertThat(service.signIn(attempt(org.name(), "user@example.org", PASSWORD, "192.0.2.10")))
                .isEqualTo(new SignInResult.Unavailable());
        assertThat(sql("SELECT count(*) FROM app.user_session WHERE organization_id = '" + org.id().value() + "';"))
                .isEqualTo("0");
        assertThat(sql("SELECT state FROM app.sign_in_failure;")).isEqualTo("pending");
        assertThat(state.active()).isTrue();
        assertThat(service.signIn(attempt(org.name(), "user@example.org", "wrong", "192.0.2.10")))
                .as("a correct and a wrong password get the same 503").isEqualTo(new SignInResult.Unavailable());
        assertThat(sql("SELECT count(*) FROM app.sign_in_failure;")).as("before any check").isEqualTo("1");
        assertThat(refused(RefusedRequests.Kind.STORAGE)).as("NFR-OBS-004").isEqualTo(storageRefusals + 2);
        assertThat(sql("SELECT count(*) FROM audit.platform_record WHERE action = 'storage.state_started';"))
                .isNotEqualTo("0");
        assertThat(state.tryEnd()).isTrue();
        assertThat(sql("SELECT count(*) FROM audit.platform_record WHERE action = 'storage.state_ended';"))
                .isNotEqualTo("0");
    }

    /** FR-AUD-004/11: without the part of the present month, sign-in gets the 503 (level Z). */
    @Test
    void aMissingPresentPartGivesThe503() {
        Clock future = Clock.fixed(Instant.parse("2099-06-15T00:00:00Z"), ZoneOffset.UTC);
        StorageState state = new StorageState(storage, TestAuditLogs.real(), future);
        assertThat(state.refusesSignIn()).isTrue();
        assertThat(state.tryEnd()).isFalse();
        assertThat(new StorageState(storage, TestAuditLogs.real(), Clock.systemUTC()).refusesSignIn()).isFalse();
    }
}
