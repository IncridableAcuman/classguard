package uz.classguard.identity.internal.reset;

import java.time.Clock;
import java.time.Duration;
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
import uz.classguard.identity.internal.password.TemporaryPassword;
import uz.classguard.identity.internal.signin.SecondFactorReset;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;

/**
 * FR-IAM-009: an owner resets the password of another user of the own organization.
 * <ul>
 * <li><b>Start</b> ({@code user.manage}, "V" on the route): own account 409, an unknown or foreign account 404 (the
 * row rules hide it, FR-ORG-004/2). A newer reset replaces an open older one (criterion 1). The link (256 random bits)
 * is shown once and stored only as a hash; it is valid for 1 hour.</li>
 * <li><b>Completion</b> (no session, the link is the proof): password rule of FR-ORG-002/3; the second-factor code
 * ({@link ResetFactorCheck}); then, in one transaction with its audit record: new password hash, the reset ends, all
 * sessions of the user end (criterion 2) and the user's known browsers end (FR-IAM-003/6). State and factor are not
 * changed: a disabled user stays disabled (criterion 3).</li>
 * <li>A used, replaced, expired, unknown or malformed link gets the same refusal (criterion 1). Records contain no
 * link and no hash of it (criterion 5).</li>
 * <li>Both steps are ordinary changes: in the storage state they get 503 before any storage (FR-AUD-004/12).</li>
 * </ul>
 * <b>Criterion 4</b> ({@link PendingResets}): a reset within 7 days of a factor reset waits 24 hours; its one-time
 * password is shown at once and starts to work then. Only a user the actor may manage is reached (D-187).
 */
public class PasswordResets {

    static final Duration VALIDITY = Duration.ofHours(1);

    public sealed interface Start {
        /**
         * The new one-time password, for the answer only (shown once). {@code effectiveAt} is null when it works at
         * once, else the time it starts to work (FR-IAM-009/4: the factor was reset within 7 days).
         */
        record Started(UUID user, String temporaryPassword, Instant effectiveAt) implements Start {

            public Started(UUID user, String temporaryPassword) {
                this(user, temporaryPassword, null);
            }

            @Override
            public String toString() {
                return "Started[" + user + ", effectiveAt=" + effectiveAt + "]";
            }
        }

        /** Another reset of this account already waits; it must take effect or be stopped first. */
        record ResetWaiting() implements Start {
        }

        record Busy() implements Start {
        }

        record NotFound() implements Start {
        }

        record OwnAccount() implements Start {
        }
    }

    public sealed interface Completion {
        record Completed() implements Completion {
        }

        /** Every unusable link: one answer for all reasons. */
        record LinkRefused() implements Completion {
        }

        /** The code is wrong; nothing changes, the link stays valid until its end. */
        record FactorRefused() implements Completion {
        }

        /** The factor step cannot be made in this program (B-8); nothing changes. */
        record FactorNotAvailable() implements Completion {
        }

        record Busy() implements Completion {
        }
    }

    private final Storage storage;
    private final AuditLog audit;
    private final PasswordHashing hashing;
    private final PasswordGate gate;
    private final ResetFactorCheck factor;
    private final AuditStorageState storageState;
    private final Clock clock;
    private final SecondFactorReset.Reach reach;
    private final Delay delay;

    /** Decides whether a password reset waits (FR-IAM-009/4); implemented by {@link PendingResets}. */
    @FunctionalInterface
    public interface Delay {
        /**
         * Answers null to reset at once, or the time the reset takes effect (it is then kept with the hash of the
         * one-time password); throws {@link SecondFactorReset.Waiting} when another reset already waits.
         */
        Instant delayed(StorageSession s, ConsolePrincipal owner, UUID user, String hash, String reason, Instant now);

        Delay NONE = (s, owner, user, hash, reason, now) -> null;
    }

    /** Without reach (D-187) and delay: tests of the reset itself. */
    public PasswordResets(Storage storage, AuditLog audit, PasswordHashing hashing, PasswordGate gate,
            ResetFactorCheck factor, AuditStorageState storageState, Clock clock) {
        this(storage, audit, hashing, gate, factor, storageState, clock, (s, actor, target) -> true, Delay.NONE);
    }

