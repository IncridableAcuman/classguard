package uz.classguard.identity.internal.session;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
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
 * Own sessions and forced sign-out (D-184, FR-IAM-004):
 * <ul>
 * <li>a user or Platform Operator sees the own open sessions (not ended, within 30 minutes of activity and 12 hours),
 * with start, last activity, network address and browser; the current one is marked;</li>
 * <li>ends one own session, or every own session but the current one;</li>
 * <li>a user with {@code user.manage} ends every session of another user of the organization without disabling the
 * account; for the own account the current session stays.</li>
 * </ul>
 * Each change and its audit record are one transaction; a session that is already ended changes nothing and writes no
 * record. A user never sees or ends another user's session through the own routes (the statements filter by the
 * signed-in account, and the row rules by the organization).
 */
public final class OwnSessions {

    /** One open session as the console shows it. */
    public record OpenSession(UUID id, Instant startedAt, Instant lastActivityAt, String networkAddress,
            String browser, boolean current) {
    }

    /** Result of a forced sign-out. */
    public sealed interface ForcedEnd {
        record Ended(int sessions) implements ForcedEnd {
        }

        record NotFound() implements ForcedEnd {
        }
    }

    /** Decides whether the actor may act on the target user (delegated administration, D-187); 404 when not. */
    @FunctionalInterface
    public interface Reach {
        boolean manageable(StorageSession s, ConsolePrincipal actor, UUID target);

        /** Until scoped administration exists: every user of the own organization. */
        Reach ORGANIZATION = (s, actor, target) -> true;
    }

    private final Storage storage;
    private final AuditLog audit;
    private final Clock clock;
    private final Reach reach;

    public OwnSessions(Storage storage, AuditLog audit, Clock clock, Reach reach) {
        this.storage = storage;
        this.audit = audit;
        this.clock = clock;
        this.reach = reach;
    }

    public List<OpenSession> list(ConsolePrincipal me) {
        Instant now = now();
        Instant idleSince = now.minus(ConsoleSessions.IDLE);
        Instant limitSince = now.minus(ConsoleSessions.LIMIT);
        if (me.organization() == null) {
            return storage.inPlatform(Access.READ_ONLY, s -> s.query("SELECT id, started_at, last_activity_at,"
                    + " network_address, browser FROM app.operator_session WHERE operator_id = ? AND ended_at IS NULL"
                    + " AND last_activity_at > ? AND started_at > ? ORDER BY last_activity_at DESC, id",
                    me.actor(), idleSince, limitSince).stream().map(r -> open(r, me)).toList());
        }
        return storage.inOrganization(me.organization(), Access.READ_ONLY, s -> s.query("SELECT id, started_at,"
                + " last_activity_at, network_address, browser FROM app.user_session WHERE user_id = ?"
                + " AND ended_at IS NULL AND last_activity_at > ? AND started_at > ?"
                + " ORDER BY last_activity_at DESC, id", me.actor(), idleSince, limitSince)
                .stream().map(r -> open(r, me)).toList());
    }

    private static OpenSession open(Row r, ConsolePrincipal me) {
        UUID id = r.getUuid("id");
        return new OpenSession(id, r.getInstant("started_at"), r.getInstant("last_activity_at"),
                r.getString("network_address"), r.getString("browser"), id.equals(me.session()));
    }

    /** Ends one own session; {@code false} when no open own session has this id. */
    public boolean end(ConsolePrincipal me, UUID session, String requestId, String networkAddress) {
        TreeMap<String, String> details = new TreeMap<>();
        details.put("session_id", session.toString());
        details.put("current", Boolean.toString(session.equals(me.session())));
        return endOwn(me, " AND id = ?", new Object[] {session}, "session.ended", details, requestId,
                networkAddress) == 1;
    }

    /** Ends every own session but the current one; the number ended. */
    public int endOthers(ConsolePrincipal me, String requestId, String networkAddress) {
        return endOwn(me, " AND id <> ?", new Object[] {me.session()}, "session.others_ended", new TreeMap<>(),
                requestId, networkAddress);
    }

    private int endOwn(ConsolePrincipal me, String condition, Object[] values, String action,
            TreeMap<String, String> details, String requestId, String networkAddress) {
        boolean operator = me.organization() == null;
        String table = operator ? "app.operator_session" : "app.user_session";
        String owner = operator ? "operator_id" : "user_id";
        Object[] all = new Object[values.length + 3];
        all[0] = now();
        all[1] = "ended_by_user";
        all[2] = me.actor();
        System.arraycopy(values, 0, all, 3, values.length);
        String sql = "UPDATE " + table + " SET ended_at = greatest(?, started_at), end_reason = ? WHERE " + owner
                + " = ? AND ended_at IS NULL" + condition;
        if (operator) {
            return storage.inPlatform(Access.READ_WRITE, s -> {
                int ended = s.update(sql, all);
                if (ended > 0) {
                    details.put("sessions_ended", Integer.toString(ended));
                    audit.recordInPlatform(s, new AuditRecord(requestId, ActorKind.OPERATOR, me.actor(),
                            me.actorName(), networkAddress, action, AuditResult.SUCCESS, "operator", me.actor(), null,
                            details));
                }
                return ended;
            });
        }
        return storage.inOrganization(me.organization(), Access.READ_WRITE, s -> {
            int ended = s.update(sql, all);
            if (ended > 0) {
                details.put("sessions_ended", Integer.toString(ended));
                audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, me.actor(), me.actorName(),
                        networkAddress, action, AuditResult.SUCCESS, "user", me.actor(), null, details));
            }
            return ended;
        });
    }

    /**
     * Forced sign-out of a user of the actor's organization (D-184): every open session ends with the reason
     * {@code ended_by_administrator}; for the actor's own account the current session stays. The record is written
     * also when no session was open, so the action is visible.
     */
    public ForcedEnd endAllOf(ConsolePrincipal actor, UUID target, String requestId, String networkAddress) {
        if (actor.organization() == null || !actor.permissions().contains("user.manage")) {
            throw new IllegalStateException("forced sign-out: not a user with user.manage");
        }
        return storage.inOrganization(actor.organization(), Access.READ_WRITE, s -> {
            java.util.Optional<Row> user = s.queryOne("SELECT email FROM app.user_account WHERE id = ?", target);
            if (user.isEmpty() || !reach.manageable(s, actor, target)) {
                return new ForcedEnd.NotFound();
            }
            boolean self = target.equals(actor.actor());
            int ended = s.update("UPDATE app.user_session SET ended_at = greatest(?, started_at), end_reason = ?"
                    + " WHERE user_id = ? AND ended_at IS NULL AND id <> ?", now(), "ended_by_administrator", target,
                    self ? actor.session() : new UUID(0, 0));
            TreeMap<String, String> details = new TreeMap<>();
            details.put("sessions_ended", Integer.toString(ended));
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, actor.actor(),
                    actor.actorName(), networkAddress, "user.sessions_ended", AuditResult.SUCCESS, "user", target,
                    user.get().getString("email"), details));
            if (!self) {
                SecurityNotices.add(s, actor.organization(), java.util.List.of(target), SecurityNotices.SESSIONS_ENDED,
                        java.util.Map.of("by", actor.actorName() == null ? "" : actor.actorName()), now());
            }
            return new ForcedEnd.Ended(ended);
        });
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
