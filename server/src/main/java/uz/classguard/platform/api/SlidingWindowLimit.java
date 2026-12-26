package uz.classguard.platform.api;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * A request limit in memory (ADR-014, NFR-SEC-005, D-159): at most {@code max} counted events per key within a sliding
 * {@code window}. Checking and counting are one atomic step ({@link #tryAcquire}), so parallel requests cannot pass the
 * limit together; an event that turns out not to count (for example a successful enrollment, which is not a failure)
 * is given back with {@link #release}. The state is lost on restart (ADR-014); the limit protects the database and the
 * audit log, not a secret.
 *
 * <p>The number of keys is bounded: expired keys are removed when the table is full, and if it is still full, a new key
 * is refused (fail closed) rather than letting memory grow without limit.
 */
public final class SlidingWindowLimit {

    private final int max;
    private final Duration window;
    private final int maxKeys;
    private final Clock clock;
    private final Map<String, ArrayDeque<Instant>> events = new HashMap<>();
    private Instant lastPurge;

    public SlidingWindowLimit(int max, Duration window, int maxKeys, Clock clock) {
        if (max < 1 || window.isNegative() || window.isZero() || maxKeys < 1) {
            throw new IllegalArgumentException("limit: invalid values");
        }
        this.max = max;
        this.window = window;
        this.maxKeys = maxKeys;
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * Counts one event for the key if the limit allows it.
     *
     * @return empty when the event was counted; otherwise the waiting time until the next event would be allowed
     *     (at least one second)
     */
    public synchronized Optional<Duration> tryAcquire(String key) {
        return admit(key).map(Refusal::waitingTime);
    }

    /**
     * Why a request was not admitted: the key used up its allowance ({@code full} false), or the table holds
     * {@code maxKeys} keys with live events and no room for a new one ({@code full} true; plan §6: 503, not 429).
     */
    public record Refusal(Duration waitingTime, boolean full) {
    }

    /** As {@link #tryAcquire}, but tells a full table apart from a used-up key. Check and count in one step. */
    public synchronized Optional<Refusal> admit(String key) {
        Objects.requireNonNull(key, "key");
        Instant now = clock.instant();
        ArrayDeque<Instant> times = events.get(key);
        if (times == null) {
            if (events.size() >= maxKeys) {
                // A full scan at most once a second: a flood of new keys cannot hold the lock with scans.
                if (lastPurge == null || !now.isBefore(lastPurge.plusSeconds(1))) {
                    lastPurge = now;
                    purge(now);
                }
                if (events.size() >= maxKeys) {
                    return Optional.of(new Refusal(window, true));
                }
            }
            times = new ArrayDeque<>();
            events.put(key, times);
        }
        drop(times, now);
        if (times.size() >= max) {
            Duration wait = Duration.between(now, times.peekFirst().plus(window));
            return Optional.of(new Refusal(wait.compareTo(Duration.ofSeconds(1)) < 0 ? Duration.ofSeconds(1)
                    : wait.plusMillis(999).withNanos(0), false));
        }
        times.addLast(now);
        return Optional.empty();
    }

    /** Gives back the latest counted event of the key (it did not count after all). */
    public synchronized void release(String key) {
        ArrayDeque<Instant> times = events.get(key);
        if (times != null && !times.isEmpty()) {
            times.pollLast();
            if (times.isEmpty()) {
                events.remove(key);
            }
        }
    }

    /** Number of keys held; for tests. */
    synchronized int keys() {
        return events.size();
    }

    private void drop(ArrayDeque<Instant> times, Instant now) {
        Instant oldest = now.minus(window);
        while (!times.isEmpty() && !times.peekFirst().isAfter(oldest)) {
            times.pollFirst();
        }
    }

    private void purge(Instant now) {
        Iterator<ArrayDeque<Instant>> all = events.values().iterator();
        while (all.hasNext()) {
            ArrayDeque<Instant> times = all.next();
            drop(times, now);
            if (times.isEmpty()) {
                all.remove();
            }
        }
    }

    /**
     * The key of a network address (FR-IAM-003/1, D-159): an IPv4 address as it is, an IPv6 address as its /64
     * network. Only the address of the direct connection is passed in; request headers are never used.
     *
     * @return the key, or {@code "unknown"} for anything that is not a literal address
     */
    public static String network(String address) {
        if (address == null || address.isBlank() || !(address.indexOf(':') >= 0 || address.matches("[0-9.]+"))) {
            return "unknown";
        }
        try {
            byte[] bytes = InetAddress.getByName(address).getAddress();
            if (bytes.length == 16) {
                byte[] prefix = new byte[16];
                System.arraycopy(bytes, 0, prefix, 0, 8);
                return InetAddress.getByAddress(prefix).getHostAddress() + "/64";
            }
            return InetAddress.getByAddress(bytes).getHostAddress();
        } catch (UnknownHostException e) {
            return "unknown";
        }
    }
}
