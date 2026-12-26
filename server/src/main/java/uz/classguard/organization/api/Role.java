package uz.classguard.organization.api;

import java.util.Locale;

/**
 * The roles of an organization: three built-in roles (SRS §5) and {@code CUSTOM}, a role of the organization's own
 * table {@code app.custom_role} (D-185).
 */
public enum Role {
    OWNER, IT_ADMINISTRATOR, READ_ONLY, CUSTOM;

    /** Code as stored. */
    public String code() {
        return name().toLowerCase(Locale.ROOT);
    }
}
