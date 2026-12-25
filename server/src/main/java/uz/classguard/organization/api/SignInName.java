package uz.classguard.organization.api;

import java.util.regex.Pattern;

/**
 * Sign-in name of an organization in the canonical form of SRS §6.1, the only rule for it: {@code A}–{@code Z} become
 * {@code a}–{@code z}; every other character outside {@code a}–{@code z}, {@code 0}–{@code 9} and {@code -} is refused
 * and never replaced (also similar letters of other alphabets and spaces); 3 to 40 characters; {@code -} not at the
 * beginning or the end. The conversion does not depend on the language settings.
 */
public record SignInName(String value) {

    static final String FIELD = "signInName";
    private static final Pattern FORM = Pattern.compile("[a-z0-9][a-z0-9-]{1,38}[a-z0-9]");

    public SignInName {
        if (value == null || !FORM.matcher(value).matches()) {
            throw new InvalidInput(FIELD);
        }
    }

    /** Converts typed text to the canonical form, or refuses it. */
    public static SignInName parse(String typed) {
        if (typed == null) {
            throw new InvalidInput(FIELD);
        }
        return new SignInName(Ascii.lower(typed));
    }

    @Override
    public String toString() {
        return value;
    }
}
