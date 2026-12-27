package uz.classguard.identity.internal.notice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.internal.TestAuditLogs;
import uz.classguard.organization.api.CreationResult;
import uz.classguard.organization.api.NewOrganization;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.organization.internal.TestOrganizations;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.OrganizationMail;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/** Security notice e-mail (D-244) and e-mail verification (D-243), change file 0058, as the application account. */
class SecurityMailDatabaseTest {

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static AuditLog audit;

    /** The organization's e-mail: on or off, and what it was asked to queue (stored like the real queue). */
    static final class FakeMail implements OrganizationMail {
        volatile boolean on = true;
        final List<String[]> queued = new ArrayList<>();

        @Override
        public boolean available(StorageSession session) {
            return on;
        }

        @Override
        public void queueReport(StorageSession session, OrganizationId organization, String recipient, String subject,
                String body, UUID reportRunId, Instant now) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void queueMessage(StorageSession s, OrganizationId organization, String reason, String recipient,
                String subject, String body, Instant now) {
            s.update("INSERT INTO app.email_message (organization_id, id, reason, recipient, subject, body,"
                    + " created_at, state, next_attempt_at) VALUES (?, ?, ?, ?, ?, ?, ?, 'queued', ?)", organization,
                    UUID.randomUUID(), reason, recipient, subject, body, now, now);
            synchronized (queued) {
                queued.add(new String[] {reason, recipient, subject, body});
            }
        }
    }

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

    private static OrganizationId organization(String name) {
        return ((CreationResult.Created) TestOrganizations.creation(storage, audit)
                .create(new NewOrganization("Org " + name, name, "owner-" + name + "@example.org", null),
                        new OperatorActor(UUID.randomUUID(), "Operator", null, "setup"))).organization();
    }

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    private static UUID account(OrganizationId org, String role, String state) {
        UUID id = UUID.randomUUID();
        sql("INSERT INTO app.user_account (organization_id, id, email, name, role, state, password_hash, created_at,"
                + " revision, disabled_at) VALUES ('" + org.value() + "', '" + id + "', 'u-" + id + "@example.org', 'U', '" + role
                + "', '" + state + "', chr(36) || 'argon2id' || chr(36) || 'v=19', now(), 1, "
                + ("disabled".equals(state) ? "now()" : "NULL") + ");");
        return id;
    }

    private static ConsolePrincipal user(OrganizationId org, UUID actor) {
        return new ConsolePrincipal(org, actor, "Umida User", UUID.randomUUID(), Set.of(),
                Instant.now().plusSeconds(600), Instant.now());
    }

    private static void notice(OrganizationId org, List<UUID> users, String kind, Map<String, String> details) {
        storage.inOrganization(org, Access.READ_WRITE, s -> {
            SecurityNotices.add(s, org, users, kind, details, Instant.now());
            return null;
        });
    }

    private static String emailStates(OrganizationId org) {
        return sql("SELECT string_agg(kind || ':' || email_state, ',' ORDER BY kind, email_state) FROM app.user_notice"
                + " WHERE organization_id = '" + org.value() + "';");
    }

