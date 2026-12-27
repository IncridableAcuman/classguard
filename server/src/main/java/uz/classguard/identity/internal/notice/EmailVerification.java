package uz.classguard.identity.internal.notice;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationMail;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.ServerText;
import uz.classguard.platform.api.Storage;

/**
 * E-mail verification of the own account (D-243, map 1.16). When the organization's e-mail is on, a user whose address
 * is not verified asks for a 6-digit code; it is e-mailed to the account's address and entered in the console, and the
 * account is then verified ({@code user_account.email_verified_at}, audited {@code user.email_verified}). The code is
 * kept only as a SHA-256 hash bound to the user, lives {@link #LIFETIME}, ends after {@link #MAX_FAILURES} wrong
 * entries, and a new one may be asked for at most every {@link #RESEND}. Without e-mail the account stays not
 * verified and works. Operators have no address to verify here.
 */
public final class EmailVerification {

    static final Duration LIFETIME = Duration.ofMinutes(15);
    static final Duration RESEND = Duration.ofMinutes(1);
    static final int MAX_FAILURES = 5;
    private static final SecureRandom RANDOM = new SecureRandom();

    /** The state the console shows. */
    public record State(boolean verified, Instant verifiedAt, boolean emailAvailable, Instant codeSentAt,
            Instant codeExpiresAt) {
    }

    public sealed interface Sent {
        record CodeSent(Instant expiresAt) implements Sent {
        }

        record AlreadyVerified() implements Sent {
        }

        record EmailNotAvailable() implements Sent {
        }

        record TooSoon(long retryAfterSeconds) implements Sent {
        }
    }

    public sealed interface Confirmed {
        record Verified() implements Confirmed {
        }

        record AlreadyVerified() implements Confirmed {
        }

        /** Wrong code; {@code attemptsLeft} 0 means the code has ended. */
        record WrongCode(int attemptsLeft) implements Confirmed {
        }

        /** No code was asked for, or it expired or ended. */
        record NoCode() implements Confirmed {
        }
    }

    private final Storage storage;
    private final AuditLog audit;
    private final OrganizationMail mail;
    private final Clock clock;

    public EmailVerification(Storage storage, AuditLog audit, OrganizationMail mail, Clock clock) {
        this.storage = storage;
        this.audit = audit;
        this.mail = mail == null ? OrganizationMail.NONE : mail;
        this.clock = clock;
    }

    public Optional<State> state(ConsolePrincipal principal) {
        if (principal.organization() == null) {
            return Optional.empty();
        }
        Instant now = now();
        return storage.inOrganization(principal.organization(), Access.READ_ONLY, s -> {
            Optional<Row> account = s.queryOne("SELECT email_verified_at FROM app.user_account WHERE id = ?",
                    principal.actor());
            if (account.isEmpty()) {
                return Optional.<State>empty();
            }
            Instant verifiedAt = account.get().getInstant("email_verified_at");
            Optional<Row> code = verifiedAt != null ? Optional.empty() : s.queryOne("SELECT sent_at, expires_at"
                    + " FROM app.email_verification WHERE user_id = ? AND expires_at > ? AND failures < ?",
                    principal.actor(), now, MAX_FAILURES);
            return Optional.of(new State(verifiedAt != null, verifiedAt, mail.available(s),
                    code.map(r -> r.getInstant("sent_at")).orElse(null),
                    code.map(r -> r.getInstant("expires_at")).orElse(null)));
        });
    }

