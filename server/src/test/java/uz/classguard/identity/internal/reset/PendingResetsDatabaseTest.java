package uz.classguard.identity.internal.reset;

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
import uz.classguard.identity.internal.signin.SecondFactorReset;
import uz.classguard.identity.internal.signin.SecondFactors;
import uz.classguard.organization.api.CreationResult;
import uz.classguard.organization.api.NewOrganization;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.organization.internal.TestOrganizations;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Storage;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/** FR-IAM-009 criterion 4, change file 0061: the second reset within 7 days waits 24 hours; as the application. */
class PendingResetsDatabaseTest {

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static AuditLog audit;
    private static final PasswordHashing HASHING = new PasswordHashing();
    private static final SecondFactors FACTORS = new SecondFactors(FactorCipher.derivedFrom(new byte[32]), HASHING);

    /** A clock the test moves; the database rows use the same times. */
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

    private record Setup(OrganizationId org, UUID owner, UUID user, PendingResets pending, PasswordResets passwords,
            SecondFactorReset factors) {
        ConsolePrincipal actor() {
            return new ConsolePrincipal(org, owner, "Olim Owner", UUID.randomUUID(), Set.of("user.manage"),
                    Instant.now().plusSeconds(600), Instant.now());
        }

        ConsolePrincipal self() {
            return new ConsolePrincipal(org, user, "Umida User", UUID.randomUUID(), Set.of(),
                    Instant.now().plusSeconds(600), Instant.now());
        }
    }

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    private Setup setup(String name) {
        OrganizationId org = ((CreationResult.Created) TestOrganizations.creation(storage, audit)
                .create(new NewOrganization("Org " + name, name, "owner-" + name + "@example.org", null),
                        new OperatorActor(UUID.randomUUID(), "Operator", null, "setup"))).organization();
        UUID owner = UUID.randomUUID();
        UUID user = UUID.randomUUID();
        for (UUID id : new UUID[] {owner, user}) {
            sql("INSERT INTO app.user_account (organization_id, id, email, name, role, state, password_hash,"
                    + " created_at, revision) VALUES ('" + org.value() + "', '" + id + "', 'u-" + id
                    + "@example.org', 'U', '" + (id == owner ? "owner" : "read_only") + "', 'active',"
                    + " chr(36) || 'argon2id' || chr(36) || 'v=19', now() - interval '1 day', 1);");
        }
        PendingResets pending = new PendingResets(storage, audit, FACTORS, (s, a, t) -> true, clock);
        PasswordResets passwords = new PasswordResets(storage, audit, HASHING, new PasswordGate(2,
                Duration.ofSeconds(2), 4), new SecondFactorResetCheck(FACTORS, clock), () -> false, clock,
                (s, a, t) -> true, pending::delayPassword);
        SecondFactorReset factors = new SecondFactorReset(storage, audit, FACTORS, clock, (s, a, t) -> true,
                pending::delayFactor);
        return new Setup(org, owner, user, pending, passwords, factors);
    }

    private void session(Setup x) {
        sql("INSERT INTO app.user_session (organization_id, id, user_id, token_hash, started_at, last_activity_at)"
                + " VALUES ('" + x.org().value() + "', gen_random_uuid(), '" + x.user() + "',"
                + " encode(sha256(gen_random_uuid()::text::bytea), 'hex'), now() - interval '1 minute', now());");
    }

    private static String openSessions(Setup x) {
        return sql("SELECT count(*) FROM app.user_session WHERE user_id = '" + x.user() + "' AND ended_at IS NULL;");
    }

    private static String passwordHash(Setup x) {
        return sql("SELECT password_hash FROM app.user_account WHERE id = '" + x.user() + "';");
    }

    private static String notices(Setup x, String kind) {
        return sql("SELECT count(*) FROM app.user_notice WHERE organization_id = '" + x.org().value()
                + "' AND kind = '" + kind + "';");
    }

