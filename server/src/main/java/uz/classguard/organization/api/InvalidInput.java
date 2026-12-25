package uz.classguard.organization.api;

/**
 * A value that does not have the required form (422, SRS §6.1). The message names only the field, never the typed
 * text, because people sometimes type a secret into the wrong field.
 */
public final class InvalidInput extends IllegalArgumentException {

    private static final long serialVersionUID = 1L;

    private final String field;

    public InvalidInput(String field) {
        super("invalid value: " + field);
        this.field = field;
    }

    public String field() {
        return field;
    }
}
