package uz.classguard.platform.internal.storage;

import java.sql.Connection;
import java.time.Duration;
import java.util.OptionalInt;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.LongSupplier;
import javax.sql.DataSource;

/**
 * Health of the database for {@code /health} (M1 part 5, NFR-OBS-002, AT-099): healthy when a connection of the
 * pool can read the structure version and it is the expected one of this build.
 * <p>
 * The route is public, so the check protects the database: at most one check runs at a time (one own thread), a
 * result is reused for {@link #REUSE} and an answer never waits longer than {@link #LIMIT}. A stopped database is
 * therefore reported after at most REUSE + LIMIT (5 s), well within the 30 s of NFR-OBS-002. No detail of a failure
 * leaves this class.
 */
public final class DatabaseHealth implements AutoCloseable {

    static final Duration REUSE = Duration.ofSeconds(2);
    static final Duration LIMIT = Duration.ofSeconds(3);

    private final DataSource dataSource;
    private final LongSupplier nanoTime;
    private final Duration reuse;
    private final Duration limit;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "classguard-health");
        thread.setDaemon(true);
        return thread;
    });

    private Future<Boolean> running;
    private boolean lastResult;
    private long lastCheck;
    private boolean checked;

    public DatabaseHealth(DataSource dataSource) {
        this(dataSource, System::nanoTime, REUSE, LIMIT);
    }

    DatabaseHealth(DataSource dataSource, LongSupplier nanoTime, Duration reuse, Duration limit) {
        this.dataSource = dataSource;
        this.nanoTime = nanoTime;
        this.reuse = reuse;
        this.limit = limit;
    }

    /** True when the database answers with the expected structure version. Never throws. */
    public boolean healthy() {
        Future<Boolean> check;
        synchronized (this) {
            if (checked && nanoTime.getAsLong() - lastCheck < reuse.toNanos()) {
                return lastResult;
            }
            if (running == null) {
                running = executor.submit(this::probe);
            }
            check = running;
        }
        boolean result;
        try {
            result = check.get(limit.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException | ExecutionException e) {
            result = false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            result = false;
        }
        synchronized (this) {
            if (running == check && check.isDone()) {
                running = null; // a check that hangs stays the running one, so no second check piles up
            }
            lastResult = result;
            lastCheck = nanoTime.getAsLong();
            checked = true;
        }
        return result;
    }

    private boolean probe() {
        try (Connection connection = dataSource.getConnection()) {
            OptionalInt version = StructureVersion.read(connection);
            return version.isPresent() && version.getAsInt() == StructureVersion.EXPECTED;
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public void close() {
        executor.shutdownNow();
    }
}
