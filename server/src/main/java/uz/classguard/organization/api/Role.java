package uz.classguard.organization.api;

import java.util.Locale;

/** The fixed roles of an organization (SRS §2, ADR: roles have no table). */
public enum Role {
    OWNER, IT_ADMINISTRATOR, READ_ONLY;

    /** Code as stored. */
    public String code() {
        return name().toLowerCase(Locale.ROOT);
    }
}
