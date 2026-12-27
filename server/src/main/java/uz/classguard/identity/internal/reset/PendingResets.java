package uz.classguard.identity.internal.reset;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.identity.internal.notice.SecurityNotices;
import uz.classguard.identity.internal.signin.SecondFactorReset;
import uz.classguard.identity.internal.signin.SecondFactors;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;

/**
 * FR-IAM-009 criterion 4 (map 1.11): when the password and the second factor of one account are reset within
 * {@link #RECENT}, the second reset takes effect only after {@link #WAIT}. Without it one owner could take over the
 * account of another by resetting both.
 * <ul>
 * <li>A password reset within 7 days of a factor reset, or a factor reset within 7 days of a password reset, is kept
 * as waiting (a password reset with the hash of its one-time password, shown once at once); audited
 * ({@code user.password_reset_waiting}, {@code user.factor_reset_waiting}); the user and every active owner get the
 * notice {@code reset_waiting}. At most one reset waits per account: another one is refused (409). A waiting
 * password reset ends the user's sessions at once (Product Owner, 2026-12-27); a waiting factor reset ends nothing
 * before it takes effect.</li>
 * <li>The user, or anyone who may manage the user (D-187), sees it and may stop it ({@code user.pending_reset_stopped},
 * notice {@code reset_stopped}); once applied, it can no longer be stopped (409).</li>
 * <li>The job {@code pending_reset_apply} (every minute, one server at a time) applies due resets with the same
 * effect as an immediate one, recorded as {@code user.password_reset} / {@code user.factor_reset} with
 * {@code delayed=true}, and the usual notices.</li>
 * </ul>
 */
public final class PendingResets implements AutoCloseable {

    private static final Logger LOG = LoggerFactory.getLogger(PendingResets.class);
    public static final Duration RECENT = Duration.ofDays(7);
    public static final Duration WAIT = Duration.ofHours(24);
    static final String JOB = "pending_reset_apply";
    static final Duration EVERY = Duration.ofMinutes(1);
    static final Duration LOCK = Duration.ofMinutes(5);
    static final int BATCH = 100;

    /** A waiting reset as the console shows it; never the hash. */
    public record Pending(UUID id, String kind, Instant requestedAt, Instant effectiveAt, String requestedByName) {
    }

    public sealed interface Stop {
        record Stopped(String kind) implements Stop {
        }

        /** Nothing waits: none was started, or it has already taken effect. */
        record NotWaiting() implements Stop {
        }

        record NotFound() implements Stop {
        }
    }

    private final Storage storage;
    private final AuditLog audit;
    private final SecondFactors factors;
    private final SecondFactorReset.Reach reach;
    private final Clock clock;
    private final String instance = "server-" + UUID.randomUUID();
    private final ScheduledExecutorService runner;

    /** The job on its own thread every minute. */
    public static PendingResets started(Storage storage, AuditLog audit, SecondFactors factors,
            SecondFactorReset.Reach reach, Clock clock) {
        PendingResets resets = new PendingResets(storage, audit, factors, reach, clock, true);
        resets.runner.scheduleWithFixedDelay(resets::runSafely, EVERY.toSeconds(), EVERY.toSeconds(),
                TimeUnit.SECONDS);
        return resets;
    }

    /** The job only when {@link #runJob()} or {@link #applyDue} is called (tests). */
    public PendingResets(Storage storage, AuditLog audit, SecondFactors factors, SecondFactorReset.Reach reach,
            Clock clock) {
        this(storage, audit, factors, reach, clock, false);
    }

