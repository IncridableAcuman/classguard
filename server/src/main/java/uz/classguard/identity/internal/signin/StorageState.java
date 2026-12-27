package uz.classguard.identity.internal.signin;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicBoolean;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;

/**
 * The storage state of FR-AUD-004/6, /11 as F1 of M1 (D-75): step T0 of D-132 reads it without writing.
 * <ul>
 * <li>Started at once by any storage failure in the sign-in path (FR-IAM-001/8).</li>
 * <li>Level Z: the part of the present month is missing. Level S: the part of the next month is missing at the safety
 * deadline, 7 days before the next month (00:00 UTC).</li>
 * <li>Returns to N only through {@link #tryEnd()}: both parts checked again (never from a stored result) and the
 * platform record "storage state ends" stored.</li>
 * </ul>
 * The parts are checked at most once per second. Storage marks of F3 (reserve, sizes) are `OPEN` (K-4) and not part of
 * this check.
 * <p>
 * The server uses {@link #started}: an own thread checks the parts every {@link #WATCH} and, while the state holds,
 * tries {@link #tryEnd()}, so the return to N happens by itself (OBSERVABILITY_AND_OPERATIONS §3 step 5). Requests
 * then only read the result: a caller that already holds a connection (a heartbeat activating a device inside its
 * transaction) never needs a second one, so a full connection pool cannot wait on itself and start the state (found
 * by the load test of map 21.11). A failed check on that thread changes nothing; the next one decides.
 */
public final class StorageState implements uz.classguard.platform.api.AuditStorageState, AutoCloseable {

    static final Duration REFRESH = Duration.ofSeconds(1);
    static final Duration SAFETY_DEADLINE = Duration.ofDays(7);
    static final Duration WATCH = Duration.ofSeconds(5);
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(StorageState.class);
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("yyyy_MM");

    private final Storage storage;
    private final AuditLog audit;
    private final Clock clock;
    private final AtomicBoolean failed = new AtomicBoolean();
    private volatile Instant checkedAt = Instant.MIN;
    private volatile boolean partsReady;
    private volatile boolean watched;
    private java.util.concurrent.ScheduledExecutorService watcher;

    /** Checks on demand in the request (tests). The server uses {@link #started}. */
    public StorageState(Storage storage, AuditLog audit, Clock clock) {
        this.storage = storage;
        this.audit = audit;
        this.clock = clock;
    }

    /** The state with its own thread: checks the parts every {@link #WATCH} and ends the state by itself. */
    public static StorageState started(Storage storage, AuditLog audit, Clock clock) {
        StorageState state = new StorageState(storage, audit, clock);
        state.watch();
        state.watched = true;
        state.watcher = java.util.concurrent.Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "classguard-storage-state");
            thread.setDaemon(true);
            return thread;
        });
        state.watcher.scheduleWithFixedDelay(state::watch, WATCH.toMillis(), WATCH.toMillis(),
                java.util.concurrent.TimeUnit.MILLISECONDS);
        return state;
    }

    /** One look of the thread: in the state try to end it, otherwise check the parts. Never throws. */
    void watch() {
        try {
            if (failed.get()) {
                if (tryEnd()) {
                    LOG.warn("storage state ended: both audit parts are ready and the end record is stored");
                }
                return;
            }
            Instant now = clock.instant();
            boolean ready = partsReady(now);
            partsReady = ready;
            checkedAt = now;
            if (!ready) {
                start();
            }
        } catch (RuntimeException e) {
            // A failed check is no finding about the parts: keep the last result, the next look decides.
            LOG.warn("storage state check failed: {}", e.getClass().getSimpleName());
        }
    }

    @Override
    public void close() {
        if (watcher != null) {
            watcher.shutdownNow();
        }
    }

    /** T0: true when sign-in must get the 503 before any check. Never throws. */
    public boolean refusesSignIn() {
        if (failed.get()) {
            return true;
        }
        if (watched) {
            // The thread keeps the result fresh; a request never opens a connection for it.
            return !partsReady;
        }
        Instant now = clock.instant();
        if (Duration.between(checkedAt, now).compareTo(REFRESH) > 0 || checkedAt.isAfter(now)) {
            try {
                partsReady = partsReady(now);
            } catch (RuntimeException e) {
                partsReady = false;
            }
            checkedAt = now;
        }
        if (!partsReady) {
            start();
            return true;
        }
        return false;
    }

    /** Starts the state at once; records the start in the platform log if a record can be stored (SRS §7.4). */
    public void start() {
        if (failed.compareAndSet(false, true)) {
            try {
                LOG.warn("storage state started: sign-in and ordinary changes get 503 until it ends");
            record("storage.state_started");
            } catch (RuntimeException e) {
                // The state holds even when its record cannot be stored; the telemetry counts it (later part).
            }
        }
    }

    /** {@inheritDoc} Same check as {@link #refusesSignIn()}: S or Z. */
    @Override
    public boolean active() {
        return refusesSignIn();
    }

    /** Return to N: checks the parts again and stores the record "storage state ends"; true when ended. */
    public boolean tryEnd() {
        if (!failed.get()) {
            return true;
        }
        try {
            if (!partsReady(clock.instant())) {
                return false;
            }
            record("storage.state_ended");
        } catch (RuntimeException e) {
            return false;
        }
        partsReady = true;
        checkedAt = clock.instant();
        failed.set(false);
        return true;
    }

    private boolean partsReady(Instant now) {
        LocalDate month = LocalDate.ofInstant(now, ZoneOffset.UTC).withDayOfMonth(1);
        LocalDate next = month.plusMonths(1);
        boolean needNext = !now.isBefore(next.atStartOfDay(ZoneOffset.UTC).toInstant().minus(SAFETY_DEADLINE));
        Row row = storage.inPlatform(Access.READ_ONLY, s -> s.queryOne("SELECT"
                + " to_regclass(?) IS NOT NULL AND to_regclass(?) IS NOT NULL AS present,"
                + " to_regclass(?) IS NOT NULL AND to_regclass(?) IS NOT NULL AS following",
                part("organization_record", month), part("platform_record", month),
                part("organization_record", next), part("platform_record", next)).orElseThrow());
        return row.getBoolean("present") && (!needNext || row.getBoolean("following"));
    }

    private static String part(String table, LocalDate month) {
        return "audit." + table + "_" + month.format(MONTH);
    }

    private void record(String action) {
        storage.inPlatform(Access.READ_WRITE, s -> audit.recordInPlatform(s, new AuditRecord(null, ActorKind.SYSTEM,
                null, null, null, action, AuditResult.SUCCESS, null, null, null, new TreeMap<>())));
    }
}
