package uz.classguard.enrollment.internal;

import java.security.SecureRandom;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Values of room enrollment codes (D-176): 160 bits from {@link SecureRandom} in Base32 (RFC 4648 alphabet, 32
 * characters), shown in eight groups of four separated by "-" so that a person can read it into an installer command
 * line. The agent may send it with or without the dashes and spaces, in any case; {@link #normalize} gives the one form
 * whose SHA-256 hex the database keeps.
 */
final class RoomCodeSecrets {

    static final int BYTES = 20;
    static final int LENGTH = 32;
    private static final char[] ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567".toCharArray();
    private static final Pattern NORMAL = Pattern.compile("[A-Z2-7]{32}");
    private static final SecureRandom RANDOM = new SecureRandom();

    private RoomCodeSecrets() {
    }

    /** A new code in its shown form ({@code ABCD-EFGH-…}). */
    static String newValue() {
        byte[] bytes = new byte[BYTES];
        RANDOM.nextBytes(bytes);
        String plain = base32(bytes);
        StringBuilder shown = new StringBuilder(LENGTH + 7);
        for (int i = 0; i < LENGTH; i += 4) {
            if (i > 0) {
                shown.append('-');
            }
            shown.append(plain, i, i + 4);
        }
        return shown.toString();
    }

    /** The normal form (32 Base32 capitals), or {@code null} when the value cannot be a code. */
    static String normalize(String value) {
        if (value == null || value.length() > 80) {
            return null;
        }
        String plain = value.replace("-", "").replace(" ", "").toUpperCase(Locale.ROOT);
        return NORMAL.matcher(plain).matches() ? plain : null;
    }

    /** SHA-256 hex of the normal form of a value that {@link #normalize} accepted. */
    static String hash(String normal) {
        return TokenSecrets.hash(normal);
    }

    static String base32(byte[] bytes) {
        StringBuilder out = new StringBuilder((bytes.length * 8 + 4) / 5);
        int buffer = 0;
        int bits = 0;
        for (byte b : bytes) {
            buffer = (buffer << 8) | (b & 0xff);
            bits += 8;
            while (bits >= 5) {
                out.append(ALPHABET[(buffer >> (bits - 5)) & 31]);
                bits -= 5;
            }
        }
        if (bits > 0) {
            out.append(ALPHABET[(buffer << (5 - bits)) & 31]);
        }
        return out.toString();
    }
}
