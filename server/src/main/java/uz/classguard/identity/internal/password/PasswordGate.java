package uz.classguard.identity.internal.password;

import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/**
 * Bounds password calculations (SECURITY_ARCHITECTURE §2, D-52, D-58, D-63): at most {@code parallel} at once; a
 * sign-in waits at most {@code longestWait} for a place; at most {@code queueLimit} sign-ins wait. If the time or the
 * queue is exceeded, the server is overloaded and the caller gives every sign-in the same 503. The state ends by
 * itself as soon as a place is free and no sign-in is waiting: there is no stored flag. The values are settings with
 * starting values, measured on the developer computer (part 8) and confirmed on the real server before the pilot.
 */
public final class PasswordGate {

    /** Thrown when the server is overloaded; carries no detail, because every sign-in gets the same 503. */
    public static final class Overloaded extends RuntimeException {
        private static final long serialVersionUID = 1L;

        Overloaded() {
            super("password calculation overloaded", null, false, false);
        }
    }

    private final Semaphore places;
    private final int queueLimit;
    private final long waitNanos;
    private final AtomicInteger waiting = new AtomicInteger();
    private final AtomicInteger delayedOrRefused = new AtomicInteger();
    private volatile boolean overloaded;

    public PasswordGate(int parallel, Duration longestWait, int queueLimit) {
        if (parallel < 1 || queueLimit < 0 || longestWait.isNegative()) {
            throw new IllegalArgumentException("password gate: invalid limits");
        }
        this.places = new Semaphore(parallel, true);
        this.queueLimit = queueLimit;
        this.waitNanos = longestWait.toNanos();
    }

    /** Runs one calculation inside the bounds, or throws {@link Overloaded}. */
    public <T> T run(Supplier<T> calculation) {
        Objects.requireNonNull(calculation, "calculation");
        if (!places.tryAcquire()) {
            if (waiting.incrementAndGet() > queueLimit) {
                waiting.decrementAndGet();
                delayedOrRefused.incrementAndGet();
                overloaded = true;
                throw new Overloaded();
            }
            try {
                if (!places.tryAcquire(waitNanos, TimeUnit.NANOSECONDS)) {
                    delayedOrRefused.incrementAndGet();
                    overloaded = true;
                    throw new Overloaded();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new Overloaded();
            } finally {
                waiting.decrementAndGet();
            }
        }
        try {
            return calculation.get();
        } finally {
            places.release();
            endOverloadIfFree();
        }
    }

    private void endOverloadIfFree() {
        if (overloaded && places.availablePermits() > 0 && waiting.get() == 0) {
            overloaded = false;
        }
    }

    /**
     * D-63, FR-IAM-001/5: true after a sign-in waited its full time or found the queue full, until a place is free and
     * no sign-in waits. Every sign-in then gets the same 503 before any other check.
     */
    public boolean overloaded() {
        endOverloadIfFree();
        return overloaded;
    }

    /** True while no place is free or a sign-in is waiting (for the operations view and the telemetry). */
    public boolean busy() {
        return places.availablePermits() == 0 || waiting.get() > 0;
    }

    /** Number of refusals because of overload since the start (telemetry, NFR-OBS-004). */
    public int overloadCount() {
        return delayedOrRefused.get();
    }
}
