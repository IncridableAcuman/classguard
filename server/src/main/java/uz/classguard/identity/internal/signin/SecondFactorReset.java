package uz.classguard.identity.internal.signin;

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
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;

/**
 * Owner reset of another user's second factor (FR-IAM-006/1, D-181 Q7): factor and recovery codes are removed, every
 * session and known browser of the user ends (FR-IAM-004/3, FR-IAM-003/6), and the time is kept for FR-IAM-009/4 (a
 * factor reset within 7 days of a password reset waits 24 hours, see {@link Delay}). The
 * user registers a new factor at the next sign-in. The own account is refused (409), like the password reset; a user
 * outside the actor's reach or organization is 404.
 */
public final class SecondFactorReset {

    /** Decides whether the actor may act on the target user (D-187). */
    @FunctionalInterface
    public interface Reach {
        boolean manageable(StorageSession s, ConsolePrincipal actor, UUID target);
    }

    public sealed interface Result {
        record Reset() implements Result {
        }

        record NotFound() implements Result {
        }

        record OwnAccount() implements Result {
        }

        /** FR-IAM-009/4: the password was reset within 7 days, so this reset takes effect at {@code effectiveAt}. */
        record Delayed(Instant effectiveAt) implements Result {
        }

        /** Another reset of this account already waits; it must take effect or be stopped first. */
        record ResetWaiting() implements Result {
        }
    }

    /** Decides whether the reset waits (FR-IAM-009/4); implemented by the pending resets. */
    @FunctionalInterface
    public interface Delay {
        /** Answers null to reset at once, the time the reset takes effect, or throws {@link Waiting}. */
        Instant delayed(StorageSession s, ConsolePrincipal actor, UUID target, String reason, Instant now);

        Delay NONE = (s, actor, target, reason, now) -> null;
    }

    /** Thrown by a {@link Delay} when another reset of the account already waits. */
    public static final class Waiting extends RuntimeException {
        private static final long serialVersionUID = 1L;

        public Waiting() {
            super("a reset already waits", null, false, false);
        }
    }

    private final Storage storage;
    private final AuditLog audit;
    private final SecondFactors factors;
    private final Clock clock;
    private final Reach reach;
    private final Delay delay;

    public SecondFactorReset(Storage storage, AuditLog audit, SecondFactors factors, Clock clock, Reach reach) {
        this(storage, audit, factors, clock, reach, Delay.NONE);
    }

    public SecondFactorReset(Storage storage, AuditLog audit, SecondFactors factors, Clock clock, Reach reach,
            Delay delay) {
        this.storage = storage;
        this.audit = audit;
        this.factors = factors;
        this.clock = clock;
        this.reach = reach;
        this.delay = delay;
    }

    public Result reset(ConsolePrincipal actor, UUID target, String reason, String requestId, String networkAddress) {
        if (actor.organization() == null || !actor.permissions().contains("user.manage")) {
            throw new IllegalStateException("factor reset: not a user with user.manage");
        }
        if (target.equals(actor.actor())) {
            return new Result.OwnAccount();
        }
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        return storage.inOrganization(actor.organization(), Access.READ_WRITE, s -> {
            Optional<Row> user = s.queryOne("SELECT email FROM app.user_account WHERE id = ? FOR UPDATE", target);
            if (user.isEmpty() || !reach.manageable(s, actor, target)) {
                return new Result.NotFound();
            }
            Instant effective;
            try {
                effective = delay.delayed(s, actor, target, reason, now);
            } catch (Waiting w) {
                return new Result.ResetWaiting();
            }
            if (effective != null) {
                return new Result.Delayed(effective);
            }
            TreeMap<String, String> details = apply(s, factors, actor.organization(), target, now);
            if (reason != null && !reason.isBlank()) {
                details.put("reason", reason.length() > 500 ? reason.substring(0, 500) : reason);
            }
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, actor.actor(),
                    actor.actorName(), networkAddress, "user.factor_reset", AuditResult.SUCCESS, "user", target,
                    user.get().getString("email"), details));
            SecurityNotices.add(s, actor.organization(), java.util.List.of(target),
                    SecurityNotices.FACTOR_RESET,
                    java.util.Map.of("by", actor.actorName() == null ? "" : actor.actorName()), now);
            return new Result.Reset();
        });
    }

    /**
     * The effect of a factor reset, at once or when a delayed one becomes due: factor and recovery codes go, the time
     * is kept for FR-IAM-009/4, and every session and known browser of the user ends. Answers the audit details.
     */
    public static TreeMap<String, String> apply(StorageSession s, SecondFactors factors,
            uz.classguard.platform.api.OrganizationId organization, UUID target, Instant now) {
        int removed = factors.remove(s, new SecondFactors.Account(organization, target));
        s.update("UPDATE app.user_account SET factor_reset_at = ? WHERE id = ?", now, target);
        int sessions = s.update("UPDATE app.user_session SET ended_at = greatest(?, started_at), end_reason = ?"
                + " WHERE user_id = ? AND ended_at IS NULL", now, "factor_reset", target);
        int browsers = s.update("UPDATE app.user_known_browser SET ended_at = greatest(?, started_at),"
                + " end_reason = ? WHERE user_id = ? AND ended_at IS NULL", now, "factor_reset", target);
        TreeMap<String, String> details = new TreeMap<>();
        details.put("factor_removed", Boolean.toString(removed > 0));
        details.put("sessions_ended", Integer.toString(sessions));
        details.put("known_browsers_ended", Integer.toString(browsers));
        return details;
    }
}