    private PendingResets(Storage storage, AuditLog audit, SecondFactors factors, SecondFactorReset.Reach reach,
            Clock clock, boolean ownThread) {
        this.storage = storage;
        this.audit = audit;
        this.factors = factors;
        this.reach = reach;
        this.clock = clock;
        this.runner = ownThread ? Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "classguard-pending-resets");
            thread.setDaemon(true);
            return thread;
        }) : null;
    }

    @Override
    public void close() {
        if (runner != null) {
            runner.shutdownNow();
        }
    }

    // ---------------------------------------------------------------- the delay

    /** {@link PasswordResets.Delay}: a password reset waits when the factor was reset within 7 days. */
    public Instant delayPassword(StorageSession s, ConsolePrincipal owner, UUID user, String hash, String reason,
            Instant now) {
        return delay(s, owner, user, "password", hash, reason, now);
    }

    /** {@link SecondFactorReset.Delay}: a factor reset waits when the password was reset within 7 days. */
    public Instant delayFactor(StorageSession s, ConsolePrincipal owner, UUID user, String reason, Instant now) {
        return delay(s, owner, user, "factor", null, reason, now);
    }

    private Instant delay(StorageSession s, ConsolePrincipal owner, UUID user, String kind, String hash, String reason,
            Instant now) {
        if (s.queryOne("SELECT 1 AS one FROM app.pending_reset WHERE user_id = ? AND state = 'waiting'", user)
                .isPresent()) {
            throw new SecondFactorReset.Waiting();
        }
        String other = "password".equals(kind) ? "factor_reset_at" : "password_reset_at";
        Optional<Row> account = s.queryOne("SELECT " + other + " AS at, email FROM app.user_account WHERE id = ?",
                user);
        Instant last = account.map(r -> r.getInstant("at")).orElse(null);
        if (last == null || !last.isAfter(now.minus(RECENT))) {
            return null;
        }
        Instant effective = now.plus(WAIT);
        String email = account.get().getString("email");
        String checkedReason = reason == null || reason.isBlank() ? null
                : reason.length() > 500 ? reason.substring(0, 500) : reason;
        UUID id = UUID.randomUUID();
        s.update("INSERT INTO app.pending_reset (organization_id, id, user_id, kind, password_hash, requested_by,"
                + " requested_by_name, reason, requested_at, effective_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                owner.organization(), id, user, kind, hash, owner.actor(), cut(owner.actorName()), checkedReason, now,
                effective);
        TreeMap<String, String> details = new TreeMap<>();
        details.put("pending_reset_id", id.toString());
        details.put("effective_at", effective.toString());
        details.put("earlier_reset_at", last.toString());
        if (checkedReason != null) {
            details.put("reason", checkedReason);
        }
        if ("password".equals(kind)) {
            details.put("one_time_password", "issued");
            // PO 2026-12-27: a waiting password reset ends the user's sessions at once, so the user signs in again
            // and sees the waiting reset; the password itself changes only when the reset takes effect.
            int sessions = s.update("UPDATE app.user_session SET ended_at = greatest(?, started_at),"
                    + " end_reason = 'password_reset' WHERE user_id = ? AND ended_at IS NULL", now, user);
            details.put("sessions_ended", Integer.toString(sessions));
        }
        audit.recordInOrganization(s, new AuditRecord(uz.classguard.platform.api.RequestNumber.current(),
                ActorKind.USER, owner.actor(), owner.actorName(), null, "user." + kind + "_reset_waiting",
                AuditResult.SUCCESS, "user", user, email, details));
        tell(s, owner.organization(), user, SecurityNotices.RESET_WAITING, Map.of("kind", kind,
                "effective_at", effective.toString(), "by", owner.actorName() == null ? "" : owner.actorName(),
                "email", email == null ? "" : email), now);
        return effective;
    }

    // ---------------------------------------------------------------- seeing and stopping

    /**
     * The waiting reset of a user, for the user or anyone who may manage the user: empty when the actor may not see
     * the user (answered like an unknown one), else the reset or null when none waits.
     */
    public Optional<Optional<Pending>> waiting(ConsolePrincipal actor, UUID user) {
        if (actor.organization() == null) {
            return Optional.empty();
        }
        return storage.inOrganization(actor.organization(), Access.READ_ONLY, s -> {
            if (s.queryOne("SELECT 1 AS one FROM app.user_account WHERE id = ?", user).isEmpty()
                    || !allowed(s, actor, user)) {
                return Optional.<Optional<Pending>>empty();
            }
            return Optional.of(s.queryOne("SELECT id, kind, requested_at, effective_at, requested_by_name"
                    + " FROM app.pending_reset WHERE user_id = ? AND state = 'waiting'", user).map(r -> new Pending(
                            r.getUuid("id"), r.getString("kind"), r.getInstant("requested_at"),
                            r.getInstant("effective_at"), r.getString("requested_by_name"))));
        });
    }

    public Stop stop(ConsolePrincipal actor, UUID user, String requestId, String networkAddress) {
        if (actor.organization() == null) {
            return new Stop.NotFound();
        }
        Instant now = now();
        return storage.inOrganization(actor.organization(), Access.READ_WRITE, s -> {
            Optional<Row> account = s.queryOne("SELECT email FROM app.user_account WHERE id = ?", user);
            if (account.isEmpty() || !allowed(s, actor, user)) {
                return new Stop.NotFound();
            }
            Optional<Row> pending = s.queryOne("SELECT id, kind FROM app.pending_reset WHERE user_id = ?"
                    + " AND state = 'waiting' FOR UPDATE", user);
            if (pending.isEmpty()) {
                return new Stop.NotWaiting();
            }
            String kind = pending.get().getString("kind");
            s.update("UPDATE app.pending_reset SET state = 'stopped', finished_at = ?, finished_by_name = ?,"
                    + " password_hash = NULL WHERE id = ?", now, cut(actor.actorName()), pending.get().getUuid("id"));
            TreeMap<String, String> details = new TreeMap<>();
            details.put("pending_reset_id", pending.get().getUuid("id").toString());
            details.put("kind", kind);
            details.put("own_account", Boolean.toString(actor.actor().equals(user)));
            String email = account.get().getString("email");
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, actor.actor(),
                    actor.actorName(), networkAddress, "user.pending_reset_stopped", AuditResult.SUCCESS, "user",
                    user, email, details));
            tell(s, actor.organization(), user, SecurityNotices.RESET_STOPPED, Map.of("kind", kind,
                    "by", actor.actorName() == null ? "" : actor.actorName(), "email", email == null ? "" : email),
                    now);
            return new Stop.Stopped(kind);
        });
    }

    private boolean allowed(StorageSession s, ConsolePrincipal actor, UUID user) {
        return actor.actor().equals(user) || reach.manageable(s, actor, user);
    }

    // ---------------------------------------------------------------- the job

    private void runSafely() {
        try {
            runJob();
        } catch (RuntimeException e) {
            LOG.warn("pending resets failed: {}", e.getClass().getSimpleName());
        }
    }

    /** Runs the job once if it is due and not locked by another server; returns whether it ran. */
    public boolean runJob() {
        boolean claimed = storage.inPlatform(Access.READ_WRITE, s -> s.update("UPDATE app.job SET locked_until ="
                + " now() + ?::interval, locked_by = ?, last_started_at = now() WHERE name = ? AND next_start_at <="
                + " now() AND (locked_until IS NULL OR locked_until < now())", LOCK.toSeconds() + " seconds",
                instance, JOB) == 1);
        if (!claimed) {
            return false;
        }
        boolean failed = false;
        UUID after = null;
        while (true) {
            UUID from = after;
            List<Row> page = storage.inPlatform(Access.READ_ONLY,
                    s -> s.query("SELECT organization_id, state FROM lookup.organization_list(?, ?)", from, 200));
            for (Row r : page) {
                if (!"active".equals(r.getString("state"))) {
                    continue;
                }
                try {
                    applyDue(new OrganizationId(r.getUuid("organization_id")));
                } catch (RuntimeException e) {
                    failed = true;
                    LOG.warn("pending resets of an organization failed: {}", e.getClass().getSimpleName());
                }
            }
            if (page.size() < 200) {
                break;
            }
            after = page.get(page.size() - 1).getUuid("organization_id");
        }
        String result = failed ? "failed" : "success";
        storage.inPlatform(Access.READ_WRITE, s -> s.update("UPDATE app.job SET locked_until = NULL, locked_by = NULL,"
                + " last_finished_at = now(), last_result = ?, next_start_at = now() + ?::interval WHERE name = ?"
                + " AND locked_by = ?", result, EVERY.toSeconds() + " seconds", JOB, instance));
        return true;
    }

    /** Applies the due resets of one organization; answers how many. */
    public int applyDue(OrganizationId organization) {
        Instant now = now();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            List<Row> due = s.query("SELECT p.id, p.user_id, p.kind, p.password_hash, p.requested_by,"
                    + " p.requested_by_name, p.reason, u.email FROM app.pending_reset p JOIN app.user_account u"
                    + " ON u.id = p.user_id WHERE p.state = 'waiting' AND p.effective_at <= ?"
                    + " ORDER BY p.effective_at, p.id LIMIT " + BATCH + " FOR UPDATE OF p SKIP LOCKED", now);
            List<UUID> applied = new ArrayList<>();
            for (Row p : due) {
                UUID user = p.getUuid("user_id");
                String kind = p.getString("kind");
                String by = p.getString("requested_by_name");
                TreeMap<String, String> details = "password".equals(kind)
                        ? PasswordResets.apply(s, user, p.getString("password_hash"), now)
                        : SecondFactorReset.apply(s, factors, organization, user, now);
                s.update("UPDATE app.pending_reset SET state = 'applied', finished_at = ?, password_hash = NULL"
                        + " WHERE id = ?", now, p.getUuid("id"));
                details.put("delayed", "true");
                details.put("pending_reset_id", p.getUuid("id").toString());
                if (p.getString("reason") != null) {
                    details.put("reason", p.getString("reason"));
                }
                if ("password".equals(kind)) {
                    details.put("one_time_password", "issued");
                }
                audit.recordInOrganization(s, new AuditRecord(null, ActorKind.USER, p.getUuid("requested_by"), by,
                        null, "user." + kind + "_reset", AuditResult.SUCCESS, "user", user, p.getString("email"),
                        details));
                if ("password".equals(kind)) {
                    SecurityNotices.add(s, organization, List.of(user), SecurityNotices.PASSWORD_CHANGED,
                            Map.of("by", "password_reset"), now);
                } else {
                    SecurityNotices.add(s, organization, List.of(user), SecurityNotices.FACTOR_RESET,
                            Map.of("by", by == null ? "" : by), now);
                }
                applied.add(p.getUuid("id"));
            }
            return applied.size();
        });
    }

    // ---------------------------------------------------------------- helpers

    /** The user and every active owner hear of a waiting or stopped reset (FR-IAM-009/4). */
    private static void tell(StorageSession s, OrganizationId organization, UUID user, String kind,
            Map<String, String> details, Instant now) {
        List<UUID> told = new ArrayList<>(SecurityNotices.activeOwners(s));
        told.add(0, user);
        SecurityNotices.add(s, organization, told, kind, details, now);
    }

    private static String cut(String name) {
        return name == null ? null : name.length() > 200 ? name.substring(0, 200) : name;
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
