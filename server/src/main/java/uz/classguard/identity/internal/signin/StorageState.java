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
 */
public final class StorageState implements uz.classguard.platform.api.AuditStorageState {

    static final Duration REFRESH = Duration.ofSeconds(1);
    static final Duration SAFETY_DEADLINE = Duration.ofDays(7);
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("yyyy_MM");

    private final Storage storage;
    private final AuditLog audit;
    private final Clock clock;
    private final AtomicBoolean failed = new AtomicBoolean();
    private volatile Instant checkedAt = Instant.MIN;
    private volatile boolean partsReady;

    public StorageState(Storage storage, AuditLog audit, Clock clock) {
        this.storage = storage;
        this.audit = audit;
        this.clock = clock;
    }

    /** T0: true when sign-in must get the 503 before any check. Never throws. */
    public boolean refusesSignIn() {
        if (failed.get()) {
            return true;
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