    @Test
    void securityNoticesAreEmailedOnceInTheOrganizationsLanguageAndOthersNever() {
        OrganizationId m = organization("notice-mail");
        sql("UPDATE app.organization SET language = 'en' WHERE id = '" + m.value() + "';");
        UUID umida = account(m, "read_only", "active");
        UUID gone = account(m, "read_only", "disabled");
        FakeMail mail = new FakeMail();
        SecurityNoticeMail job = new SecurityNoticeMail(storage, mail);

        notice(m, List.of(umida), SecurityNotices.SESSIONS_ENDED, Map.of("by", "Olim Owner"));
        notice(m, List.of(umida), SecurityNotices.RECOVERY_CODE_USED, Map.of("recovery_codes_left", "7"));
        notice(m, List.of(gone), SecurityNotices.PASSWORD_CHANGED, Map.of());
        // An alert escalation is a notice too (map 12.10), but it has its own e-mail.
        notice(m, List.of(umida), "alert_escalated", Map.of("count", "2"));

        assertThat(job.send(m)).isEqualTo(2);
        assertThat(mail.queued).extracting(q -> q[0]).containsOnly("security_notice");
        assertThat(mail.queued).extracting(q -> q[1]).containsOnly("u-" + umida + "@example.org");
        assertThat(mail.queued).extracting(q -> q[2]).containsOnly("ClassGuard: security notice");
        assertThat(mail.queued).extracting(q -> q[3]).anySatisfy(body -> assertThat(body)
                .startsWith("All your sessions were ended by Olim Owner.\n\nIf this was not you"))
                .anySatisfy(body -> assertThat(body)
                        .startsWith("A recovery code was used to sign in. 7 codes are left."))
                .allSatisfy(body -> assertThat(body).doesNotContain("http"));
        assertThat(emailStates(m)).isEqualTo("alert_escalated:none,password_changed:skipped,"
                + "recovery_code_used:queued,sessions_ended:queued");
        assertThat(sql("SELECT count(*) FROM app.email_message WHERE organization_id = '" + m.value()
                + "' AND reason = 'security_notice';")).isEqualTo("2");

        // Nothing twice; while the e-mail is off, new notices are skipped and stay so.
        assertThat(job.send(m)).isZero();
        mail.on = false;
        notice(m, List.of(umida), SecurityNotices.FACTOR_RESET, Map.of("by", "Olim Owner"));
        assertThat(job.send(m)).isZero();
        mail.on = true;
        assertThat(job.send(m)).isZero();
        assertThat(emailStates(m)).contains("factor_reset:skipped");
    }

    @Test
    void theJobRunsOnceAMinuteAndPassesUzbekTextsOn() {
        OrganizationId u = organization("notice-uz");
        UUID user = account(u, "read_only", "active");
        FakeMail mail = new FakeMail();
        notice(u, List.of(user), SecurityNotices.PASSWORD_CHANGED, Map.of());
        sql("UPDATE app.job SET next_start_at = now() - interval '1 second', locked_until = NULL, locked_by = NULL"
                + " WHERE name = 'security_notice_mail';");
        SecurityNoticeMail job = new SecurityNoticeMail(storage, mail);
        assertThat(job.runJob()).isTrue();
        assertThat(job.runJob()).isFalse();
        assertThat(mail.queued).filteredOn(q -> q[1].equals("u-" + user + "@example.org")).singleElement()
                .satisfies(q -> {
                    assertThat(q[2]).isEqualTo("ClassGuard: xavfsizlik bildirishnomasi");
                    assertThat(q[3]).startsWith("Parolingiz o'zgartirildi.");
                });
    }

    @Test
    void aCodeVerifiesTheAddressAndIsHardToGuess() {
        OrganizationId v = organization("verify");
        sql("UPDATE app.organization SET language = 'en' WHERE id = '" + v.value() + "';");
        UUID user = account(v, "read_only", "active");
        ConsolePrincipal p = user(v, user);
        FakeMail mail = new FakeMail();
        AtomicReference<Instant> now = new AtomicReference<>(Instant.now());
        Clock clock = new Clock() {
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
                return now.get();
            }
        };
        EmailVerification verification = new EmailVerification(storage, audit, mail, clock);

        assertThat(verification.state(p)).hasValueSatisfying(s -> {
            assertThat(s.verified()).isFalse();
            assertThat(s.emailAvailable()).isTrue();
            assertThat(s.codeSentAt()).isNull();
        });
        assertThat(verification.confirm(p, "123456", "r", "192.0.2.1"))
                .isInstanceOf(EmailVerification.Confirmed.NoCode.class);

        // Without e-mail nothing is sent and the account stays not verified.
        mail.on = false;
        assertThat(verification.send(p, "r", "192.0.2.1")).isInstanceOf(EmailVerification.Sent.EmailNotAvailable.class);
        mail.on = true;

        assertThat(verification.send(p, "r", "192.0.2.1")).isInstanceOf(EmailVerification.Sent.CodeSent.class);
        assertThat(verification.send(p, "r", "192.0.2.1")).isInstanceOf(EmailVerification.Sent.TooSoon.class);
        String body = mail.queued.getLast()[3];
        String code = body.replaceAll("(?s).*ClassGuard: ([0-9]{6}).*", "$1");
        assertThat(code).matches("[0-9]{6}");
        assertThat(mail.queued.getLast()[0]).isEqualTo("email_verification");
        assertThat(mail.queued.getLast()[1]).isEqualTo("u-" + user + "@example.org");
        // Only a hash is stored.
        assertThat(sql("SELECT code_hash FROM app.email_verification WHERE user_id = '" + user + "';"))
                .doesNotContain(code).matches("[0-9a-f]{64}");

