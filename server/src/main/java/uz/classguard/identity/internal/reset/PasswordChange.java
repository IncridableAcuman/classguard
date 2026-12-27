package uz.classguard.identity.internal.reset;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import uz.classguard.identity.internal.notice.SecurityNotices;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.identity.internal.password.PasswordGate;
import uz.classguard.identity.internal.password.PasswordHashing;
import uz.classguard.identity.internal.password.PasswordRule;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;

/**
 * {@code PUT /api/v1/me/password} (SRS §6.1, Session and "V"): a signed-in user or Platform Operator changes the own
 * password.
 * <ul>
 * <li>The current password is checked, then the new one is hashed, both under the shared password gate (overload
 * 503). The new password follows the rule of FR-ORG-002/3.</li>
 * <li>In one transaction with its audit record: the stored hash is checked again under a row lock (a parallel change
 * wins, this one is refused), the new hash is stored, <b>all</b> sessions of the account end, also the present one
 * (FR-IAM-004/3), and its known browsers end (FR-IAM-003/6), with the reason {@code password_changed}.</li>
 * <li>Users are recorded in the organization log, operators in the platform log; no password or hash.</li>
 * <li>An ordinary change: 503 in the storage state (FR-AUD-004/12).</li>
 * </ul>
 */
public class PasswordChange {

    public sealed interface Result {
        record Changed(int sessionsEnded) implements Result {
        }

        record WrongCurrentPassword() implements Result {
        }

        record Busy() implements Result {
        }

        /** The first change, but the account has an own password already. */
        record NotRequired() implements Result {
        }
    }

    private final Storage storage;
    private final AuditLog audit;
    private final PasswordHashing hashing;
    private final PasswordGate gate;
    private final AuditStorageState storageState;
    private final Clock clock;

    public PasswordChange(Storage storage, AuditLog audit, PasswordHashing hashing, PasswordGate gate,
            AuditStorageState storageState, Clock clock) {
        this.storage = storage;
        this.audit = audit;
        this.hashing = hashing;
        this.gate = gate;
        this.storageState = storageState;
        this.clock = clock;
    }

    public Result change(ConsolePrincipal principal, String currentPassword, String newPassword, String requestId,
            String networkAddress) {
        if (principal == null || principal.actor() == null) {
            throw new IllegalStateException("password change without a session");
        }
        if (currentPassword == null || currentPassword.isEmpty() || currentPassword.length() > 1024) {
            throw new InvalidInput("currentPassword");
        }
        if (!PasswordRule.acceptable(newPassword)) {
            throw new InvalidInput("newPassword");
        }
        storageState.refuseOrdinaryChange();
        boolean operator = principal.organization() == null;
        String table = operator ? "app.operator_account" : "app.user_account";
        Optional<String> stored = operator
                ? storage.inPlatform(Access.READ_ONLY, s -> storedHash(s, table, principal.actor(), false))
                : storage.inOrganization(principal.organization(), Access.READ_ONLY,
                        s -> storedHash(s, table, principal.actor(), false));
        if (stored.isEmpty()) {
            throw new IllegalStateException("password change: account of the session not found");
        }
        String newHash;
        try {
            if (!gate.run(() -> hashing.matches(currentPassword, stored.get()))) {
                return new Result.WrongCurrentPassword();
            }
            newHash = gate.run(() -> hashing.hash(newPassword));
        } catch (PasswordGate.Overloaded e) {
            return new Result.Busy();
        }
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        return operator
                ? storage.inPlatform(Access.READ_WRITE,
                        s -> store(s, principal, stored.get(), newHash, now, requestId, networkAddress, true))
                : storage.inOrganization(principal.organization(), Access.READ_WRITE,
                        s -> store(s, principal, stored.get(), newHash, now, requestId, networkAddress, false));
    }