    public PasswordResets(Storage storage, AuditLog audit, PasswordHashing hashing, PasswordGate gate,
            ResetFactorCheck factor, AuditStorageState storageState, Clock clock, SecondFactorReset.Reach reach,
            Delay delay) {
        this.reach = reach;
        this.delay = delay;
        this.storage = storage;
        this.audit = audit;
        this.hashing = hashing;
        this.gate = gate;
        this.factor = factor;
        this.storageState = storageState;
        this.clock = clock;
    }

    /**
     * PO decision 2026-12-26: the administrator gives the user a new one-time password instead of a link. In one
     * transaction with its record ({@code user.password_reset}, with the reason, never the password): the new hash,
     * {@code password_change_required}, an open reset link of the user ends, and every session and known browser of the
     * user ends. State and second factor stay: a disabled user stays disabled.
     */
    public Start start(ConsolePrincipal owner, UUID userId, String reason, String requestId, String networkAddress) {
        if (owner == null || owner.organization() == null || !owner.permissions().contains("user.manage")) {
            throw new IllegalStateException("password reset: not an owner of an organization");
        }
        String checkedReason = reason(reason);
        if (owner.actor().equals(userId)) {
            return new Start.OwnAccount();
        }
        storageState.refuseOrdinaryChange();
        String temporary = TemporaryPassword.generate();
        String hash;
        try {
            hash = gate.run(() -> hashing.hash(temporary));
        } catch (PasswordGate.Overloaded e) {
            return new Start.Busy();
        }
        Instant now = now();
        return storage.inOrganization(owner.organization(), Access.READ_WRITE, s -> {
            Optional<Row> user = s.queryOne("SELECT id, email FROM app.user_account WHERE id = ? FOR UPDATE",
                    userId);
            // D-187: only a user the actor may manage; others are answered like an unknown one.
            if (user.isEmpty() || !reach.manageable(s, owner, userId)) {
                return new Start.NotFound();
            }
            Instant effective;
            try {
                effective = delay.delayed(s, owner, userId, hash, checkedReason, now);
            } catch (SecondFactorReset.Waiting w) {
                return new Start.ResetWaiting();
            }
            if (effective != null) {
                return new Start.Started(userId, temporary, effective);
            }
            TreeMap<String, String> details = apply(s, userId, hash, now);
            details.put("reason", checkedReason);
            details.put("one_time_password", "issued");
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, owner.actor(),
                    owner.actorName(), networkAddress, "user.password_reset", AuditResult.SUCCESS, "user",
                    userId, user.get().getString("email"), details));
            return new Start.Started(userId, temporary);
        });
    }

    /**
     * The effect of an administrator's password reset, at once or when a delayed one becomes due: the new hash,
     * {@code password_change_required}, the time for FR-IAM-009/4, an open reset link ends, and every session and
     * known browser of the user ends. Answers the audit details.
     */
    public static TreeMap<String, String> apply(StorageSession s, UUID userId, String hash, Instant now) {
        s.update("UPDATE app.user_account SET password_hash = ?, password_change_required = true,"
                + " password_reset_at = ?, revision = revision + 1 WHERE id = ?", hash, now, userId);
        int links = s.update("UPDATE app.password_reset SET state = 'replaced', ended_at = ?"
                + " WHERE user_id = ? AND state = 'open'", now, userId);
        int sessions = s.update("UPDATE app.user_session SET ended_at = greatest(?, started_at),"
                + " end_reason = 'password_reset' WHERE user_id = ? AND ended_at IS NULL", now, userId);
        int browsers = s.update("UPDATE app.user_known_browser SET ended_at = greatest(?, started_at),"
                + " end_reason = 'password_reset' WHERE user_id = ? AND ended_at IS NULL", now, userId);
        TreeMap<String, String> details = new TreeMap<>();
        details.put("links_ended", Integer.toString(links));
        details.put("sessions_ended", Integer.toString(sessions));
        details.put("known_browsers_ended", Integer.toString(browsers));
        return details;
    }

    public Completion complete(String link, String newPassword, String factorCode, String requestId,
            String networkAddress) {
        Optional<ResetToken> token = ResetToken.parse(link);
        if (!PasswordRule.acceptable(newPassword)) {
            throw new InvalidInput("newPassword");
        }
        // D-181: the code is needed only when the user has a confirmed factor; the check refuses a missing one.
        if (factorCode != null && factorCode.length() > 64) {
            throw new InvalidInput("factorCode");
        }
        String code = factorCode == null || factorCode.isBlank() ? null : factorCode;
        storageState.refuseOrdinaryChange();
        if (token.isEmpty()) {
            return new Completion.LinkRefused();
        }
        Instant now = now();
        Optional<Row> found = storage.inPlatform(Access.READ_ONLY,
                s -> s.queryOne("SELECT * FROM lookup.password_reset(?)", token.get().hash()));
        if (found.isEmpty() || !usable(found.get().getString("state"), found.get().getInstant("expires_at"), now)) {
            return new Completion.LinkRefused();
        }
        OrganizationId organization = new OrganizationId(found.get().getUuid("organization_id"));
        UUID resetId = found.get().getUuid("reset_id");
        String hash;
        try {
            hash = gate.run(() -> hashing.hash(newPassword));
        } catch (PasswordGate.Overloaded e) {
            return new Completion.Busy();
        }
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Optional<Row> reset = s.queryOne("SELECT user_id, state, expires_at FROM app.password_reset"
                    + " WHERE id = ? FOR UPDATE", resetId);
            if (reset.isEmpty() || !usable(reset.get().getString("state"), reset.get().getInstant("expires_at"),
                    now)) {
                return new Completion.LinkRefused();
            }
            UUID user = reset.get().getUuid("user_id");
            Row account = s.queryOne("SELECT name, email FROM app.user_account WHERE id = ? FOR UPDATE", user)
                    .orElseThrow(() -> new IllegalStateException("password reset without its user"));
            switch (factor.check(s, organization, user, code)) {
                case VERIFIED -> {
                }
                case REFUSED -> {
                    return new Completion.FactorRefused();
                }
                case NOT_AVAILABLE -> {
                    return new Completion.FactorNotAvailable();
                }
            }
            changed(s.update("UPDATE app.user_account SET password_hash = ?, revision = revision + 1 WHERE id = ?",
                    hash, user));
            changed(s.update("UPDATE app.password_reset SET state = 'completed', ended_at = ? WHERE id = ?"
                    + " AND state = 'open'", now, resetId));
            int sessions = s.update("UPDATE app.user_session SET ended_at = greatest(?, started_at), end_reason = ?"
                    + " WHERE user_id = ? AND ended_at IS NULL", now, "password_reset", user);
            int browsers = s.update("UPDATE app.user_known_browser SET ended_at = greatest(?, started_at),"
                    + " end_reason = ? WHERE user_id = ? AND ended_at IS NULL", now, "password_reset", user);
            TreeMap<String, String> details = new TreeMap<>();
            details.put("reset_id", resetId.toString());
            details.put("sessions_ended", Integer.toString(sessions));
            details.put("known_browsers_ended", Integer.toString(browsers));
            details.put("end_reason", "password_reset");
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, user,
                    account.getString("name"), networkAddress, "user.password_reset_completed", AuditResult.SUCCESS,
                    "user", user, account.getString("email"), details));
            SecurityNotices.add(s, organization, java.util.List.of(user), SecurityNotices.PASSWORD_CHANGED,
                    java.util.Map.of("by", "password_reset"), now);
            return new Completion.Completed();
        });
    }

    static boolean usable(String state, Instant expiresAt, Instant now) {
        return "open".equals(state) && expiresAt != null && now.isBefore(expiresAt);
    }

    static String reason(String value) {
        if (value == null || value.isBlank() || value.length() > 500) {
            throw new InvalidInput("reason");
        }
        for (int i = 0; i < value.length(); i++) {
            if (Character.isISOControl(value.charAt(i))) {
                throw new InvalidInput("reason");
            }
        }
        return value;
    }

    private static void changed(int rows) {
        if (rows != 1) {
            throw new IllegalStateException("password reset: " + rows + " rows changed");
        }
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
