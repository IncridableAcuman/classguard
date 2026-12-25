package uz.classguard.enrollment.internal;

/** A value of a request is not allowed (422 {@code invalid_value} with the field, SRS §6.1). */
public final class EnrollmentInvalid extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final String field;

    public EnrollmentInvalid(String field) {
        super("invalid value: " + field, null, false, false);
        this.field = field;
    }

    public String field() {
        return field;
    }
}
