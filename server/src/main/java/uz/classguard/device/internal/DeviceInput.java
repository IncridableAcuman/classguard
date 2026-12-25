package uz.classguard.device.internal;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;
import uz.classguard.organization.api.InvalidInput;

/** Checks of request values shared by the device services; every refusal names the field (422). */
final class DeviceInput {

    private DeviceInput() {
    }

    /** Free text: 1 to {@code max} characters, not blank, no control character. */
    static String text(String value, int max, String field) {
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

    static int limit(Integer limit, int standard, int max) {
        if (limit == null) {
            return standard;
        }
        if (limit < 1 || limit > max) {
            throw new InvalidInput("limit");
        }
        return limit;
    }

    static String encode(String plain) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(plain.getBytes(StandardCharsets.UTF_8));
    }

    static String decode(String cursor) {
        if (cursor == null || cursor.length() > 600 || !cursor.matches("[A-Za-z0-9_-]+")) {
            throw new InvalidInput("cursor");
        }
        try {
            return new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            throw new InvalidInput("cursor");
        }
    }

    /** Kind, key and identity of a decoded cursor; the key may itself contain the separator. */
    static String[] parts(String plain) {
        int first = plain.indexOf('|');
        int last = plain.lastIndexOf('|');
        if (first < 1 || last <= first) {
            throw new InvalidInput("cursor");
        }
        return new String[] {plain.substring(0, first), plain.substring(first + 1, last), plain.substring(last + 1)};
    }

    static UUID uuid(String value, String field) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new InvalidInput(field);
        }
    }
}
