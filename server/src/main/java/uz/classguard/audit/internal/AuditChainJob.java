package uz.classguard.audit.internal;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;

/**
 * The two jobs of FR-AUD-002 (ADR-015), each locked in {@code app.job} so a second server never runs it twice:
 * <ul>
 * <li>{@value #ANCHOR_JOB}, every hour: saves the present value of every chain whose position changed outside the
 * database ({@link ChainAnchors}). It writes no audit record, otherwise each save would change the chain again.</li>
 * <li>{@value #CHECK_JOB}, every day: checks every chain ({@link ChainCheck}) against every value saved outside and
 * records the result in the platform log ({@value #CHECKED_ACTION}, failed when anything is found). The operations
 * view shows the last result (FR-AUD-002 alternative flow).</li>
 * </ul>
 * Without a configured directory nothing is saved, and every check result says so ({@code outside: none}).
 */
public final class AuditChainJob implements AutoCloseable {

    public static final String ANCHOR_JOB = "audit_anchor";
    public static final String CHECK_JOB = "audit_check";
    public static final String CHECKED_ACTION = "audit.chain_checked";
    static final Duration ANCHOR_EVERY = Duration.ofHours(1);
    static final Duration CHECK_EVERY = Duration.ofDays(1);
    private static final Duration LOCK = Duration.ofHours(2);
    private static final Duration TICK = Duration.ofMinutes(1);
    private static final Logger LOG = LoggerFactory.getLogger(AuditChainJob.class);

    /** The result of one daily check. */
    public record Checked(int chains, long records, int outsideCompared, int outsideBadLines, int problems,
            List<ChainCheck.Problem> named, boolean outsideConfigured) {
        public boolean passed() {
            return problems == 0 && outsideBadLines == 0;
        }
    }

    private final Storage storage;
    private final AuditLog audit;
    private final ChainAnchors anchors;
    private final ChainCheck check;
    private final Clock clock;
    private final String instance = "server-" + UUID.randomUUID();
    private final Map<String, Long> saved = new HashMap<>();
    private final ScheduledExecutorService runner;

    /** Both jobs looked at every minute on an own thread; each runs when it is due. */
    public static AuditChainJob started(Storage storage, AuditLog audit, ChainAnchors anchors, Clock clock) {
        AuditChainJob job = new AuditChainJob(storage, audit, anchors, clock, true);
        job.runner.scheduleWithFixedDelay(job::tick, TICK.toSeconds(), TICK.toSeconds(), TimeUnit.SECONDS);
        return job;
    }

    /** Jobs that run only when called (tests). {@code anchors} may be {@code null}: no outside directory. */
    public AuditChainJob(Storage storage, AuditLog audit, ChainAnchors anchors, Clock clock) {
        this(storage, audit, anchors, clock, false);
    }

    private AuditChainJob(Storage storage, AuditLog audit, ChainAnchors anchors, Clock clock, boolean ownThread) {
        this.storage = storage;
        this.audit = audit;
        this.anchors = anchors;
        this.check = new ChainCheck(storage);
        this.clock = clock;
        this.runner = ownThread ? Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "classguard-audit-chain");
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

    private void tick() {
        try {
            runIfDue(ANCHOR_JOB, ANCHOR_EVERY, () -> saveAnchors());
            runIfDue(CHECK_JOB, CHECK_EVERY, () -> checkAll().passed());
        } catch (RuntimeException e) {
            LOG.warn("audit chain job failed: {}", e.getClass().getSimpleName());
        }
    }

    /** Runs the job if it is due and not locked; returns whether it ran. */
    boolean runIfDue(String job, Duration every, java.util.function.BooleanSupplier work) {
        boolean claimed = storage.inPlatform(Access.READ_WRITE, s -> s.update("UPDATE app.job SET locked_until ="
                + " now() + ?::interval, locked_by = ?, last_started_at = now() WHERE name = ? AND next_start_at <="
                + " now() AND (locked_until IS NULL OR locked_until < now())", LOCK.toSeconds() + " seconds",
                instance, job) == 1);
        if (!claimed) {
            return false;
        }
        boolean ok = false;
        try {
            ok = work.getAsBoolean();
        } catch (RuntimeException e) {
            LOG.warn("{} failed: {}", job, e.getClass().getSimpleName());
        } finally {
            String result = ok ? "success" : "failed";
            storage.inPlatform(Access.READ_WRITE, s -> s.update("UPDATE app.job SET locked_until = NULL,"
                    + " locked_by = NULL, last_finished_at = now(), last_result = ?, next_start_at = now() +"
                    + " ?::interval WHERE name = ? AND locked_by = ?", result, every.toSeconds() + " seconds", job,
                    instance));
        }
        return true;
    }