        // A new code a minute later ends the first one.
        now.set(now.get().plusSeconds(61));
        assertThat(verification.send(p, "r", "192.0.2.1")).isInstanceOf(EmailVerification.Sent.CodeSent.class);
        String second = mail.queued.getLast()[3].replaceAll("(?s).*ClassGuard: ([0-9]{6}).*", "$1");
        String wrong = second.equals("000000") ? "000001" : "000000";
        if (!code.equals(second)) {
            assertThat(verification.confirm(p, code, "r", "192.0.2.1"))
                    .isEqualTo(new EmailVerification.Confirmed.WrongCode(4));
        } else {
            assertThat(verification.confirm(p, wrong, "r", "192.0.2.1"))
                    .isEqualTo(new EmailVerification.Confirmed.WrongCode(4));
        }
        assertThat(verification.confirm(p, "abc", "r", "192.0.2.1"))
                .isEqualTo(new EmailVerification.Confirmed.WrongCode(3));
        assertThat(verification.confirm(p, " " + second + " ", "r", "192.0.2.1"))
                .isInstanceOf(EmailVerification.Confirmed.Verified.class);
        assertThat(verification.state(p)).hasValueSatisfying(s -> assertThat(s.verified()).isTrue());
        assertThat(verification.send(p, "r", "192.0.2.1")).isInstanceOf(EmailVerification.Sent.AlreadyVerified.class);
        assertThat(sql("SELECT count(*) FROM app.email_verification WHERE user_id = '" + user + "';")).isEqualTo("0");
        assertThat(sql("SELECT string_agg(action, ',' ORDER BY position) FROM audit.organization_record"
                + " WHERE organization_id = '" + v.value() + "' AND action LIKE 'user.email%';"))
                .isEqualTo("user.email_code_sent,user.email_code_sent,user.email_verification_failed,"
                        + "user.email_verification_failed,user.email_verified");
    }

    @Test
    void fiveWrongEntriesOrFifteenMinutesEndTheCode() {
        OrganizationId v = organization("verify-end");
        UUID user = account(v, "read_only", "active");
        ConsolePrincipal p = user(v, user);
        FakeMail mail = new FakeMail();
        Clock clock = Clock.fixed(Instant.now(), ZoneOffset.UTC);
        EmailVerification verification = new EmailVerification(storage, audit, mail, clock);
        assertThat(verification.send(p, "r", null)).isInstanceOf(EmailVerification.Sent.CodeSent.class);
        String code = mail.queued.getLast()[3].replaceAll("(?s).*: ([0-9]{6}).*", "$1");
        String wrong = code.equals("000000") ? "000001" : "000000";
        for (int left = 4; left >= 0; left--) {
            assertThat(verification.confirm(p, wrong, "r", null))
                    .isEqualTo(new EmailVerification.Confirmed.WrongCode(left));
        }
        assertThat(verification.confirm(p, code, "r", null)).isInstanceOf(EmailVerification.Confirmed.NoCode.class);
        assertThat(verification.state(p)).hasValueSatisfying(s -> assertThat(s.codeSentAt()).isNull());

        OrganizationId w = organization("verify-late");
        UUID late = account(w, "read_only", "active");
        EmailVerification early = new EmailVerification(storage, audit, mail, clock);
        assertThat(early.send(user(w, late), "r", null)).isInstanceOf(EmailVerification.Sent.CodeSent.class);
        String lateCode = mail.queued.getLast()[3].replaceAll("(?s).*: ([0-9]{6}).*", "$1");
        EmailVerification afterwards = new EmailVerification(storage, audit, mail,
                Clock.fixed(clock.instant().plusSeconds(15 * 60), ZoneOffset.UTC));
        assertThat(afterwards.confirm(user(w, late), lateCode, "r", null))
                .isInstanceOf(EmailVerification.Confirmed.NoCode.class);
        // Another organization's code is not reachable through row rules.
        assertThatThrownBy(() -> verification.confirm(user(v, late), lateCode, "r", null))
                .isInstanceOf(IllegalStateException.class);
    }
}
