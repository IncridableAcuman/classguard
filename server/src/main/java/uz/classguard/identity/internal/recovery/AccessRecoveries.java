package uz.classguard.identity.internal.recovery;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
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
import uz.classguard.identity.internal.password.PasswordGate;
import uz.classguard.identity.internal.password.PasswordHashing;
import uz.classguard.identity.internal.password.TemporaryPassword;
import uz.classguard.identity.internal.reset.PasswordResets;
import uz.classguard.identity.internal.signin.SecondFactorReset;
import uz.classguard.identity.internal.signin.SecondFactorStep;
import uz.classguard.identity.internal.signin.SecondFactors;
import uz.classguard.organization.api.EmailAddress;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.organization.api.OrganizationDirectory;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;

/**
 * Access recovery by the Platform Operator (FR-IAM-006 steps 2 to 6, map 1.11, D-247), when no owner of an
 * organization can help an owner who lost the password, the second factor or both.
 * <ul>
 * <li>{@link #start}: the operator names an active owner by e-mail, what was lost and how the identity was checked
 * through the organization's recovery contact. The contact must be recorded, and a changed contact is used only 7
 * days after the change (FR-IAM-006/5). A one-time code is answered once and kept only as an Argon2id hash. The
 * waiting time is 24 hours, 72 hours for an only owner or when both were lost. Every active user of the organization
 * gets the notice {@code access_recovery_started} with owner, reason and contact; it is recorded in the organization's
 * audit log and the platform log.</li>
 * <li>{@link #stop}: any owner of the organization stops an open recovery (FR-IAM-006/3).</li>
 * <li>The job {@code access_recovery_check} (every minute, one server at a time) moves the start of the waiting time
 * to now while the organization is suspended or when the job has not run for more than 1 hour (FR-IAM-006/1). When it
 * has passed: a lost password, or both, gets the code as its one-time password (the owner sets an own password at the
 * next sign-in; with both the factor is removed too and a new one is registered); a lost factor becomes ready.</li>
 * <li>{@link #use}: a ready recovery of a lost factor accepts the code once at the second step, after the correct
 * password (FR-IAM-006/4); the factor is then removed and the owner registers a new one. Ready ends after 7 days.</li>
 * </ul>
 */
public final class AccessRecoveries implements SecondFactorStep.FactorRecovery, AutoCloseable {

    private static final Logger LOG = LoggerFactory.getLogger(AccessRecoveries.class);
    public static final Set<String> LOST = Set.of("password", "factor", "both");
    static final Duration OUTAGE = Duration.ofHours(1);
    static final Duration READY = Duration.ofDays(7);
    static final Duration SHOWN = Duration.ofDays(30);
    static final String JOB = "access_recovery_check";
    static final Duration EVERY = Duration.ofMinutes(1);
    static final Duration LOCK = Duration.ofMinutes(5);

    /** A recovery as the console shows it; never the code or its hash. */
    public record Recovery(UUID id, String ownerEmail, String lost, String state, Instant startedAt,
            Instant earliestCompletion, int waitHours, String startedByName, String contact, String contactNote,
            Instant finishedAt, String finishedByName) {
    }

    /** What the operator sees of an organization: its recovery contact and its recoveries. */
    public record Overview(String contact, Instant contactUsableFrom, List<Recovery> recoveries) {
    }

    public sealed interface Start {
        /** {@code code} is shown once. */
        record Started(UUID id, String code, Instant earliestCompletion, int waitHours) implements Start {
            @Override
            public String toString() {
                return "Started[values hidden]";
            }
        }

        record NotFound() implements Start {
        }

        record ContactMissing() implements Start {
        }

        record ContactTooNew(Instant usableFrom) implements Start {
        }

        /** No active owner of the organization has this address. */
        record NotAnOwner() implements Start {
        }

        record AlreadyOpen() implements Start {
        }
    }

    public sealed interface Stop {
        record Stopped() implements Stop {
        }

        record NotOpen() implements Stop {
        }

        record NotFound() implements Stop {
        }
    }

