package uz.classguard.identity.internal.password;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * FR-ORG-002/3 (also for every new password): at least 12 characters, at most 128 (bounded work for Argon2id), and not
 * in the list of common passwords ({@code common-passwords.txt}, compared without regard to case), and not a single
 * repeated character. The password itself never appears in an exception, a log or a record.
 */
public final class PasswordRule {

    public static final int MIN = 12;
    public static final int MAX = 128;

    private static final Set<String> COMMON = load();

    private PasswordRule() {
    }

    /** Whether the password may be set. */
    public static boolean acceptable(String password) {
        if (password == null) {
            return false;
        }
        int length = password.codePointCount(0, password.length());
        if (length < MIN || length > MAX) {
            return false;
        }
        if (password.codePoints().distinct().count() == 1) {
            return false;
        }
        return !COMMON.contains(password.toLowerCase(Locale.ROOT));
    }

    private static Set<String> load() {
        Set<String> common = new HashSet<>();
        try (InputStream in = PasswordRule.class.getResourceAsStream("/uz/classguard/identity/common-passwords.txt")) {
            if (in == null) {
                throw new IllegalStateException("common-passwords.txt missing");
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                String value = line.strip();
                if (!value.isEmpty() && !value.startsWith("#")) {
                    common.add(value.toLowerCase(Locale.ROOT));
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return Set.copyOf(common);
    }
}
