package uz.classguard.identity.internal.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.CountedKind;
import uz.classguard.audit.api.StoredAuditRecord;
import uz.classguard.audit.internal.TestAuditLogs;
import uz.classguard.identity.internal.signin.SessionToken;
import uz.classguard.organization.api.CreationResult;
import uz.classguard.organization.api.NewOrganization;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.organization.internal.TestOrganizations;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageException;
import uz.classguard.platform.api.StorageSession;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/** Sessions of users with the real database and a controlled clock (FR-IAM-004, AT-007 service part). */
class ConsoleSessionsTest {

    private static final String HASH = "$argon2id$v=19$m=19456,t=2,p=1$c2FsdHNhbHQ$aGFzaGhhc2hoYXNoaGFzaA";

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static int counter;

    /** A clock that tests move forward. */
    private static final class TestClock extends Clock {
        private Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);

        void advance(Duration duration) {
            now = now.plus(duration);
        }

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

    private record Session(OrganizationId organization, UUID user, UUID id, String value) {
    }

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
    }

    @AfterAll
    static void stop() {
        testStorage.close();
        database.close();
        material.close();
    }

    private static ConsoleSessions sessions(AuditLog audit, Clock clock) {
        return new ConsoleSessions(storage, audit, TestOrganizations.directory(), clock);
    }

    private static OrganizationId organization() {
        return ((CreationResult.Created) TestOrganizations.creation(storage, TestAuditLogs.real())
                .create(new NewOrganization("Sessions", "sessions-" + (++counter), "owner@example.org", null),
                        new OperatorActor(UUID.randomUUID(), "Operator", null, "setup"))).organization();
    }

    private static UUID user(OrganizationId organization, String role) {
        UUID user = UUID.randomUUID();
        storage.inOrganization(organization, Access.READ_WRITE, s -> s.update("INSERT INTO app.user_account"
                + " (organization_id, id, email, name, role, state, password_hash, created_at, revision)"
                + " VALUES (?, ?, ?, 'User', ?, 'active', ?, now(), 1)", organization, user,
                "u" + user.toString().substring(0, 8) + "@example.org", role, HASH));
        return user;
    }

    /** A session that started at the clock's time, as the completion of a sign-in stores it. */
    private static Session open(OrganizationId organization, UUID user, Clock clock) {
        String value = random();
        UUID id = UUID.randomUUID();
        Instant now = clock.instant();
        storage.inOrganization(organization, Access.READ_WRITE, s -> s.update("INSERT INTO app.user_session"
                + " (organization_id, id, user_id, token_hash, started_at, last_activity_at) VALUES (?, ?, ?, ?, ?, ?)",
                organization, id, user, SessionToken.of(value).hash(), now, now));
        return new Session(organization, user, id, value);
    }

    private static Session open(Clock clock) {
        OrganizationId organization = organization();
        return open(organization, user(organization, "owner"), clock);
    }

    private static String random() {
        byte[] bytes = new byte[32];
        new java.security.SecureRandom().nextBytes(bytes);
        return java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    private static String ended(Session session) {
        return sql("SELECT coalesce(end_reason, 'open') FROM app.user_session WHERE id = '" + session.id() + "';");
    }

    @Test
    void anOpenSessionGivesThePrincipalWithPermissionsAndRecordsTheActivity() {
        TestClock clock = new TestClock();
        OrganizationId organization = organization();
        Session session = open(organization, user(organization, "read_only"), clock);
        clock.advance(Duration.ofMinutes(10));

        ConsolePrincipal principal = sessions(TestAuditLogs.real(), clock).authenticateUser(session.value())
                .orElseThrow();

        assertThat(principal.organization()).isEqualTo(organization);
        assertThat(principal.actor()).isEqualTo(session.user());
        assertThat(principal.session()).isEqualTo(session.id());
        assertThat(principal.permissions()).containsExactlyInAnyOrder("device.read", "policy.read");
        assertThat(principal.endsAt()).isEqualTo(clock.instant().plus(ConsoleSessions.IDLE));
        assertThat(sql("SELECT last_activity_at = started_at + interval '10 minutes' FROM app.user_session"
                + " WHERE id = '" + session.id() + "';")).isEqualTo("t");
    }

    @Test
    void unknownAndMalformedValuesGiveNothing() {
        ConsoleSessions sessions = sessions(TestAuditLogs.real(), new TestClock());
        assertThat(sessions.authenticateUser(random())).isEmpty();
        assertThat(sessions.authenticateUser("short")).isEmpty();
        assertThat(sessions.authenticateUser("' OR 1=1 --")).isEmpty();
        assertThat(sessions.authenticateUser(null)).isEmpty();
    }

    /** FR-IAM-004/2: 30 minutes without activity end the session; activity keeps it open. */
    @Test
    void thirtyMinutesWithoutActivityEndTheSession() {
        TestClock clock = new TestClock();
        Session session = open(clock);
        ConsoleSessions sessions = sessions(TestAuditLogs.real(), clock);
        clock.advance(Duration.ofMinutes(29));
        assertThat(sessions.authenticateUser(session.value())).isPresent();
        clock.advance(Duration.ofMinutes(29));
        assertThat(sessions.authenticateUser(session.value())).isPresent();
        clock.advance(Duration.ofMinutes(30));
        assertThat(sessions.authenticateUser(session.value())).isEmpty();
        assertThat(ended(session)).isEqualTo("inactive");
        clock.advance(Duration.ofSeconds(-60));
        assertThat(sessions.authenticateUser(session.value())).isEmpty();
    }

    /** FR-IAM-004/2: 12 hours end the session even with constant activity; the end comes no later. */
    @Test
    void twelveHoursEndTheSessionInAnyCase() {
        TestClock clock = new TestClock();
        Session session = open(clock);
        ConsoleSessions sessions = sessions(TestAuditLogs.real(), clock);
        Instant limit = clock.instant().plus(ConsoleSessions.LIMIT);
        for (int i = 0; i < 47; i++) {
            clock.advance(Duration.ofMinutes(15));
            assertThat(sessions.authenticateUser(session.value())).isPresent();
        }
        clock.advance(Duration.ofMinutes(10));
        assertThat(sessions.authenticateUser(session.value()).orElseThrow().endsAt()).isEqualTo(limit);
        clock.advance(Duration.ofMinutes(5));
        assertThat(sessions.authenticateUser(session.value())).isEmpty();
        assertThat(ended(session)).isEqualTo("time_limit");
    }

    /** FR-IAM-004/5: the time limits need no storage. */
    @Test
    void theTimeLimitHoldsWhenTheEndCannotBeStored() {
        TestClock clock = new TestClock();
        Session session = open(clock);
        clock.advance(Duration.ofMinutes(31));
        Storage endFails = new Storage() {
            @Override
            public <T> T inOrganization(OrganizationId organization, Access access,
                    uz.classguard.platform.api.Work<T> work) {
                throw new StorageException.StorageFull("53100");
            }

            @Override
            public <T> T inPlatform(Access access, uz.classguard.platform.api.Work<T> work) {
                return storage.inPlatform(access, work);
            }
        };
        ConsoleSessions sessions = new ConsoleSessions(endFails, TestAuditLogs.real(), TestOrganizations.directory(), clock);
        assertThat(sessions.authenticateUser(session.value())).isEmpty();
        assertThat(ended(session)).isEqualTo("open");
    }

    @Test
    void aDisabledAccountOrSuspendedOrganizationEndsTheSession() {
        TestClock clock = new TestClock();
        Session disabled = open(clock);
        sql("UPDATE app.user_account SET state = 'disabled', disabled_at = now() WHERE id = '" + disabled.user()
                + "';");
        Session suspended = open(clock);
        sql("UPDATE app.organization SET state = 'suspended' WHERE id = '" + suspended.organization().value()
                + "';");
        ConsoleSessions sessions = sessions(TestAuditLogs.real(), clock);
        assertThat(sessions.authenticateUser(disabled.value())).isEmpty();
        assertThat(sessions.authenticateUser(suspended.value())).isEmpty();
        assertThat(ended(disabled)).isEqualTo("account_inactive");
        assertThat(ended(suspended)).isEqualTo("account_inactive");
    }

    /** FR-IAM-004/1, FR-AUD-004/4, /9: end and record together; a second sign-out changes nothing. */
    @Test
    void signOutEndsTheSessionWithOneRecord() {
        TestClock clock = new TestClock();
        Session session = open(clock);
        ConsoleSessions sessions = sessions(TestAuditLogs.real(), clock);
        ConsolePrincipal principal = sessions.authenticateUser(session.value()).orElseThrow();

        sessions.signOut(principal, "req-out", "192.0.2.7");
        sessions.signOut(principal, "req-out-2", "192.0.2.7");

        assertThat(ended(session)).isEqualTo("sign_out");
        assertThat(sessions.authenticateUser(session.value())).isEmpty();
        assertThat(sql("SELECT action, result, request_id, actor_id, target_id, network_address FROM"
                + " audit.organization_record WHERE organization_id = '" + session.organization().value()
                + "' AND action = 'signout.completed';")).isEqualTo("signout.completed|success|req-out|"
                + session.user() + "|" + session.user() + "|192.0.2.7");
        assertThat(sql("SELECT count(*) FROM audit.organization_record r WHERE r::text LIKE '%" + session.value()
                + "%' OR r::text LIKE '%" + SessionToken.of(session.value()).hash() + "%';")).isEqualTo("0");
    }

    /** FR-AUD-004/12 level Z: a sign-out whose record cannot be stored is refused and changes nothing. */
    @Test
    void aSignOutWhoseRecordCannotBeStoredChangesNothing() {
        TestClock clock = new TestClock();
        Session session = open(clock);
        AuditLog real = TestAuditLogs.real();
        AuditLog failing = new AuditLog() {
            @Override
            public void startOrganizationChain(StorageSession s) {
                real.startOrganizationChain(s);
            }

            @Override
            public StoredAuditRecord recordInOrganization(StorageSession s, AuditRecord record) {
                throw new StorageException.StorageFull("53100");
            }

            @Override
            public StoredAuditRecord recordInPlatform(StorageSession s, AuditRecord record) {
                throw new StorageException.StorageFull("53100");
            }

            @Override
            public Optional<StoredAuditRecord> recordFailureWithinLimit(StorageSession s, AuditRecord record,
                    int perHour, int perDay) {
                throw new StorageException.StorageFull("53100");
            }

            @Override
            public void count(StorageSession s, CountedKind kind, UUID existingAccount) {
                throw new StorageException.StorageFull("53100");
            }
        };
        ConsoleSessions sessions = sessions(failing, clock);
        ConsolePrincipal principal = sessions.authenticateUser(session.value()).orElseThrow();
        assertThatThrownBy(() -> sessions.signOut(principal, "req-z", null))
                .isInstanceOf(StorageException.class);
        assertThat(ended(session)).isEqualTo("open");
        assertThat(sessions.authenticateUser(session.value())).isPresent();
    }

    /** FR-IAM-004/4: a complete sign-in ends the earlier session of the browser, also of another organization. */
    @Test
    void endEarlierEndsOnlyTheSessionOfThisBrowser() {
        TestClock clock = new TestClock();
        Session earlier = open(clock);
        Session otherBrowser = open(earlier.organization(), earlier.user(), clock);
        ConsoleSessions sessions = sessions(TestAuditLogs.real(), clock);
        sessions.endEarlier(earlier.value());
        sessions.endEarlier(random());
        assertThat(ended(earlier)).isEqualTo("new_sign_in");
        assertThat(ended(otherBrowser)).isEqualTo("open");
        sessions.endUser(otherBrowser.value(), "two_sessions");
        assertThat(ended(otherBrowser)).isEqualTo("two_sessions");
    }

    private record OperatorSession(UUID operator, UUID id, String value) {
    }

    private static OperatorSession openOperator(Clock clock) {
        UUID operator = UUID.randomUUID();
        sql("INSERT INTO app.operator_account (id, email, name, state, password_hash, created_at, completed_at,"
                + " revision) VALUES ('" + operator + "', 'op" + operator.toString().substring(0, 8)
                + "@example.org', 'Operator', 'active', '" + HASH + "', now(), now(), 1);");
        String value = random();
        UUID id = UUID.randomUUID();
        Instant now = clock.instant();
        storage.inPlatform(Access.READ_WRITE, s -> s.update("INSERT INTO app.operator_session (id, operator_id,"
                + " token_hash, started_at, last_activity_at) VALUES (?, ?, ?, ?, ?)", id, operator,
                SessionToken.of(value).hash(), now, now));
        return new OperatorSession(operator, id, value);
    }

    private static String ended(OperatorSession session) {
        return sql("SELECT coalesce(end_reason, 'open') FROM app.operator_session WHERE id = '" + session.id()
                + "';");
    }

    @Test
    void anOperatorSessionHasNoOrganizationAndTheOperatorPermissions() {
        TestClock clock = new TestClock();
        OperatorSession session = openOperator(clock);
        ConsoleSessions sessions = sessions(TestAuditLogs.real(), clock);
        ConsolePrincipal principal = sessions.authenticateOperator(session.value()).orElseThrow();
        assertThat(principal.organization()).isNull();
        assertThat(principal.actor()).isEqualTo(session.operator());
        assertThat(principal.permissions()).containsExactlyInAnyOrder("org.manage", "service.view",
                "release.manage");
        assertThat(sessions.describe(principal).orElseThrow().role()).isEqualTo("platform_operator");
        assertThat(sessions.authenticateUser(session.value())).as("not a user session").isEmpty();
        Session user = open(clock);
        assertThat(sessions.authenticateOperator(user.value())).as("not an operator session").isEmpty();
    }

    @Test
    void operatorSessionsHaveTheSameTimeLimits() {
        TestClock clock = new TestClock();
        OperatorSession idle = openOperator(clock);
        ConsoleSessions sessions = sessions(TestAuditLogs.real(), clock);
        clock.advance(Duration.ofMinutes(30));
        assertThat(sessions.authenticateOperator(idle.value())).isEmpty();
        assertThat(ended(idle)).isEqualTo("inactive");

        OperatorSession active = openOperator(clock);
        for (int i = 0; i < 48; i++) {
            clock.advance(Duration.ofMinutes(15));
            assertThat(sessions.authenticateOperator(active.value()).isPresent()).isEqualTo(i < 47);
        }
        assertThat(ended(active)).isEqualTo("time_limit");
    }

    @Test
    void aDisabledOperatorEndsTheSession() {
        TestClock clock = new TestClock();
        OperatorSession session = openOperator(clock);
        sql("UPDATE app.operator_account SET state = 'disabled' WHERE id = '" + session.operator() + "';");
        assertThat(sessions(TestAuditLogs.real(), clock).authenticateOperator(session.value())).isEmpty();
        assertThat(ended(session)).isEqualTo("account_inactive");
    }

    @Test
    void operatorSignOutWritesOnePlatformRecord() {
        TestClock clock = new TestClock();
        OperatorSession session = openOperator(clock);
        ConsoleSessions sessions = sessions(TestAuditLogs.real(), clock);
        ConsolePrincipal principal = sessions.authenticateOperator(session.value()).orElseThrow();
        sessions.signOut(principal, "req-op-out", "192.0.2.8");
        sessions.signOut(principal, "req-op-out-2", "192.0.2.8");
        assertThat(ended(session)).isEqualTo("sign_out");
        assertThat(sql("SELECT actor_kind, action, actor_id FROM audit.platform_record WHERE action ="
                + " 'signout.completed' AND actor_id = '" + session.operator() + "';"))
                .isEqualTo("operator|signout.completed|" + session.operator());
    }

    @Test
    void endingAnOperatorSessionByValue() {
        TestClock clock = new TestClock();
        OperatorSession earlier = openOperator(clock);
        OperatorSession other = openOperator(clock);
        ConsoleSessions sessions = sessions(TestAuditLogs.real(), clock);
        sessions.endEarlierOperator(earlier.value());
        sessions.endOperator(other.value(), "two_sessions");
        sessions.endOperator("malformed", "two_sessions");
        assertThat(ended(earlier)).isEqualTo("new_sign_in");
        assertThat(ended(other)).isEqualTo("two_sessions");
    }
}
