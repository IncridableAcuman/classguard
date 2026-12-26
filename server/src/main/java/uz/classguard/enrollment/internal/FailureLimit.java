package uz.classguard.enrollment.internal;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.HexFormat;
import java.util.OptionalLong;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The limit of failed enrollments per network address (D-159, NFR-SEC-005: 10 failures per address in 15 minutes,
 * then 429 with a waiting time). Kept in memory (ADR-014): a restart resets it, which is acceptable because tokens have
 * 256 random bits; the limit protects the database and the audit log, not the secret.
 * <ul>
 * <li>The key is the direct connection address, never a header (no proxy in front, SECURITY_ARCHITECTURE §8); IPv6
 * addresses count by their /64 network, as at sign-in (FR-IAM-003).</li>
 * <li>Check and count are one atomic step: a request reserves a place before its work and gives it back afterwards,
 * counting a failure if it failed. Parallel requests can therefore never exceed the limit.</li>
 * <li>Memory is bounded: at most {@link #MAX_ADDRESSES} addresses are tracked; when that many are tracked, a new
 * address is refused like a limited one until entries expire.</li>
 * </ul>
 */
final class FailureLimit {

    static final int MAX_FAILURES = 10;
    static final Duration WINDOW = Duration.ofMinutes(15);
    static final int MAX_ADDRESSES = 100_000;

    /** Failure times and running requests of one address. Guarded by the map's compute. */
    private static final class Entry {
        final Deque<Instant> failures = new ArrayDeque<>();
        int running;
    }

    /** A reserved place; {@link #finish} must be called exactly once. */
    final class Ticket {
        private final String key;
        private boolean finished;

        private Ticket(String key) {
            this.key = key;
        }

        /** Gives the place back; a failure is counted for the address. */
        void finish(boolean failed) {
            if (finished) {
                return;
            }
            finished = true;
            Instant now = clock.instant();
            entries.computeIfPresent(key, (k, e) -> {
                e.running--;
                if (failed) {
                    e.failures.addLast(now);
                }
                purge(e, now);
                return e.failures.isEmpty() && e.running == 0 ? null : e;
            });
        }
    }

    /** Either a place to proceed, or the seconds to wait. */
    record Decision(Ticket ticket, long retryAfterSeconds) {
        boolean allowed() {
            return ticket != null;
        }
    }

    private final ConcurrentHashMap<String, Entry> entries = new ConcurrentHashMap<>();
    private final Clock clock;

    FailureLimit(Clock clock) {
        this.clock = clock;
    }

    /** Reserves a place for one attempt from {@code address}, or says how long to wait. */
    Decision acquire(String address) {
        String key = key(address);
        Instant now = clock.instant();
        long[] wait = {0};
        boolean[] full = {false};
        Ticket ticket = new Ticket(key);
        entries.compute(key, (k, e) -> {
            if (e == null) {
                if (entries.size() >= MAX_ADDRESSES) {
                    full[0] = true;
                    return null;
                }
                e = new Entry();
            }
            purge(e, now);
            if (e.failures.size() + e.running >= MAX_FAILURES) {
                OptionalLong until = waitSeconds(e, now);
                wait[0] = until.orElse(1);
                return e.failures.isEmpty() && e.running == 0 ? null : e;
            }
            e.running++;
            return e;
        });
        if (full[0]) {
            return new Decision(null, WINDOW.toSeconds());
        }
        return wait[0] > 0 ? new Decision(null, wait[0]) : new Decision(ticket, 0);
    }

    /** Number of tracked addresses (tests). */
    int tracked() {
        return entries.size();
    }

    private static void purge(Entry e, Instant now) {
        Instant start = now.minus(WINDOW);
        while (!e.failures.isEmpty() && !e.failures.peekFirst().isAfter(start)) {
            e.failures.removeFirst();
        }
    }

    /** Seconds until the oldest failure leaves the window (at least 1); empty if only running requests block. */
    private static OptionalLong waitSeconds(Entry e, Instant now) {
        if (e.failures.isEmpty()) {
            return OptionalLong.empty();
        }
        long seconds = Duration.between(now, e.failures.peekFirst().plus(WINDOW)).toSeconds() + 1;
        return OptionalLong.of(Math.max(1, seconds));
    }

    /** IPv4 as it is; IPv6 by its /64 network; anything else as one shared key. */
    static String key(String address) {
        if (address == null) {
            return "unknown";
        }
        try {
            if (address.indexOf(':') < 0 && !address.matches("[0-9.]+")) {
                return "unknown";
            }
            byte[] bytes = InetAddress.getByName(address).getAddress();
            if (bytes.length == 16) {
                return "v6:" + HexFormat.of().formatHex(Arrays.copyOf(bytes, 8));
            }
            return "v4:" + HexFormat.of().formatHex(bytes);
        } catch (UnknownHostException e) {
            return "unknown";
        }
    }
}