    @Test
    void aFactorResetSoonAfterAPasswordResetWaitsAndThenTakesEffect() {
        Setup x = setup("pending-factor");
        // The first reset works at once and is remembered.
        PasswordResets.Start first = x.passwords().start(x.actor(), x.user(), "lost", "r", null);
        assertThat(first).isInstanceOfSatisfying(PasswordResets.Start.Started.class,
                s -> assertThat(s.effectiveAt()).isNull());
        assertThat(sql("SELECT password_reset_at IS NOT NULL FROM app.user_account WHERE id = '" + x.user() + "';"))
                .isEqualTo("t");

        now.set(now.get().plus(Duration.ofDays(3)));
        session(x);
        SecondFactorReset.Result second = x.factors().reset(x.actor(), x.user(), "phone lost", "r", null);
        Instant effective = now.get().plus(PendingResets.WAIT);
        assertThat(second).isEqualTo(new SecondFactorReset.Result.Delayed(effective));
        // Nothing happened yet: the user still works; the user and the owner are told.
        assertThat(openSessions(x)).isEqualTo("1");
        assertThat(notices(x, "reset_waiting")).isEqualTo("2");
        assertThat(x.pending().waiting(x.self(), x.user())).hasValueSatisfying(p -> assertThat(p)
                .hasValueSatisfying(w -> {
                    assertThat(w.kind()).isEqualTo("factor");
                    assertThat(w.effectiveAt()).isEqualTo(effective);
                    assertThat(w.requestedByName()).isEqualTo("Olim Owner");
                }));
        // One waits at a time.
        assertThat(x.factors().reset(x.actor(), x.user(), "again", "r", null))
                .isInstanceOf(SecondFactorReset.Result.ResetWaiting.class);
        assertThat(x.passwords().start(x.actor(), x.user(), "again", "r", null))
                .isInstanceOf(PasswordResets.Start.ResetWaiting.class);

        assertThat(x.pending().applyDue(x.org())).isZero();
        now.set(effective);
        assertThat(x.pending().applyDue(x.org())).isEqualTo(1);
        assertThat(openSessions(x)).isEqualTo("0");
        assertThat(sql("SELECT factor_reset_at = '" + effective + "'::timestamptz FROM app.user_account WHERE id = '"
                + x.user() + "';")).isEqualTo("t");
        assertThat(sql("SELECT state || ':' || (password_hash IS NULL) FROM app.pending_reset WHERE user_id = '"
                + x.user() + "';")).isEqualTo("applied:true");
        assertThat(sql("SELECT string_agg(action || ':' || coalesce(details->>'delayed', '-'), ',' ORDER BY position)"
                + " FROM audit.organization_record WHERE organization_id = '" + x.org().value()
                + "' AND action LIKE 'user.%reset%';"))
                .isEqualTo("user.password_reset:-,user.factor_reset_waiting:-,user.factor_reset:true");
        assertThat(x.pending().applyDue(x.org())).isZero();
        assertThat(x.pending().waiting(x.self(), x.user())).hasValue(java.util.Optional.empty());
    }

    @Test
    void aWaitingPasswordResetIsStoppedByTheUserAndNeverTakesEffect() {
        Setup x = setup("pending-password");
        sql("UPDATE app.user_account SET factor_reset_at = now() - interval '2 days' WHERE id = '" + x.user() + "';");
        String before = passwordHash(x);
        session(x);
        PasswordResets.Start started = x.passwords().start(x.actor(), x.user(), "forgot", "r", null);
        assertThat(started).isInstanceOfSatisfying(PasswordResets.Start.Started.class, s -> {
            assertThat(s.effectiveAt()).isEqualTo(now.get().plus(PendingResets.WAIT));
            assertThat(s.temporaryPassword()).isNotBlank();
        });
        assertThat(passwordHash(x)).isEqualTo(before);
        // The sessions end at once (PO 2026-12-27); the password changes only when the reset takes effect.
        assertThat(openSessions(x)).isEqualTo("0");
        assertThat(sql("SELECT details->>'sessions_ended' FROM audit.organization_record WHERE organization_id = '"
                + x.org().value() + "' AND action = 'user.password_reset_waiting';")).isEqualTo("1");
        assertThat(sql("SELECT password_hash IS NOT NULL FROM app.pending_reset WHERE user_id = '" + x.user() + "';"))
                .isEqualTo("t");

        assertThat(x.pending().stop(x.self(), x.user(), "r", null))
                .isEqualTo(new PendingResets.Stop.Stopped("password"));
        assertThat(x.pending().stop(x.actor(), x.user(), "r", null))
                .isInstanceOf(PendingResets.Stop.NotWaiting.class);
        assertThat(sql("SELECT state || ':' || (password_hash IS NULL) FROM app.pending_reset WHERE user_id = '"
                + x.user() + "';")).isEqualTo("stopped:true");
        assertThat(notices(x, "reset_stopped")).isEqualTo("2");
        now.set(now.get().plus(Duration.ofDays(2)));
        assertThat(x.pending().applyDue(x.org())).isZero();
        assertThat(passwordHash(x)).isEqualTo(before);
    }

    @Test
    void aResetAfterSevenDaysWorksAtOnceAndOthersSeeNothing() {
        Setup x = setup("pending-late");
        sql("UPDATE app.user_account SET factor_reset_at = now() - interval '8 days' WHERE id = '" + x.user() + "';");
        assertThat(x.passwords().start(x.actor(), x.user(), "forgot", "r", null))
                .isInstanceOfSatisfying(PasswordResets.Start.Started.class, s -> assertThat(s.effectiveAt()).isNull());
        // Someone who neither is the user nor may manage the user: like an unknown user.
        PendingResets strict = new PendingResets(storage, audit, FACTORS, (s, a, t) -> false, clock);
        ConsolePrincipal stranger = new ConsolePrincipal(x.org(), UUID.randomUUID(), "S", UUID.randomUUID(),
                Set.of("user.manage"), Instant.now().plusSeconds(600), Instant.now());
        assertThat(strict.waiting(stranger, x.user())).isEmpty();
        assertThat(strict.stop(stranger, x.user(), "r", null)).isInstanceOf(PendingResets.Stop.NotFound.class);
        PasswordResets unreachable = new PasswordResets(storage, audit, HASHING, new PasswordGate(2,
                Duration.ofSeconds(2), 4), new SecondFactorResetCheck(FACTORS, clock), () -> false, clock,
                (s, a, t) -> false, PasswordResets.Delay.NONE);
        assertThat(unreachable.start(x.actor(), x.user(), "x", "r", null))
                .isInstanceOf(PasswordResets.Start.NotFound.class);
    }
}
