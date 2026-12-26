package uz.classguard.audit.api;

/**
 * Families of failure records with their own limit of single records per log (FR-AUD-004/1): failed sign-ins, and
 * refused enrollments (D-160: "single records up to the FR-AUD-004 limits, then 15-minute summaries"). A family counts
 * only its own records, so enrollment refusals never use up the share of failed sign-ins and the other way round.
 */
public enum FailureFamily {
    /** Actions {@code signin.*} except {@code signin.succeeded}. */
    SIGN_IN("starts_with(action, 'signin.') AND action <> 'signin.succeeded'"),
    /** The action {@code enrollment.refused}. */
    ENROLLMENT("action = 'enrollment.refused'");

    private final String condition;

    FailureFamily(String condition) {
        this.condition = condition;
    }

    /** Fixed SQL condition on the action column; never contains a value from a request. */
    public String condition() {
        return condition;
    }

    /** True when the action belongs to this family. */
    public boolean contains(String action) {
        return switch (this) {
            // The success is the only signin action outside this family.
            case SIGN_IN -> action.startsWith("signin.") && !action.substring("signin.".length()).equals("succeeded");
            case ENROLLMENT -> action.equals("enrollment.refused");
        };
    }
}
