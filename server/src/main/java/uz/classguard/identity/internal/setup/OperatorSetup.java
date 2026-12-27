package uz.classguard.identity.internal.setup;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.identity.internal.password.PasswordHashing;
import uz.classguard.identity.internal.password.TemporaryPassword;
import uz.classguard.organization.api.EmailAddress;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;

/**
 * Platform Operator accounts made by the operator setup command (D-64 as changed by the PO on 2026-12-27, D-246). There
 * is no network route for this: only the server administrator, with the database account
 * {@code classguard_operator_setup}, runs it.
 * <ul>
 * <li>{@link #create}: a new active account with a one-time password ({@link TemporaryPassword}), shown once and stored
 * only as a hash; at the first sign-in the operator registers the second factor and must set an own password.</li>
 * <li>{@link #reissue}: a new one-time password for an account that has not yet set its own one (a lost or never
 * delivered password). Its sessions and known browsers end and an unfinished second factor with its recovery codes is
 * removed. An account with an own password is never changed (D-64: no replacement, no takeover); the database refuses
 * it too (restrictive row rules of change file 0060).</li>
 * </ul>
 * Each use, refused ones included, is recorded in the platform log; no password is ever recorded or logged.
 */
public final class OperatorSetup {

    /** Who the platform log names for the command. */
    static final String ACTOR_NAME = "operator setup command";

    /** The outcome of one use. */
    public sealed interface Outcome {

        /** A new account; the one-time password is shown once. */
        record Created(UUID operator, String temporaryPassword) implements Outcome {
            @Override
            public String toString() {
                return "Created[operator=" + operator + ", password hidden]";
            }
        }

        /** A new one-time password for an unfinished account. */
        record Reissued(UUID operator, String temporaryPassword, int sessionsEnded) implements Outcome {
            @Override
            public String toString() {
                return "Reissued[operator=" + operator + ", sessionsEnded=" + sessionsEnded + ", password hidden]";
            }
        }

        /** Nothing changed; {@code reason} is a code, {@code message} says why for the administrator. */
        record Refused(String reason, String message) implements Outcome {
        }
    }

    private final Storage storage;
    private final AuditLog audit;
    private final PasswordHashing hashing;
    private final Clock clock;

    public OperatorSetup(Storage storage, AuditLog audit, PasswordHashing hashing, Clock clock) {
        this.storage = Objects.requireNonNull(storage, "storage");
        this.audit = Objects.requireNonNull(audit, "audit");
        this.hashing = Objects.requireNonNull(hashing, "hashing");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** A name of 1 to 200 characters without control characters, after trimming; otherwise {@code null}. */
    public static String validName(String typed) {
        if (typed == null) {
            return null;
        }
        String name = typed.strip();
        return name.isEmpty() || name.length() > 200 || name.chars().anyMatch(Character::isISOControl) ? null : name;
    }

    /** A new operator account with a one-time password; refused when the address has an account already. */
    public Outcome create(EmailAddress email, String name) {
        Objects.requireNonNull(email, "email");
        String checkedName = validName(name);
        if (checkedName == null) {
            throw new IllegalArgumentException("invalid operator name");
        }
        String password = TemporaryPassword.generate();
        String hash = hashing.hash(password);
        Instant now = now();
        return storage.inPlatform(Access.READ_WRITE, s -> {
            Optional<Row> existing = s.queryOne("SELECT id FROM app.operator_account WHERE email = ?", email.value());
            if (existing.isPresent()) {
                return refuse(s, existing.get().getUuid("id"), "account_exists", "an operator account with this"
                        + " e-mail address exists already; use --action=reissue while it has no own password");
            }
            UUID operator = UUID.randomUUID();
            s.update("INSERT INTO app.operator_account (id, email, name, state, password_hash, created_at,"
                    + " completed_at, revision, password_change_required) VALUES (?, ?, ?, 'active', ?, ?, ?, 1, true)",
                    operator, email.value(), checkedName, hash, now, now);
            TreeMap<String, String> details = new TreeMap<>();
            details.put("password_change_required", "true");
            audit.recordInPlatform(s, new AuditRecord(null, ActorKind.SYSTEM, null, ACTOR_NAME, null,
                    "operator.created", AuditResult.SUCCESS, "operator", operator, checkedName, details));
            return new Outcome.Created(operator, password);
        });
    }

    /** A new one-time password for an account that still has its one-time password. */
    public Outcome reissue(EmailAddress email) {
        Objects.requireNonNull(email, "email");
        String password = TemporaryPassword.generate();
        String hash = hashing.hash(password);
        Instant now = now();
        return storage.inPlatform(Access.READ_WRITE, s -> {
            Optional<Row> account = s.queryOne("SELECT id, name, password_change_required FROM app.operator_account"
                    + " WHERE email = ?", email.value());
            if (account.isEmpty()) {
                return refuse(s, null, "unknown_account", "no operator account has this e-mail address");
            }
            UUID operator = account.get().getUuid("id");
            if (!Boolean.TRUE.equals(account.get().getBoolean("password_change_required"))) {
                return refuse(s, operator, "own_password_set", "this operator has set an own password; the command"
                        + " never changes an account in use (D-64)");
            }
            // The row rule lets this account see the row for update only while it has the one-time password.
            if (s.queryOne("SELECT id FROM app.operator_account WHERE id = ? AND password_change_required FOR UPDATE",
                    operator).isEmpty()) {
                return refuse(s, operator, "own_password_set", "this operator has just set an own password");
            }
            s.update("UPDATE app.operator_account SET password_hash = ?, revision = revision + 1"
                    + " WHERE id = ? AND password_change_required", hash, operator);
            int sessions = s.update("UPDATE app.operator_session SET ended_at = greatest(?, started_at), end_reason = ?"
                    + " WHERE operator_id = ? AND ended_at IS NULL", now, "password_reissued", operator);
            s.update("UPDATE app.operator_known_browser SET ended_at = greatest(?, started_at), end_reason = ?"
                    + " WHERE operator_id = ? AND ended_at IS NULL", now, "password_reissued", operator);
            int codes = s.update("DELETE FROM app.operator_recovery_code WHERE operator_id = ?", operator);
            int factors = s.update("DELETE FROM app.operator_second_factor WHERE operator_id = ?", operator);
            TreeMap<String, String> details = new TreeMap<>();
            details.put("sessions_ended", Integer.toString(sessions));
            details.put("second_factor_removed", Boolean.toString(factors > 0));
            details.put("recovery_codes_removed", Integer.toString(codes));
            audit.recordInPlatform(s, new AuditRecord(null, ActorKind.SYSTEM, null, ACTOR_NAME, null,
                    "operator.password_reissued", AuditResult.SUCCESS, "operator", operator,
                    account.get().getString("name"), details));
            return new Outcome.Reissued(operator, password, sessions);
        });
    }

    private Outcome refuse(StorageSession s, UUID operator, String reason, String message) {
        TreeMap<String, String> details = new TreeMap<>();
        details.put("reason", reason);
        audit.recordInPlatform(s, new AuditRecord(null, ActorKind.SYSTEM, null, ACTOR_NAME, null,
                "operator.setup_refused", AuditResult.REFUSED, operator == null ? null : "operator", operator, null,
                details));
        return new Outcome.Refused(reason, message);
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