    private Result store(StorageSession s, ConsolePrincipal principal, String checkedHash, String newHash, Instant now,
            String requestId, String networkAddress, boolean operator) {
        String table = operator ? "app.operator_account" : "app.user_account";
        UUID actor = principal.actor();
        Optional<String> locked = storedHash(s, table, actor, true);
        if (locked.isEmpty() || !locked.get().equals(checkedHash)) {
            // Changed in parallel since the check: the current password given here is no longer proven.
            return new Result.WrongCurrentPassword();
        }
        int changed = s.update("UPDATE " + table + " SET password_hash = ?, revision = revision + 1 WHERE id = ?",
                newHash, actor);
        if (changed != 1) {
            throw new IllegalStateException("password change: " + changed + " rows changed");
        }
        String owner = operator ? "operator_id" : "user_id";
        int sessions = s.update("UPDATE " + (operator ? "app.operator_session" : "app.user_session")
                + " SET ended_at = greatest(?, started_at), end_reason = ? WHERE " + owner
                + " = ? AND ended_at IS NULL", now, "password_changed", actor);
        int browsers = s.update("UPDATE " + (operator ? "app.operator_known_browser" : "app.user_known_browser")
                + " SET ended_at = greatest(?, started_at), end_reason = ? WHERE " + owner
                + " = ? AND ended_at IS NULL", now, "password_changed", actor);
        TreeMap<String, String> details = new TreeMap<>();
        details.put("sessions_ended", Integer.toString(sessions));
        details.put("known_browsers_ended", Integer.toString(browsers));
        details.put("end_reason", "password_changed");
        if (operator) {
            audit.recordInPlatform(s, new AuditRecord(requestId, ActorKind.OPERATOR, actor, principal.actorName(),
                    networkAddress, "operator.password_changed", AuditResult.SUCCESS, "operator", actor, null,
                    details));
        } else {
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, actor, principal.actorName(),
                    networkAddress, "user.password_changed", AuditResult.SUCCESS, "user", actor, null, details));
            SecurityNotices.add(s, principal.organization(), java.util.List.of(actor), SecurityNotices.PASSWORD_CHANGED,
                    java.util.Map.of(), now);
        }
        return new Result.Changed(sessions);
    }

    /**
     * {@code PUT /api/v1/me/initial-password} (PO decision 2026-12-26): a user who signed in with the administrator's
     * one-time password sets an own one. Needs the one-time password again and a new password that differs from it;
     * clears {@code password_change_required}. This session stays (it was opened with the second factor); every other
     * session of the account ends. Recorded as {@code user.password_set}, with a security notice. D-246: the same for a
     * Platform Operator made by the operator setup command, recorded as {@code operator.password_set} in the platform
     * log.
     */
    public Result initial(ConsolePrincipal principal, String currentPassword, String newPassword, String requestId,
            String networkAddress) {
        if (principal == null || principal.actor() == null) {
            throw new IllegalStateException("first password change without a session");
        }
        if (currentPassword == null || currentPassword.isEmpty() || currentPassword.length() > 1024) {
            throw new InvalidInput("currentPassword");
        }
        if (!PasswordRule.acceptable(newPassword) || newPassword.equals(currentPassword)) {
            throw new InvalidInput("newPassword");
        }
        storageState.refuseOrdinaryChange();
        boolean operator = principal.organization() == null;
        String table = operator ? "app.operator_account" : "app.user_account";
        String query = "SELECT password_hash, password_change_required FROM " + table + " WHERE id = ?";
        Optional<Row> stored = operator
                ? storage.inPlatform(Access.READ_ONLY, s -> s.queryOne(query, principal.actor()))
                : storage.inOrganization(principal.organization(), Access.READ_ONLY,
                        s -> s.queryOne(query, principal.actor()));
        if (stored.isEmpty()) {
            throw new IllegalStateException("first password change: account of the session not found");
        }
        if (!Boolean.TRUE.equals(stored.get().getBoolean("password_change_required"))) {
            return new Result.NotRequired();
        }
        String checkedHash = stored.get().getString("password_hash");
        String newHash;
        try {
            if (!gate.run(() -> hashing.matches(currentPassword, checkedHash))) {
                return new Result.WrongCurrentPassword();
            }
            newHash = gate.run(() -> hashing.hash(newPassword));
        } catch (PasswordGate.Overloaded e) {
            return new Result.Busy();
        }
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        if (operator) {
            return storage.inPlatform(Access.READ_WRITE,
                    s -> storeInitialOperator(s, principal, checkedHash, newHash, now, requestId, networkAddress));
        }
        return storage.inOrganization(principal.organization(), Access.READ_WRITE, s -> {
            Optional<String> locked = storedHash(s, "app.user_account", principal.actor(), true);
            if (locked.isEmpty() || !locked.get().equals(checkedHash)) {
                return new Result.WrongCurrentPassword();
            }
            int changed = s.update("UPDATE app.user_account SET password_hash = ?, password_change_required = false,"
                    + " revision = revision + 1 WHERE id = ? AND password_change_required", newHash, principal.actor());
            if (changed != 1) {
                return new Result.NotRequired();
            }
            int sessions = s.update("UPDATE app.user_session SET ended_at = greatest(?, started_at), end_reason = ?"
                    + " WHERE user_id = ? AND id <> ? AND ended_at IS NULL", now, "password_changed",
                    principal.actor(), principal.session());
            TreeMap<String, String> details = new TreeMap<>();
            details.put("sessions_ended", Integer.toString(sessions));
            details.put("end_reason", "password_changed");
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, principal.actor(),
                    principal.actorName(), networkAddress, "user.password_set", AuditResult.SUCCESS, "user",
                    principal.actor(), null, details));
            SecurityNotices.add(s, principal.organization(), java.util.List.of(principal.actor()),
                    SecurityNotices.PASSWORD_CHANGED, java.util.Map.of(), now);
            return new Result.Changed(sessions);
        });
    }

    /** D-246: the first own password of an operator; the same steps as for a user, in the platform log. */
    private Result storeInitialOperator(StorageSession s, ConsolePrincipal principal, String checkedHash,
            String newHash, Instant now, String requestId, String networkAddress) {
        UUID actor = principal.actor();
        Optional<String> locked = storedHash(s, "app.operator_account", actor, true);
        if (locked.isEmpty() || !locked.get().equals(checkedHash)) {
            return new Result.WrongCurrentPassword();
        }
        int changed = s.update("UPDATE app.operator_account SET password_hash = ?, password_change_required = false,"
                + " revision = revision + 1 WHERE id = ? AND password_change_required", newHash, actor);
        if (changed != 1) {
            return new Result.NotRequired();
        }
        int sessions = s.update("UPDATE app.operator_session SET ended_at = greatest(?, started_at), end_reason = ?"
                + " WHERE operator_id = ? AND id <> ? AND ended_at IS NULL", now, "password_changed", actor,
                principal.session());
        TreeMap<String, String> details = new TreeMap<>();
        details.put("sessions_ended", Integer.toString(sessions));
        details.put("end_reason", "password_changed");
        audit.recordInPlatform(s, new AuditRecord(requestId, ActorKind.OPERATOR, actor, principal.actorName(),
                networkAddress, "operator.password_set", AuditResult.SUCCESS, "operator", actor, null, details));
        return new Result.Changed(sessions);
    }

    /** Fixed table names only; the identity is a placeholder. */
    private static Optional<String> storedHash(StorageSession s, String table, UUID id, boolean lock) {
        return s.queryOne("SELECT password_hash FROM " + table + " WHERE id = ?" + (lock ? " FOR UPDATE" : ""), id)
                .map(r -> r.getString("password_hash"));
    }
}
