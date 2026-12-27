package uz.classguard.identity.internal.recovery;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.internal.TestAuditLogs;
import uz.classguard.identity.internal.password.PasswordGate;
import uz.classguard.identity.internal.password.PasswordHashing;
import uz.classguard.identity.internal.signin.FactorCipher;
import uz.classguard.identity.internal.signin.SecondFactors;
import uz.classguard.organization.api.CreationResult;
import uz.classguard.organization.api.NewOrganization;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.organization.internal.TestOrganizations;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Storage;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/** FR-IAM-006 steps 2 to 6, change file 0062, D-247: access recovery by the Platform Operator; as the application. */
class AccessRecoveriesDatabaseTest {

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static AuditLog audit;
    private static final PasswordHashing HASHING = new PasswordHashing();
    private static final SecondFactors FACTORS = new SecondFactors(FactorCipher.derivedFrom(new byte[32]), HASHING);

    private final AtomicReference<Instant> now = new AtomicReference<>(Instant.now().truncatedTo(ChronoUnit.MICROS));
    private final Clock clock = new Clock() {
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
            return now.get();
        }
    };

    @BeforeAll
    static void start() {
        material = TestMaterial.create().withTls();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        audit = TestAuditLogs.real();
    }

    @AfterAll
    static void stop() {
        testStorage.close();
        database.close();
        material.close();
    }

    private static final ConsolePrincipal OPERATOR = new ConsolePrincipal(null, UUID.randomUUID(), "Platform Operator",
            UUID.randomUUID(), Set.of("org.manage"), Instant.now().plusSeconds(600), Instant.now());

    private record Setup(OrganizationId org, UUID owner, UUID secondOwner, UUID user, AccessRecoveries recoveries) {
        String ownerEmail() {
            return "u-" + owner + "@example.org";
        }

        ConsolePrincipal other() {
            return new ConsolePrincipal(org, secondOwner, "Second Owner", UUID.randomUUID(),
                    Set.of("organization.manage", "user.manage"), Instant.now().plusSeconds(600), Instant.now());
        }
    }

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    /** An organization with an owner, optionally a second owner, and a read-only user. */
    private Setup setup(String name, String contact, boolean twoOwners) {
        OrganizationId org = ((CreationResult.Created) TestOrganizations.creation(storage, audit)
                .create(new NewOrganization("Org " + name, name, "owner-" + name + "@example.org", contact),
                        new OperatorActor(UUID.randomUUID(), "Operator", null, "setup"))).organization();
        UUID owner = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        UUID user = UUID.randomUUID();
        insert(org, owner, "owner", "active");
        insert(org, second, "owner", twoOwners ? "active" : "disabled");
        insert(org, user, "read_only", "active");
        AccessRecoveries recoveries = new AccessRecoveries(storage, audit, TestOrganizations.directory(), FACTORS,
                HASHING, new PasswordGate(2, Duration.ofSeconds(2), 4), () -> false, clock);
        return new Setup(org, owner, second, user, recoveries);
    }

    private static void insert(OrganizationId org, UUID id, String role, String state) {
        sql("INSERT INTO app.user_account (organization_id, id, email, name, role, state, password_hash,"
                + " created_at, revision" + ("disabled".equals(state) ? ", disabled_at" : "") + ") VALUES ('"
                + org.value() + "', '" + id + "', 'u-" + id + "@example.org', 'U', '" + role + "', '" + state
                + "', chr(36) || 'argon2id' || chr(36) || 'v=19', now() - interval '1 day', 1"
                + ("disabled".equals(state) ? ", now()" : "") + ");");
    }

    private static String recovery(Setup x, String column) {
        return sql("SELECT " + column + " FROM app.access_recovery WHERE user_id = '" + x.owner() + "';");
    }

    private static String notices(Setup x, String kind) {
        return sql("SELECT count(*) FROM app.user_notice WHERE organization_id = '" + x.org().value()
                + "' AND kind = '" + kind + "';");
    }

    private AccessRecoveries.Start.Started started(Setup x, String lost) {
        AccessRecoveries.Start start = x.recoveries().start(OPERATOR, x.org().value(), x.ownerEmail(), lost,
                "Called the recorded phone; the owner answered the questions", "r", null);
        assertThat(start).isInstanceOf(AccessRecoveries.Start.Started.class);
        return (AccessRecoveries.Start.Started) start;
    }

    @Test
    void noRecoveryWithoutAUsableContactOrForSomeoneWhoIsNotAnActiveOwner() {
        Setup none = setup("rec-none", null, false);
        assertThat(none.recoveries().start(OPERATOR, none.org().value(), none.ownerEmail(), "password", "note", "r",
                null)).isInstanceOf(AccessRecoveries.Start.ContactMissing.class);

        Setup x = setup("rec-refused", "+998 90 123 45 67", false);
        assertThat(x.recoveries().start(OPERATOR, x.org().value(), "u-" + x.user() + "@example.org", "password",
                "note", "r", null)).isInstanceOf(AccessRecoveries.Start.NotAnOwner.class);
        assertThat(x.recoveries().start(OPERATOR, x.org().value(), "u-" + x.secondOwner() + "@example.org",
                "password", "note", "r", null)).isInstanceOf(AccessRecoveries.Start.NotAnOwner.class);
        assertThat(x.recoveries().start(OPERATOR, UUID.randomUUID(), x.ownerEmail(), "password", "note", "r", null))
                .isInstanceOf(AccessRecoveries.Start.NotFound.class);
        // FR-IAM-006/5: a contact changed by an owner is used only 7 days later.
        sql("UPDATE app.organization SET recovery_contact_changed_at = now() - interval '3 days' WHERE id = '"
                + x.org().value() + "';");
        assertThat(x.recoveries().start(OPERATOR, x.org().value(), x.ownerEmail(), "password", "note", "r", null))
                .isInstanceOf(AccessRecoveries.Start.ContactTooNew.class);
        sql("UPDATE app.organization SET recovery_contact_changed_at = now() - interval '8 days' WHERE id = '"
                + x.org().value() + "';");
        started(x, "password");
        assertThat(x.recoveries().start(OPERATOR, x.org().value(), x.ownerEmail(), "factor", "note", "r", null))
                .isInstanceOf(AccessRecoveries.Start.AlreadyOpen.class);
    }

    @Test
    void anOnlyOwnerWaits72HoursEveryoneIsToldAndAnyOwnerMayStopIt() {
        Setup x = setup("rec-stop", "owner's phone +998 90 000 00 00", false);
        AccessRecoveries.Start.Started s = started(x, "password");
        assertThat(s.waitHours()).isEqualTo(72);
        assertThat(s.earliestCompletion()).isEqualTo(now.get().plus(Duration.ofHours(72)));
        assertThat(HASHING.matches(s.code(), recovery(x, "code_hash"))).isTrue();
        // Every active user is told (the owner and the read-only user), not the disabled one.
        assertThat(notices(x, "access_recovery_started")).isEqualTo("2");
        assertThat(sql("SELECT action || ':' || actor_kind FROM audit.organization_record WHERE organization_id = '"
                + x.org().value() + "' AND action LIKE 'user.access_recovery%';"))
                .isEqualTo("user.access_recovery_started:operator");

        // The owner, still signed in somewhere, objects.
        ConsolePrincipal owner = new ConsolePrincipal(x.org(), x.owner(), "Owner", UUID.randomUUID(),
                Set.of("organization.manage"), Instant.now().plusSeconds(600), Instant.now());
        assertThat(x.recoveries().recoveries(owner)).singleElement()
                .satisfies(r -> assertThat(r.state()).isEqualTo("waiting"));
        assertThat(x.recoveries().stop(owner, s.id(), "r", null)).isInstanceOf(AccessRecoveries.Stop.Stopped.class);
        assertThat(recovery(x, "state || ':' || (code_hash IS NULL)")).isEqualTo("stopped:true");
        assertThat(x.recoveries().stop(owner, s.id(), "r", null)).isInstanceOf(AccessRecoveries.Stop.NotOpen.class);
        assertThat(notices(x, "access_recovery_stopped")).isEqualTo("2");
        now.set(now.get().plus(Duration.ofHours(100)));
        assertThat(x.recoveries().check(x.org())).isZero();
    }

    @Test
    void aLostPasswordWaitsAgainAfterASuspensionAndAnOutageThenTheCodeIsTheOneTimePassword() {
        Setup x = setup("rec-password", "contact", true);
        AccessRecoveries.Start.Started s = started(x, "password");
        assertThat(s.waitHours()).isEqualTo(24);
        String before = sql("SELECT password_hash FROM app.user_account WHERE id = '" + x.owner() + "';");

        // 20 hours later the organization is suspended: the time starts again at the reactivation.
        for (int hour = 1; hour <= 20; hour++) {
            now.set(now.get().plus(Duration.ofHours(1)));
            assertThat(x.recoveries().check(x.org())).isZero();
        }
        // The job checks every minute, so the new start is the last check before the reactivation.
        sql("UPDATE app.organization SET state = 'suspended' WHERE id = '" + x.org().value() + "';");
        now.set(now.get().plus(Duration.ofMinutes(30)));
        x.recoveries().check(x.org());
        Instant lastSuspendedCheck = now.get();
        sql("UPDATE app.organization SET state = 'active' WHERE id = '" + x.org().value() + "';");
        now.set(now.get().plus(Duration.ofMinutes(1)));
        x.recoveries().check(x.org());
        assertThat(x.recoveries().recoveries(x.other())).singleElement().satisfies(r -> assertThat(
                r.earliestCompletion()).isEqualTo(lastSuspendedCheck.plus(Duration.ofHours(24))));

        // 5 hours later the server was down for 2 hours: the time starts again.
        now.set(now.get().plus(Duration.ofHours(5)));
        x.recoveries().check(x.org());
        now.set(now.get().plus(Duration.ofHours(2)));
        Instant afterOutage = now.get();
        assertThat(x.recoveries().check(x.org())).isZero();
        assertThat(x.recoveries().recoveries(x.other()).get(0).earliestCompletion())
                .isEqualTo(afterOutage.plus(Duration.ofHours(24)));

        for (int hour = 1; hour < 24; hour++) {
            now.set(now.get().plus(Duration.ofHours(1)));
            assertThat(x.recoveries().check(x.org())).isZero();
        }
        assertThat(sql("SELECT password_hash FROM app.user_account WHERE id = '" + x.owner() + "';"))
                .isEqualTo(before);
        now.set(now.get().plus(Duration.ofHours(1)));
        assertThat(x.recoveries().check(x.org())).isEqualTo(1);
        String hash = sql("SELECT password_hash FROM app.user_account WHERE id = '" + x.owner() + "';");
        assertThat(HASHING.matches(s.code(), hash)).isTrue();
        assertThat(sql("SELECT password_change_required FROM app.user_account WHERE id = '" + x.owner() + "';"))
                .isEqualTo("t");
        // The factor stays: the owner proves it at sign-in (FR-IAM-006/4).
        assertThat(sql("SELECT factor_reset_at IS NULL FROM app.user_account WHERE id = '" + x.owner() + "';"))
                .isEqualTo("t");
        assertThat(recovery(x, "state || ':' || (code_hash IS NULL)")).isEqualTo("completed:true");
        assertThat(notices(x, "access_recovery_completed")).isEqualTo("3");
        assertThat(x.recoveries().check(x.org())).isZero();
    }

    @Test
    void aLostFactorBecomesReadyAndItsCodeIsAcceptedOnceAtTheSecondStep() {
        Setup x = setup("rec-factor", "contact", true);
        AccessRecoveries.Start.Started s = started(x, "factor");
        SecondFactors.Account account = new SecondFactors.Account(x.org(), x.owner());
        assertThat(use(x, account, s.code())).isFalse();
        assertThat(running(x, Duration.ofHours(24))).isEqualTo(1);
        assertThat(recovery(x, "state")).isEqualTo("ready");
        assertThat(use(x, account, "wrong-code-wrong-code")).isFalse();
        assertThat(use(x, new SecondFactors.Account(x.org(), x.user()), s.code())).isFalse();
        assertThat(use(x, account, s.code())).isTrue();
        assertThat(sql("SELECT factor_reset_at IS NOT NULL FROM app.user_account WHERE id = '" + x.owner() + "';"))
                .isEqualTo("t");
        assertThat(recovery(x, "state || ':' || (code_hash IS NULL)")).isEqualTo("completed:true");
        assertThat(use(x, account, s.code())).isFalse();
        assertThat(sql("SELECT string_agg(action, ',' ORDER BY position) FROM audit.organization_record WHERE"
                + " organization_id = '" + x.org().value() + "' AND action LIKE 'user.access_recovery%';"))
                .isEqualTo("user.access_recovery_started,user.access_recovery_ready,user.access_recovery_completed");
    }

    @Test
    void aReadyRecoveryEndsAfter7Days() {
        Setup x = setup("rec-expired", "contact", true);
        AccessRecoveries.Start.Started s = started(x, "factor");
        assertThat(running(x, Duration.ofHours(24))).isEqualTo(1);
        running(x, Duration.ofDays(7).minusMinutes(30));
        assertThat(recovery(x, "state")).isEqualTo("ready");
        running(x, Duration.ofMinutes(30));
        assertThat(recovery(x, "state || ':' || (code_hash IS NULL)")).isEqualTo("expired:true");
        assertThat(use(x, new SecondFactors.Account(x.org(), x.owner()), s.code())).isFalse();
    }

    /** The job running every 30 minutes for this long; answers how many recoveries took effect. */
    private int running(Setup x, Duration time) {
        int done = 0;
        for (long m = 30; m <= time.toMinutes(); m += 30) {
            now.set(now.get().plus(Duration.ofMinutes(30)));
            done += x.recoveries().check(x.org());
        }
        return done;
    }

    private boolean use(Setup x, SecondFactors.Account account, String code) {
        return storage.inOrganization(x.org(), Access.READ_WRITE, st -> x.recoveries().use(st, account, code,
                now.get()));
    }
}
