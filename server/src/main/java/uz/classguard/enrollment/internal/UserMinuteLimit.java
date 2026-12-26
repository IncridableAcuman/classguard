package uz.classguard.enrollment.internal;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The general console limit for the enrollment-token routes (D-159, NFR-SEC-005: 300 requests per user per minute,
 * then 429 with a waiting time). Fixed windows of one minute per signed-in user, in memory (ADR-014); counting is
 * atomic per user. Windows of earlier minutes are removed as users come back, and all of them when the map grows large.
 */
public final class UserMinuteLimit {

    public static final int PER_MINUTE = 300;
    static final int MAX_USERS = 100_000;

    private record Window(long minute, int count) {
    }

    private final ConcurrentHashMap<UUID, Window> windows = new ConcurrentHashMap<>();
    private final Clock clock;

    public UserMinuteLimit(Clock clock) {
        this.clock = clock;
    }

    /** Counts one request of {@code user}; returns 0 if allowed, else the seconds until the next minute. */
    public long tryAcquire(UUID user) {
        Instant now = clock.instant();
        long minute = now.getEpochSecond() / 60;
        if (windows.size() >= MAX_USERS) {
            windows.values().removeIf(w -> w.minute() < minute);
        }
        Window w = windows.compute(user, (k, old) -> old == null || old.minute() != minute
                ? new Window(minute, 1) : new Window(minute, Math.min(old.count() + 1, PER_MINUTE + 1)));
        if (w.count() <= PER_MINUTE) {
            return 0;
        }
        return Math.max(1, (minute + 1) * 60 - now.getEpochSecond());
    }
}