    /** Sends a new code to the account's address; a code asked for earlier ends. */
    public Sent send(ConsolePrincipal principal, String requestId, String address) {
        if (principal.organization() == null) {
            return new Sent.EmailNotAvailable();
        }
        Instant now = now();
        return storage.inOrganization(principal.organization(), Access.READ_WRITE, s -> {
            Row account = s.queryOne("SELECT email, email_verified_at FROM app.user_account WHERE id = ? FOR UPDATE",
                    principal.actor()).orElseThrow(() -> new IllegalStateException("verification: no account"));
            if (account.getInstant("email_verified_at") != null) {
                return new Sent.AlreadyVerified();
            }
            if (!mail.available(s)) {
                return new Sent.EmailNotAvailable();
            }
            Optional<Instant> last = s.queryOne("SELECT sent_at FROM app.email_verification WHERE user_id = ?",
                    principal.actor()).map(r -> r.getInstant("sent_at"));
            if (last.isPresent() && last.get().plus(RESEND).isAfter(now)) {
                return new Sent.TooSoon(Math.max(1, Duration.between(now, last.get().plus(RESEND)).toSeconds()));
            }
            String code = String.format("%06d", RANDOM.nextInt(1_000_000));
            Instant expires = now.plus(LIFETIME);
            s.update("DELETE FROM app.email_verification WHERE user_id = ?", principal.actor());
            s.update("INSERT INTO app.email_verification (organization_id, user_id, code_hash, sent_at, expires_at)"
                    + " VALUES (?, ?, ?, ?, ?)", principal.organization(), principal.actor(),
                    hash(principal.actor(), code), now, expires);
            String language = ServerText.language(s, principal.organization());
            String body = ServerText.of(language, "Your code to confirm this e-mail address in ClassGuard: {code}",
                    Map.of("code", code)) + "\n\n" + ServerText.of(language, "The code is valid for 15 minutes."
                    + " Enter it in the ClassGuard console where you asked for it. If you did not sign in to ClassGuard,"
                    + " ignore this e-mail and tell an owner of your organization.") + "\n";
            String email = account.getString("email");
            mail.queueMessage(s, principal.organization(), "email_verification", email,
                    ServerText.of(language, "ClassGuard: your confirmation code"), body, now);
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, principal.actor(),
                    principal.actorName(), address, "user.email_code_sent", AuditResult.SUCCESS, "user",
                    principal.actor(), email, new TreeMap<>()));
            return new Sent.CodeSent(expires);
        });
    }

    /** Checks an entered code; the right one verifies the account. */
    public Confirmed confirm(ConsolePrincipal principal, String code, String requestId, String address) {
        if (principal.organization() == null) {
            return new Confirmed.NoCode();
        }
        Instant now = now();
        String entered = code == null ? "" : code.strip();
        return storage.inOrganization(principal.organization(), Access.READ_WRITE, s -> {
            Row account = s.queryOne("SELECT email, email_verified_at FROM app.user_account WHERE id = ? FOR UPDATE",
                    principal.actor()).orElseThrow(() -> new IllegalStateException("verification: no account"));
            if (account.getInstant("email_verified_at") != null) {
                return new Confirmed.AlreadyVerified();
            }
            Optional<Row> stored = s.queryOne("SELECT code_hash, expires_at, failures FROM app.email_verification"
                    + " WHERE user_id = ?", principal.actor());
            if (stored.isEmpty() || !stored.get().getInstant("expires_at").isAfter(now)
                    || stored.get().getInteger("failures") >= MAX_FAILURES) {
                return new Confirmed.NoCode();
            }
            boolean right = entered.matches("[0-9]{6}") && MessageDigest.isEqual(
                    hash(principal.actor(), entered).getBytes(StandardCharsets.US_ASCII),
                    stored.get().getString("code_hash").getBytes(StandardCharsets.US_ASCII));
            String email = account.getString("email");
            if (!right) {
                int failures = stored.get().getInteger("failures") + 1;
                s.update("UPDATE app.email_verification SET failures = ? WHERE user_id = ?", failures,
                        principal.actor());
                TreeMap<String, String> details = new TreeMap<>();
                details.put("attempts_left", Integer.toString(MAX_FAILURES - failures));
                audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, principal.actor(),
                        principal.actorName(), address, "user.email_verification_failed", AuditResult.FAILED,
                        "user", principal.actor(), email, details));
                return new Confirmed.WrongCode(MAX_FAILURES - failures);
            }
            s.update("UPDATE app.user_account SET email_verified_at = ? WHERE id = ?", now, principal.actor());
            s.update("DELETE FROM app.email_verification WHERE user_id = ?", principal.actor());
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, principal.actor(),
                    principal.actorName(), address, "user.email_verified", AuditResult.SUCCESS, "user",
                    principal.actor(), email, new TreeMap<>()));
            return new Confirmed.Verified();
        });
    }

    static String hash(UUID user, String code) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest((user + ":" + code).getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
