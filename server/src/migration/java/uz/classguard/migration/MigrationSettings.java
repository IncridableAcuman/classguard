package uz.classguard.migration;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import uz.classguard.platform.internal.secret.SecretFileException;
import uz.classguard.platform.internal.secret.SecretFilePolicy;

/**
 * Settings of the migration program (D-94), read only from its own command arguments ({@code --key=value}).
 * The secret comes only from a file that follows the rules of D-105 and D-113 (owner = the user that runs the
 * program, so with P3-11 the user {@code classguard-migrate}). Messages name the key and the reason, never a
 * value. The checks "both accounts with the same name" (AT-195) and "one file for both accounts, also through a
 * hard link" (AT-196) moved here from the server (D-119).
 */
record MigrationSettings(String url, String username, Path passwordFile, Path caCertificateFile) {

    static final String URL = "classguard.migration.url";
    static final String USERNAME = "classguard.migration.username";
    static final String PASSWORD_FILE = "classguard.migration.password-file";
    static final String CA_CERTIFICATE_FILE = "classguard.migration.ca-certificate-file";
    /** Optional: the secret file of the server, only to prove that the two accounts do not share one file. */
    static final String APPLICATION_PASSWORD_FILE = "classguard.migration.application-password-file";

    /** The application account of the product: the change files grant its rights to this name. */
    static final String APPLICATION_ROLE = "classguard_app";

    private static final Set<String> KEYS = Set.of(URL, USERNAME, PASSWORD_FILE, CA_CERTIFICATE_FILE,
            APPLICATION_PASSWORD_FILE);
    private static final Pattern DB_USER = Pattern.compile("[a-z_][a-z0-9_]{0,62}");
    /** D-287: a loopback or a remote host (such as a hosted PostgreSQL); TLS verify-full stays required. */
    private static final Pattern DATABASE_JDBC_URL = Pattern.compile(
            "jdbc:postgresql://([A-Za-z0-9]([A-Za-z0-9-]*[A-Za-z0-9])?(\\.[A-Za-z0-9]([A-Za-z0-9-]*[A-Za-z0-9])?)*|\\[[0-9A-Fa-f:]+\\])(:[0-9]{1,5})?/[A-Za-z0-9_]+");

    /**
     * Reads and checks all arguments.
     *
     * @throws MigrationException with exit code {@link MigrationException#CONFIGURATION} listing every problem
     */
    static MigrationSettings parse(String[] arguments, SecretFilePolicy secretFiles) {
        List<String> problems = new ArrayList<>();
        Map<String, String> values = new LinkedHashMap<>();
        for (String argument : arguments) {
            int equals = argument.indexOf('=');
            String key = argument.startsWith("--") && equals > 2 ? argument.substring(2, equals) : null;
            if (key == null) {
                problems.add("argument " + (values.size() + problems.size() + 1) + ": not of the form --key=value");
            } else if (!KEYS.contains(key)) {
                problems.add(key + ": unknown setting (a secret is given only as a file, D-105)");
            } else if (values.putIfAbsent(key, argument.substring(equals + 1)) != null) {
                problems.add(key + ": given more than once");
            }
        }

        String url = required(values, URL, problems);
        if (url != null && (url.contains("?") || url.toLowerCase(java.util.Locale.ROOT).contains("password"))) {
            problems.add(URL + ": must not contain parameters or credentials");
        } else if (url != null && !DATABASE_JDBC_URL.matcher(url).matches()) {
            problems.add(URL + ": must be jdbc:postgresql://<host>:<port>/<database>");
        }

        String username = required(values, USERNAME, problems);
        if (username != null && !DB_USER.matcher(username).matches()) {
            problems.add(USERNAME + ": not a valid database account name");
        } else if (APPLICATION_ROLE.equals(username)) {
            // AT-195 (moved from the server, D-119): the two accounts are separate (D-93, D-94).
            problems.add(USERNAME + ": must differ from the application account (separate accounts, D-93, D-94)");
        }

        Path passwordFile = null;
        if (required(values, PASSWORD_FILE, problems) != null) {
            try {
                secretFiles.read(PASSWORD_FILE, values.get(PASSWORD_FILE)).destroy();
                passwordFile = secretFiles.check(PASSWORD_FILE, values.get(PASSWORD_FILE));
            } catch (SecretFileException e) {
                problems.add(e.getMessage());
            }
        }

        Path caCertificate = plainFile(values, CA_CERTIFICATE_FILE, problems);

        String applicationFile = values.get(APPLICATION_PASSWORD_FILE);
        if (applicationFile != null && passwordFile != null && sameFile(passwordFile, applicationFile)) {
            // AT-196 (moved from the server, D-119; D-105): one secret file per account, also through a hard link.
            problems.add(PASSWORD_FILE + ": must differ from " + APPLICATION_PASSWORD_FILE
                    + " (one secret file per account, D-105)");
        }

        if (!problems.isEmpty()) {
            throw new MigrationException(MigrationException.CONFIGURATION,
                    "migration settings refused: " + String.join("; ", problems));
        }
        return new MigrationSettings(url, username, passwordFile, caCertificate);
    }

    /**
     * Same file also under another name (hard link): compared by device and inode. A file that cannot be examined
     * counts as the same one, so that a shared secret is never accepted. With separate system users (P3-11) the
     * key is left out: each program only accepts a file owned by its own user (D-113), so one file cannot serve
     * both.
     */
    private static boolean sameFile(Path migrationFile, String applicationFile) {
        try {
            return Files.isSameFile(migrationFile, Path.of(applicationFile));
        } catch (IOException | InvalidPathException | SecurityException e) {
            return true;
        }
    }

    private static String required(Map<String, String> values, String key, List<String> problems) {
        String value = values.get(key);
        if (value == null || value.isBlank()) {
            problems.add(key + ": missing");
            return null;
        }
        return value.trim();
    }

    private static Path plainFile(Map<String, String> values, String key, List<String> problems) {
        String value = required(values, key, problems);
        if (value == null) {
            return null;
        }
        try {
            Path path = Path.of(value);
            if (!path.isAbsolute()) {
                problems.add(key + ": not an absolute path");
                return null;
            }
            if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) || !Files.isReadable(path)) {
                problems.add(key + ": not a readable regular file");
                return null;
            }
            return path;
        } catch (InvalidPathException e) {
            problems.add(key + ": not a valid path");
            return null;
        }
    }
}
