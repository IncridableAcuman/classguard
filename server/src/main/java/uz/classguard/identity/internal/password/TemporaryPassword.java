package uz.classguard.identity.internal.password;

import java.security.SecureRandom;

/**
 * The one-time password an administrator hands over (PO decision 2026-12-26: no sign-up, no invitation link). Four
 * groups of four characters from an alphabet without look-alikes (no 0/O, 1/l/I), e.g. {@code k7Rm-xP3d-Ws9q-HtZ4}:
 * 16 random characters of 55, about 92 bits. It is shown once in the answer that created it and stored only as a hash;
 * the account must replace it at its first sign-in. Never logged or recorded.
 */
public final class TemporaryPassword {

    static final String ALPHABET = "abcdefghijkmnopqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private TemporaryPassword() {
    }

    public static String generate() {
        while (true) {
            StringBuilder value = new StringBuilder(19);
            for (int i = 0; i < 16; i++) {
                if (i > 0 && i % 4 == 0) {
                    value.append('-');
                }
                value.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
            }
            String password = value.toString();
            if (PasswordRule.acceptable(password)) {
                return password;
            }
        }
    }
}