    private final Storage storage;
    private final AuditLog audit;
    private final OrganizationDirectory organizations;
    private final SecondFactors factors;
    private final PasswordHashing hashing;
    private final PasswordGate gate;
    private final AuditStorageState storageState;
    private final Clock clock;
    private final String instance = "server-" + UUID.randomUUID();
    private final ScheduledExecutorService runner;

    /** The job on its own thread every minute. */
    public static AccessRecoveries started(Storage storage, AuditLog audit, OrganizationDirectory organizations,
            SecondFactors factors, PasswordHashing hashing, PasswordGate gate, AuditStorageState storageState,
            Clock clock) {
        AccessRecoveries recoveries = new AccessRecoveries(storage, audit, organizations, factors, hashing, gate,
                storageState, clock, true);
        recoveries.runner.scheduleWithFixedDelay(recoveries::runSafely, EVERY.toSeconds(), EVERY.toSeconds(),
                TimeUnit.SECONDS);
        return recoveries;
    }

    /** The job only when {@link #runJob()} or {@link #check} is called (tests). */
    public AccessRecoveries(Storage storage, AuditLog audit, OrganizationDirectory organizations,
            SecondFactors factors, PasswordHashing hashing, PasswordGate gate, AuditStorageState storageState,
            Clock clock) {
        this(storage, audit, organizations, factors, hashing, gate, storageState, clock, false);
    }

    private AccessRecoveries(Storage storage, AuditLog audit, OrganizationDirectory organizations,
            SecondFactors factors, PasswordHashing hashing, PasswordGate gate, AuditStorageState storageState,
            Clock clock, boolean ownThread) {
        this.storage = storage;
        this.audit = audit;
        this.organizations = organizations;
        this.factors = factors;
        this.hashing = hashing;
        this.gate = gate;
        this.storageState = storageState;
        this.clock = clock;
        this.runner = ownThread ? Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "classguard-access-recoveries");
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

    // ---------------------------------------------------------------- the operator

    /** The recovery contact and the recoveries of an organization; empty when it does not exist. */
    public Optional<Overview> overview(ConsolePrincipal operator, UUID organizationId) {
        operatorOnly(operator);
        Instant now = now();
        return storage.inOrganization(new OrganizationId(organizationId), Access.READ_ONLY, s -> {
            if (organizations.current(s).isEmpty()) {
                return Optional.<Overview>empty();
            }
            Optional<OrganizationDirectory.RecoveryContact> contact = organizations.recoveryContact(s);
            return Optional.of(new Overview(contact.map(OrganizationDirectory.RecoveryContact::contact).orElse(null),
                    contact.map(OrganizationDirectory.RecoveryContact::usableFrom).orElse(null), list(s, now)));
        });
    }

