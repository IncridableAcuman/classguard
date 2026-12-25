package uz.classguard.platform.api;

/**
 * Counting of requests refused with 503 (NFR-OBS-004, D-70, D-76, D-135): only in memory, written once per hour to
 * the own telemetry table, apart from audit log and server log. Counting never blocks, fails or changes the answer.
 */
public interface RefusedRequests {

    /** Kinds of refusal; the stored name is {@link #stored()}. No answer shows which kind holds. */
    enum Kind {
        /** Overload of the password calculation (FR-IAM-001/5). */
        OVERLOADED("overloaded"),
        /** Storage state or a storage failure (FR-IAM-001/7, /8, FR-AUD-004/6). */
        STORAGE("storage"),
        /** Counting table at its limit (D-76); not produced before D-68 gives the limit. */
        TABLE_FULL("table_full");

        private final String stored;

        Kind(String stored) {
            this.stored = stored;
        }

        public String stored() {
            return stored;
        }
    }

    /** Counting that drops everything, for code built without a server (tests, separate programs). */
    RefusedRequests NONE = kind -> {
    };

    /** Counts one refused request of this kind. Never throws. */
    void count(Kind kind);
}
