package uz.classguard.enrollment.internal;

import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.CountedKind;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageException;

/**
 * Enrollment attempts refused by the address limit (D-160 Q7, plan §7 item 2): no single record, a count in the
 * platform window. The count is gathered in memory and written at most once per {@link #WRITE_EVERY} in one statement,
 * so a flood of limited requests costs no database work per request and never queues on the window row or the
 * connection pool.
 * <p>
 * A failed write never changes an answer (429 stays 429): the number stays in memory and is written with the next
 * try. The number of the last second is written when the server stops; a crash loses at most that second. An attempt
 * is counted in the window of the second it is written, at most {@link #WRITE_EVERY} after it happened.
 */
final class LimitedAttempts implements AutoCloseable {

    static final Duration WRITE_EVERY = Duration.ofSeconds(1);

    private static final Logger LOG = LoggerFactory.getLogger(LimitedAttempts.class);

    private final AtomicLong pending = new AtomicLong();
    private final Storage storage;
    private final AuditLog audit;
    private final ScheduledExecutorService writer;
    private final boolean atOnce;

    /** Counts written every {@link #WRITE_EVERY} on their own thread (the running server). */
    static LimitedAttempts started(Storage storage, AuditLog audit) {
        LimitedAttempts attempts = new LimitedAttempts(storage, audit, Executors.newSingleThreadScheduledExecutor(
                task -> {
                    Thread thread = new Thread(task, "classguard-enrollment-limit");
                    thread.setDaemon(true);
                    return thread;
                }), false);
        attempts.writer.scheduleWithFixedDelay(attempts::write, WRITE_EVERY.toMillis(), WRITE_EVERY.toMillis(),
                TimeUnit.MILLISECONDS);
        return attempts;
    }

    /** Counts written only when {@link #write()} is called (tests). */
    static LimitedAttempts manual(Storage storage, AuditLog audit) {
        return new LimitedAttempts(storage, audit, null, false);
    }

    /** Every count written at once, in the request (tests that check the single count). */
    static LimitedAttempts atOnce(Storage storage, AuditLog audit) {
        return new LimitedAttempts(storage, audit, null, true);
    }

    private LimitedAttempts(Storage storage, AuditLog audit, ScheduledExecutorService writer, boolean atOnce) {
        this.storage = storage;
        this.audit = audit;
        this.writer = writer;
        this.atOnce = atOnce;
    }

    /** One limited attempt. Never throws, never touches the database unless written at once. */
    void count() {
        pending.incrementAndGet();
        if (atOnce) {
            write();
        }
    }

    /** Attempts counted and not yet written (tests and diagnosis). */
    long pending() {
        return pending.get();
    }

    /** Writes the gathered number in one statement; returns the number written. Never throws. */
    long write() {
        long number = pending.getAndSet(0);
        if (number == 0) {
            return 0;
        }
        int written = (int) Math.min(number, Integer.MAX_VALUE);
        try {
            storage.inPlatform(Access.READ_WRITE, s -> {
                if (written == 1) {
                    audit.count(s, CountedKind.ENROLLMENT_REFUSED, null);
                } else {
                    audit.count(s, CountedKind.ENROLLMENT_REFUSED, null, written);
                }
                return null;
            });
        } catch (RuntimeException e) {
            pending.addAndGet(number);
            LOG.warn("enrollment: {} address-limited attempt(s) not counted yet ({}); kept in memory", number,
                    e instanceof StorageException s ? "SQLSTATE " + s.sqlState() : e.getClass().getSimpleName());
            return 0;
        }
        if (written < number) {
            pending.addAndGet(number - written);
        }
        return written;
    }

    @Override
    public void close() {
        if (writer != null) {
            writer.shutdownNow();
        }
        write();
    }
}
