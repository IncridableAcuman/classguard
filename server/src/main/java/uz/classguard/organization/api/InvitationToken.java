package uz.classguard.organization.api;

import java.util.Objects;

/**
 * The secret of an invitation link, shown once to the person who created it and never stored (the database keeps
 * only its SHA-256 hash, DATABASE_ARCHITECTURE §4). {@link #toString()} never shows it.
 */
public final class InvitationToken {

    private final String value;

    public InvitationToken(String value) {
        this.value = Objects.requireNonNull(value, "value");
    }

    /** The secret itself, for the one answer that shows the link. */
    public String reveal() {
        return value;
    }

    @Override
    public String toString() {
        return "InvitationToken[hidden]";
    }
}
