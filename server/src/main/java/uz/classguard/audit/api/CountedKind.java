package uz.classguard.audit.api;

/** Kinds counted in the 15-minute windows of FR-AUD-004/2 instead of single records. */
public enum CountedKind {
    /** Failures above the limit of single records. */
    OVER_LIMIT,
    /** Attempts refused during a waiting time. */
    BLOCKED,
    /** Starts of a waiting time combined because their share is used up. */
    COMBINED_START,
    /** Failures that start no waiting time (K-7) and are not recorded singly. */
    NO_WAIT,
    /** Refused enrollments above the limit of single records (FR-DEV-002/3, FR-AUD-004/2, D-160), apart from sign-in. */
    ENROLLMENT_REFUSED;

    String column() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
