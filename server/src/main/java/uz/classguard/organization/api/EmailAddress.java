package uz.classguard.organization.api;

/**
 * E-mail address in the canonical form of SRS §6.1: {@code A}–{@code Z} become {@code a}–{@code z}, other characters
 * stay as they are. "Valid" is checked conservatively: at most 254 characters, exactly one {@code @}, a local part of
 * 1 to 64 characters, a domain of labels separated by dots with at least one dot, no space and no control character.
 * No mail is sent to check it.
 */
public record EmailAddress(String value) {

    static final String FIELD = "email";

    public EmailAddress {
        if (!valid(value)) {
            throw new InvalidInput(FIELD);
        }
    }

    /** Converts typed text to the canonical form, or refuses it with the given field name. */
    public static EmailAddress parse(String typed, String field) {
        if (typed == null) {
            throw new InvalidInput(field);
        }
        try {
            return new EmailAddress(Ascii.lower(typed));
        } catch (InvalidInput e) {
            throw new InvalidInput(field);
        }
    }

    private static boolean valid(String value) {
        if (value == null || value.length() < 3 || value.length() > 254) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (Character.isWhitespace(c) || Character.isISOControl(c) || Character.isSpaceChar(c)
                    || (c >= 'A' && c <= 'Z')) {
                return false;
            }
        }
        int at = value.indexOf('@');
        if (at < 1 || at > 64 || at != value.lastIndexOf('@')) {
            return false;
        }
        String domain = value.substring(at + 1);
        if (domain.length() < 3 || !domain.contains(".") || domain.startsWith(".") || domain.endsWith(".")
                || domain.contains("..")) {
            return false;
        }
        return true;
    }

    @Override
    public String toString() {
        return value;
    }
}
