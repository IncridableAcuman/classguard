package uz.classguard.platform.internal.telemetry;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.LongAdder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.RefusedRequests;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageException;

/**
 * Hourly records of refused requests (NFR-OBS-004, D-70, D-76, D-135). Counts are kept in memory per hour and kind;
 * every finished hour is written as one row of {@code app.telemetry_hour} with start, end and number, never an
 * account, typed text or hash. Per kind at most {@link #MAX_ROWS} rows (90 days of hours, a provisional value until
 * D-68/D-70 give the final quota) and no row older than 90 days; the oldest is removed first.
 * <p>
 * A failed write never blocks, delays or changes a security action, never starts the storage state and never
 * creates an audit record: the counts stay in memory and are written with the next try. Counts of the running hour
 * are lost when the server stops.
 */
public final class HourlyRefusals implements RefusedRequests, AutoCloseable {

    /** Provisional quota per kind (D-135): 90 days of hourly rows. */
    public static final int MAX_ROWS = 90 * 24;
    static final Duration KEEP = Duration.ofDays(90);
    static final Duration TRY_EVERY = Duration.ofMinutes(5);

    private static final Logger LOG = LoggerFactory.getLogger(HourlyRefusals.class);

    private record Bucket(Instant hour, Kind kind) {
    }

    private final Map<Bucket, LongAdder> counts = new ConcurrentHashMap<>();
    private final Storage storage;
    private final Clock clock;
    private final ScheduledExecutorService writer;

    /** A store that writes every {@link #TRY_EVERY} on its own thread. */
    public static HourlyRefusals started(Storage storage, Clock clock) {
        HourlyRefusals refusals = new HourlyRefusals(storage, clock, true);
        refusals.writer.scheduleWithFixedDelay(refusals::writeFinishedHours, TRY_EVERY.toSeconds(),
                TRY_EVERY.toSeconds(), TimeUnit.SECONDS);
        return refusals;
    }

    /** A store that writes only when {@link #writeFinishedHours()} is called (tests). */
    public HourlyRefusals(Storage storage, Clock clock) {
        this(storage, clock, false);
    }

    private HourlyRefusals(Storage storage, Clock clock, boolean ownThread) {
        this.storage = storage;
        this.clock = clock;
        this.writer = ownThread ? Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "classguard-telemetry");
            thread.setDaemon(true);
            return thread;
        }) : null;
    }

    @Override
    public void count(Kind kind) {
        try {
            counts.computeIfAbsent(new Bucket(clock.instant().truncatedTo(ChronoUnit.HOURS), kind),
                    b -> new LongAdder()).increment();
        } catch (RuntimeException e) {
            // Counting never changes an answer.
        }
    }

    /** Counts in memory that are not stored yet, of all hours (tests and diagnosis). */
    public long pending(Kind kind) {
        return counts.entrySet().stream().filter(e -> e.getKey().kind() == kind)
                .mapToLong(e -> e.getValue().sum()).sum();
    }

    /** Writes every finished hour; returns the number of rows written. Never throws. */
    public int writeFinishedHours() {
        Instant current = clock.instant().truncatedTo(ChronoUnit.HOURS);
        int written = 0;
        for (Bucket bucket : counts.keySet()) {
            if (!bucket.hour().isBefore(current)) {
                continue;
            }
            LongAdder adder = counts.remove(bucket);
            long number = adder == null ? 0 : adder.sum();
            if (number == 0) {
                continue;
            }
            try {
                write(bucket, number);
                written++;
            } catch (RuntimeException e) {
                counts.computeIfAbsent(bucket, b -> new LongAdder()).add(number);
                LOG.warn("telemetry: hourly refusals not stored ({}); kept in memory",
                        e instanceof StorageException s ? "SQLSTATE " + s.sqlState() : e.getClass().getSimpleName());
            }
        }
        return written;
    }

    private void write(Bucket bucket, long number) {
        Instant oldest = clock.instant().minus(KEEP);
        storage.inPlatform(Access.READ_WRITE, s -> {
            s.update("INSERT INTO app.telemetry_hour (kind, hour_start, hour_end, count) VALUES (?, ?, ?, ?)"
                    + " ON CONFLICT (kind, hour_start) DO UPDATE SET count = app.telemetry_hour.count"
                    + " + excluded.count", bucket.kind().stored(), bucket.hour(),
                    bucket.hour().plus(Duration.ofHours(1)), number);
            s.update("DELETE FROM app.telemetry_hour WHERE kind = ? AND (hour_start < ? OR hour_start <"
                    + " (SELECT min(hour_start) FROM (SELECT hour_start FROM app.telemetry_hour WHERE kind = ?"
                    + " ORDER BY hour_start DESC LIMIT ?) newest))", bucket.kind().stored(), oldest,
                    bucket.kind().stored(), MAX_ROWS);
            return null;
        });
    }

    @Override
    public void close() {
        if (writer != null) {
            writer.shutdownNow();
        }
        writeFinishedHours();
    }
}
