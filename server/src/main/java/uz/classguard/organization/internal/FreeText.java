package uz.classguard.organization.internal;

import uz.classguard.organization.api.InvalidInput;

/** Free text of SRS §6.1 (display name, reason, recovery contact, name of a person): never converted. */
final class FreeText {

    private FreeText() {
    }

    /**
     * @return the value unchanged: 1 to {@code max} characters, not blank, no control character
     * @throws InvalidInput naming {@code field} otherwise
     */
    static String check(String value, int max, String field) {
        if (value == null || value.isBlank() || value.length() > max) {
            throw new InvalidInput(field);
        }
        for (int i = 0; i < value.length(); i++) {
            if (Character.isISOControl(value.charAt(i))) {
                throw new InvalidInput(field);
            }
        }
        return value;
    }
}