    public Start start(ConsolePrincipal operator, UUID organizationId, String ownerEmail, String lost,
            String contactNote, String requestId, String networkAddress) {
        operatorOnly(operator);
        if (lost == null || !LOST.contains(lost)) {
            throw new InvalidInput("lost");
        }
        String note = contactNote == null ? "" : contactNote.strip();
        if (note.isEmpty() || note.length() > 500 || note.chars().anyMatch(c -> Character.isISOControl(c)
                && c != '\n')) {
            throw new InvalidInput("contactNote");
        }
        EmailAddress email = EmailAddress.parse(ownerEmail, "ownerEmail");
        storageState.refuseOrdinaryChange();
        Instant now = now();
        String code = TemporaryPassword.generate();
        String hash = gate.run(() -> hashing.hash(code));
        OrganizationId organization = new OrganizationId(organizationId);
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Optional<OrganizationDirectory.OrganizationSummary> summary = organizations.current(s);
            if (summary.isEmpty()) {
                return new Start.NotFound();
            }
            Optional<OrganizationDirectory.RecoveryContact> contact = organizations.recoveryContact(s);
            if (contact.isEmpty()) {
                return new Start.ContactMissing();
            }
            Instant usableFrom = contact.get().usableFrom();
            if (usableFrom != null && usableFrom.isAfter(now)) {
                return new Start.ContactTooNew(usableFrom);
            }
            Optional<Row> owner = s.queryOne("SELECT id FROM app.user_account WHERE email = ? AND role = 'owner'"
                    + " AND state = 'active' FOR UPDATE", email.value());
            if (owner.isEmpty()) {
                return new Start.NotAnOwner();
            }
            UUID user = owner.get().getUuid("id");
            if (s.queryOne("SELECT 1 AS one FROM app.access_recovery WHERE user_id = ? AND state IN ('waiting',"
                    + " 'ready')", user).isPresent()) {
                return new Start.AlreadyOpen();
            }
            boolean onlyOwner = SecurityNotices.activeOwners(s).size() == 1;
            int hours = onlyOwner || "both".equals(lost) ? 72 : 24;
            UUID id = UUID.randomUUID();
            String contactValue = contact.get().contact();
            s.update("INSERT INTO app.access_recovery (organization_id, id, user_id, lost, code_hash, contact,"
                    + " contact_note, started_by, started_by_name, started_at, wait_hours, wait_from, checked_at)"
                    + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", organization, id, user, lost, hash,
                    contactValue, note, operator.actor(), cut(operator.actorName()), now, hours, now, now);
            Instant earliest = now.plus(Duration.ofHours(hours));
            TreeMap<String, String> details = new TreeMap<>();
            details.put("access_recovery_id", id.toString());
            details.put("lost", lost);
            details.put("wait_hours", Integer.toString(hours));
            details.put("only_owner", Boolean.toString(onlyOwner));
            details.put("earliest_completion", earliest.toString());
            details.put("contact_note", note);
            details.put("one_time_code", "issued");
            AuditRecord record = new AuditRecord(requestId, ActorKind.OPERATOR, operator.actor(),
                    operator.actorName(), networkAddress, "user.access_recovery_started", AuditResult.SUCCESS,
                    "user", user, email.value(), details);
            audit.recordInOrganization(s, record);
            SecurityNotices.add(s, organization, activeUsers(s), SecurityNotices.ACCESS_RECOVERY_STARTED,
                    Map.of("email", email.value(), "lost", lost, "reason", cut(note), "contact", cut(contactValue),
                            "earliest_completion", earliest.toString()), now);
            s.changeToPlatform();
            audit.recordInPlatform(s, record);
            return new Start.Started(id, code, earliest, hours);
        });
    }

    // ---------------------------------------------------------------- the owners

    /** Open recoveries and those finished in the last 30 days, for an owner of the organization. */
    public List<Recovery> recoveries(ConsolePrincipal owner) {
        ownerOnly(owner);
        Instant now = now();
        return storage.inOrganization(owner.organization(), Access.READ_ONLY, s -> list(s, now));
    }

    public Stop stop(ConsolePrincipal owner, UUID id, String requestId, String networkAddress) {
        ownerOnly(owner);
        storageState.refuseOrdinaryChange();
        Instant now = now();
        return storage.inOrganization(owner.organization(), Access.READ_WRITE, s -> {
            Optional<Row> row = s.queryOne("SELECT r.user_id, r.lost, r.state, u.email FROM app.access_recovery r"
                    + " JOIN app.user_account u ON u.id = r.user_id WHERE r.id = ? FOR UPDATE OF r", id);
            if (row.isEmpty()) {
                return new Stop.NotFound();
            }
            String state = row.get().getString("state");
            if (!"waiting".equals(state) && !"ready".equals(state)) {
                return new Stop.NotOpen();
            }
            s.update("UPDATE app.access_recovery SET state = 'stopped', code_hash = NULL, finished_at = ?,"
                    + " finished_by_name = ? WHERE id = ?", now, cut(owner.actorName()), id);
            UUID user = row.get().getUuid("user_id");
            String email = row.get().getString("email");
            TreeMap<String, String> details = new TreeMap<>();
            details.put("access_recovery_id", id.toString());
            details.put("lost", row.get().getString("lost"));
            details.put("state_before", state);
            details.put("own_account", Boolean.toString(owner.actor().equals(user)));
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, owner.actor(),
                    owner.actorName(), networkAddress, "user.access_recovery_stopped", AuditResult.SUCCESS, "user",
                    user, email, details));
            SecurityNotices.add(s, owner.organization(), activeUsers(s), SecurityNotices.ACCESS_RECOVERY_STOPPED,
                    Map.of("email", email, "by", owner.actorName() == null ? "" : cut(owner.actorName())), now);
            return new Stop.Stopped();
        });
    }

    // ---------------------------------------------------------------- the second step

    /** A ready recovery of a lost factor accepts its code once; the factor is then removed (D-247). */
    @Override
    public boolean use(StorageSession s, SecondFactors.Account account, String code, Instant now) {
        if (account.organization() == null || code == null || code.length() > 64) {
            return false;
        }
        Optional<Row> row = s.queryOne("SELECT r.id, r.code_hash, u.email FROM app.access_recovery r"
                + " JOIN app.user_account u ON u.id = r.user_id WHERE r.user_id = ? AND r.state = 'ready'"
                + " AND r.lost = 'factor' AND r.ready_at > ? FOR UPDATE OF r", account.id(), now.minus(READY));
        if (row.isEmpty() || !gate.run(() -> hashing.matches(code, row.get().getString("code_hash")))) {
            return false;
        }
        UUID id = row.get().getUuid("id");
        TreeMap<String, String> details = SecondFactorReset.apply(s, factors, account.organization(), account.id(),
                now);
        s.update("UPDATE app.access_recovery SET state = 'completed', code_hash = NULL, finished_at = ? WHERE id = ?",
                now, id);
        completed(s, account.organization(), id, account.id(), row.get().getString("email"), "factor", details, now);
        return true;
    }

    // ---------------------------------------------------------------- the job

    private void runSafely() {
        try {
            runJob();
        } catch (RuntimeException e) {
            LOG.warn("access recoveries failed: {}", e.getClass().getSimpleName());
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
                try {
                    check(new OrganizationId(r.getUuid("organization_id")));
                } catch (RuntimeException e) {
                    failed = true;
                    LOG.warn("access recoveries of an organization failed: {}", e.getClass().getSimpleName());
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

    /**
     * One organization: the waiting time starts again while it is suspended or after more than 1 hour without a
     * check; recoveries whose waiting time has passed take effect; ready ones end after 7 days. Answers how many took
     * effect.
     */
    public int check(OrganizationId organization) {
        Instant now = now();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            boolean active = organizations.current(s).map(OrganizationDirectory.OrganizationSummary::active)
                    .orElse(false);
            List<Row> open = s.query("SELECT r.id, r.user_id, r.lost, r.state, r.code_hash, r.wait_hours,"
                    + " r.wait_from, r.checked_at, r.ready_at, u.email, u.role, u.state AS user_state"
                    + " FROM app.access_recovery r JOIN app.user_account u ON u.id = r.user_id"
                    + " WHERE r.state IN ('waiting', 'ready') ORDER BY r.started_at FOR UPDATE OF r SKIP LOCKED");
            int done = 0;
            for (Row r : open) {
                UUID id = r.getUuid("id");
                if ("ready".equals(r.getString("state"))) {
                    if (!r.getInstant("ready_at").isAfter(now.minus(READY))) {
                        end(s, id, "expired", now);
                    }
                    continue;
                }
                if (!"owner".equals(r.getString("role")) || !"active".equals(r.getString("user_state"))) {
                    end(s, id, "expired", now);
                    continue;
                }
                Instant waitFrom = r.getInstant("wait_from");
                if (!active || r.getInstant("checked_at").isBefore(now.minus(OUTAGE))) {
                    waitFrom = now;
                }
                if (!active || waitFrom.plus(Duration.ofHours(r.getInteger("wait_hours"))).isAfter(now)) {
                    s.update("UPDATE app.access_recovery SET wait_from = ?, checked_at = ? WHERE id = ?", waitFrom,
                            now, id);
                    continue;
                }
                take(s, organization, r, now);
                done++;
            }
            return done;
        });
    }

    private void take(StorageSession s, OrganizationId organization, Row r, Instant now) {
        UUID id = r.getUuid("id");
        UUID user = r.getUuid("user_id");
        String lost = r.getString("lost");
        if ("factor".equals(lost)) {
            s.update("UPDATE app.access_recovery SET state = 'ready', ready_at = ?, checked_at = ? WHERE id = ?", now,
                    now, id);
            TreeMap<String, String> details = new TreeMap<>();
            details.put("access_recovery_id", id.toString());
            details.put("lost", lost);
            details.put("usable_until", now.plus(READY).toString());
            audit.recordInOrganization(s, new AuditRecord(null, ActorKind.SYSTEM, null, null, null,
                    "user.access_recovery_ready", AuditResult.SUCCESS, "user", user, r.getString("email"), details));
            return;
        }
        TreeMap<String, String> details = PasswordResets.apply(s, user, r.getString("code_hash"), now);
        if ("both".equals(lost)) {
            details.putAll(SecondFactorReset.apply(s, factors, organization, user, now));
        }
        s.update("UPDATE app.access_recovery SET state = 'completed', code_hash = NULL, finished_at = ?,"
                + " checked_at = ? WHERE id = ?", now, now, id);
        completed(s, organization, id, user, r.getString("email"), lost, details, now);
    }

    private void completed(StorageSession s, OrganizationId organization, UUID id, UUID user, String email,
            String lost, TreeMap<String, String> details, Instant now) {
        details.put("access_recovery_id", id.toString());
        details.put("lost", lost);
        audit.recordInOrganization(s, new AuditRecord(null, ActorKind.SYSTEM, null, null, null,
                "user.access_recovery_completed", AuditResult.SUCCESS, "user", user, email, details));
        SecurityNotices.add(s, organization, activeUsers(s), SecurityNotices.ACCESS_RECOVERY_COMPLETED,
                Map.of("email", email, "lost", lost), now);
    }

    private void end(StorageSession s, UUID id, String state, Instant now) {
        s.update("UPDATE app.access_recovery SET state = ?, code_hash = NULL, finished_at = ? WHERE id = ?", state,
                now, id);
    }

    // ---------------------------------------------------------------- helpers

    private static List<Recovery> list(StorageSession s, Instant now) {
        List<Recovery> items = new ArrayList<>();
        for (Row r : s.query("SELECT r.id, u.email, r.lost, r.state, r.started_at, r.wait_from, r.wait_hours,"
                + " r.started_by_name, r.contact, r.contact_note, r.finished_at, r.finished_by_name"
                + " FROM app.access_recovery r JOIN app.user_account u ON u.id = r.user_id"
                + " WHERE r.state IN ('waiting', 'ready') OR r.finished_at > ? ORDER BY r.started_at DESC LIMIT 50",
                now.minus(SHOWN))) {
            int hours = r.getInteger("wait_hours");
            items.add(new Recovery(r.getUuid("id"), r.getString("email"), r.getString("lost"), r.getString("state"),
                    r.getInstant("started_at"), r.getInstant("wait_from").plus(Duration.ofHours(hours)), hours,
                    r.getString("started_by_name"), r.getString("contact"), r.getString("contact_note"),
                    r.getInstant("finished_at"), r.getString("finished_by_name")));
        }
        return items;
    }

    private static List<UUID> activeUsers(StorageSession s) {
        List<UUID> users = new ArrayList<>();
        for (Row r : s.query("SELECT id FROM app.user_account WHERE state = 'active' ORDER BY id")) {
            users.add(r.getUuid("id"));
        }
        return users;
    }

    private static void operatorOnly(ConsolePrincipal p) {
        if (p == null || p.organization() != null || !p.permissions().contains("org.manage")) {
            throw new IllegalStateException("access recovery: not a Platform Operator with org.manage");
        }
    }

    private static void ownerOnly(ConsolePrincipal p) {
        if (p == null || p.organization() == null || !p.permissions().contains("organization.manage")) {
            throw new IllegalStateException("access recovery: not an owner");
        }
    }

    private static String cut(String value) {
        return value == null ? null : value.length() > 200 ? value.substring(0, 200) : value;
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
