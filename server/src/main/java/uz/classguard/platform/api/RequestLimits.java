package uz.classguard.platform.api;

import java.time.Duration;
import java.util.List;

/**
 * The request limits of the service (NFR-SEC-005, D-159, map 18.7, D-233) and how often each refused a request. The
 * counts are kept in memory per hour for the last 24 hours (ADR-014): no account, address or device is kept, and
 * they start again from zero when the server starts. The Platform Operator sees them on the operations view.
 */
public interface RequestLimits {

    /** Each limit with its allowance, window and what it counts per. */
    enum Limit {
        /** Signed-in console and API token requests, per user (D-159). */
        CONSOLE("console", 300, Duration.ofMinutes(1), "user"),
        /** Agent requests after enrollment, per device key: 10 a minute on average (NFR-SEC-005, D-233). */
        AGENT("agent", 100, Duration.ofMinutes(10), "device"),
        /** Failed enrollments, per network (D-159). */
        ENROLLMENT("enrollment", 10, Duration.ofMinutes(15), "network"),
        /** Contact form of the landing page, per network. */
        INQUIRY("inquiry", 5, Duration.ofHours(1), "network");

        private final String key;
        private final int max;
        private final Duration window;
        private final String per;

        Limit(String key, int max, Duration window, String per) {
            this.key = key;
            this.max = max;
            this.window = window;
            this.per = per;
        }

        public String key() {
            return key;
        }

        public int max() {
            return max;
        }

        public Duration window() {
            return window;
        }

        public String per() {
            return per;
        }
    }

    /** A limit with its refusals in the running clock hour (UTC) and in the last 24 hours. */
    record Status(Limit limit, long refusedThisHour, long refusedLastDay) {
    }

    /** Counts one request the limit refused. Never throws. */
    void refused(Limit limit);

    /** Every limit, in the order of {@link Limit}. */
    List<Status> status();

    /** Counts nothing, for code built without a server (tests). */
    RequestLimits NONE = new RequestLimits() {
        @Override
        public void refused(Limit limit) {
        }

        @Override
        public List<Status> status() {
            return java.util.Arrays.stream(Limit.values()).map(l -> new Status(l, 0, 0)).toList();
        }
    };
}