    /** Saves the present value of every chain that changed since the last save; true when saved (or nothing to do). */
    public boolean saveAnchors() {
        if (anchors == null) {
            return false;
        }
        Instant now = clock.instant();
        List<ChainAnchors.Anchor> changed = new ArrayList<>();
        Row platform = storage.inPlatform(Access.READ_ONLY,
                s -> s.queryOne("SELECT last_position, last_value FROM app.platform_chain").orElseThrow());
        add(changed, now, "platform", platform);
        for (OrganizationId organization : organizations()) {
            Row head = storage.inOrganization(organization, Access.READ_ONLY, s -> s.queryOne("SELECT last_position,"
                    + " last_value FROM app.organization_chain WHERE organization_id = ?", organization).orElse(null));
            if (head != null) {
                add(changed, now, "organization:" + organization.value(), head);
            }
        }
        try {
            anchors.save(now, changed);
        } catch (IOException e) {
            LOG.warn("audit values not saved outside: {}", e.getClass().getSimpleName());
            return false;
        }
        changed.forEach(a -> saved.put(a.scope(), a.position()));
        return true;
    }

    private void add(List<ChainAnchors.Anchor> changed, Instant now, String scope, Row head) {
        long position = head.getLong("last_position");
        if (position > 0 && !Long.valueOf(position).equals(saved.get(scope))) {
            changed.add(new ChainAnchors.Anchor(now, scope, position, head.getString("last_value")));
        }
    }

    /** Checks every chain and records the result in the platform log. */
    public Checked checkAll() {
        ChainAnchors.Read outside;
        try {
            outside = anchors == null ? new ChainAnchors.Read(List.of(), 0) : anchors.readAll();
        } catch (IOException e) {
            outside = new ChainAnchors.Read(List.of(), 1);
        }
        Map<String, List<ChainAnchors.Anchor>> byScope = new HashMap<>();
        outside.anchors().forEach(a -> byScope.computeIfAbsent(a.scope(), k -> new ArrayList<>()).add(a));
        List<ChainCheck.Result> results = new ArrayList<>();
        results.add(check.verify(null, byScope.getOrDefault("platform", List.of())));
        for (OrganizationId organization : organizations()) {
            results.add(check.verify(organization,
                    byScope.getOrDefault("organization:" + organization.value(), List.of())));
        }
        long records = 0;
        int compared = 0;
        int problems = 0;
        List<ChainCheck.Problem> named = new ArrayList<>();
        for (ChainCheck.Result r : results) {
            records += r.records();
            compared += r.outsideCompared();
            problems += r.problemCount();
            for (ChainCheck.Problem p : r.problems()) {
                if (named.size() < 5) {
                    named.add(p);
                }
            }
        }
        Checked checked = new Checked(results.size(), records, compared, outside.badLines(), problems,
                List.copyOf(named), anchors != null);
        TreeMap<String, String> details = new TreeMap<>();
        details.put("chains", Integer.toString(checked.chains()));
        details.put("records", Long.toString(records));
        details.put("outside", anchors == null ? "none" : "directory");
        details.put("outside_compared", Integer.toString(compared));
        details.put("outside_bad_lines", Integer.toString(outside.badLines()));
        details.put("problems", Integer.toString(problems));
        for (int i = 0; i < named.size(); i++) {
            ChainCheck.Problem p = named.get(i);
            details.put("problem_" + (i + 1), p.scope() + " " + p.position() + " " + p.kind());
        }
        storage.inPlatform(Access.READ_WRITE, s -> audit.recordInPlatform(s, new AuditRecord(null, ActorKind.SYSTEM,
                null, null, null, CHECKED_ACTION, checked.passed() ? AuditResult.SUCCESS : AuditResult.FAILED,
                "audit_log", null, null, details)));
        if (!checked.passed()) {
            LOG.warn("audit chain check found {} problems and {} unreadable outside lines", problems,
                    outside.badLines());
        }
        return checked;
    }

    private List<OrganizationId> organizations() {
        List<OrganizationId> all = new ArrayList<>();
        UUID after = null;
        while (true) {
            UUID from = after;
            List<Row> page = storage.inPlatform(Access.READ_ONLY,
                    s -> s.query("SELECT organization_id FROM lookup.organization_list(?, ?)", from, 200));
            page.forEach(r -> all.add(new OrganizationId(r.getUuid("organization_id"))));
            if (page.size() < 200) {
                return all;
            }
            after = page.get(page.size() - 1).getUuid("organization_id");
        }
    }
}
