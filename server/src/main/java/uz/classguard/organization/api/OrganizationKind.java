package uz.classguard.organization.api;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * The kind of an organization (D-288). Guardix serves any organization; the kind only chooses the words the console
 * uses (lessons and classrooms in education, sessions and rooms elsewhere). It never changes what a user may do.
 */
public enum OrganizationKind {
    SCHOOL("school"),
    COLLEGE("college"),
    COMPANY("company"),
    GOVERNMENT("government"),
    OTHER("other");

    /** The kind of an organization created without one, and of every organization before D-288. */
    public static final OrganizationKind DEFAULT = SCHOOL;

    private final String code;

    OrganizationKind(String code) {
        this.code = code;
    }

    /** The value stored in {@code app.organization.kind} and used by the API. */
    public String code() {
        return code;
    }

    /** The kind with this code, or empty for an unknown or missing one. */
    public static Optional<OrganizationKind> of(String code) {
        return Arrays.stream(values()).filter(k -> k.code.equals(code)).findFirst();
    }

    /** Every code, in declaration order (the CHECK constraint of change file 0087 lists the same). */
    public static List<String> codes() {
        return Arrays.stream(values()).map(OrganizationKind::code).toList();
    }
}
