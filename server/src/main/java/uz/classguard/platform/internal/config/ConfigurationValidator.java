package uz.classguard.platform.internal.config;

import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.core.env.PropertyResolver;
import uz.classguard.platform.internal.secret.Secret;
import uz.classguard.platform.internal.secret.SecretFileException;
import uz.classguard.platform.internal.secret.SecretFilePolicy;

/**
 * Checks every configuration value at the start (M1 part 2). Every value is read as text and checked here,
 * so that no error message of a converter can show a value. A message names the key and the reason only.
 */
public final class ConfigurationValidator {

    public static final String SERVER_ADDRESS = "classguard.server.address";
    public static final String SERVER_PORT = "classguard.server.port";
    public static final String TLS_CERTIFICATE_FILE = "classguard.tls.certificate-file";
    public static final String TLS_PRIVATE_KEY_FILE = "classguard.tls.private-key-file";
    public static final String APP_DB_URL = "classguard.database.application.url";
    public static final String APP_DB_USERNAME = "classguard.database.application.username";
    public static final String APP_DB_PASSWORD_FILE = "classguard.database.application.password-file";
    public static final String MIGRATION_DB_URL = "classguard.database.migration.url";
    public static final String MIGRATION_DB_USERNAME = "classguard.database.migration.username";
    public static final String MIGRATION_DB_PASSWORD_FILE = "classguard.database.migration.password-file";
    /** Public certificate of the authority that signed the database certificate (part 3, P3-7 A). */
    public static final String DB_CA_CERTIFICATE_FILE = "classguard.database.ca-certificate-file";

    /** M1 is local only: the server listens only on a loopback address (D-81, D-91). */
    private static final List<String> LOOPBACK = List.of("127.0.0.1", "::1");
    private static final Pattern DB_USER = Pattern.compile("[a-z_][a-z0-9_]{0,62}");
    private static final Pattern JDBC_URL = Pattern.compile("jdbc:postgresql://[A-Za-z0-9.\\[\\]:-]+(:[0-9]{1,5})?/[A-Za-z0-9_]+");
    /** M1 is local only: the database is reached on a loopback address (D-81; part 3, C-15). */
    private static final Pattern LOOPBACK_JDBC_URL = Pattern.compile(
            "jdbc:postgresql://(127\\.0\\.0\\.1|localhost|\\[::1\\])(:[0-9]{1,5})?/[A-Za-z0-9_]+");

    private final SecretFilePolicy secretFiles;

    public ConfigurationValidator(SecretFilePolicy secretFiles) {
        this.secretFiles = secretFiles;
    }

    /**
     * Checks all values and returns them.
     *
     * @throws ConfigurationException listing every refused key with its reason
     */
    public ClassGuardConfiguration validate(PropertyResolver properties) {
        List<String> problems = new ArrayList<>();

        String address = required(properties, SERVER_ADDRESS, problems);
        if (address != null && !LOOPBACK.contains(address)) {
            problems.add(SERVER_ADDRESS + ": must be a loopback address (127.0.0.1 or ::1)");
        }
        Integer port = port(properties, problems);

        Path certificate = plainFile(properties, TLS_CERTIFICATE_FILE, problems);
        Path privateKey = secretFile(properties, TLS_PRIVATE_KEY_FILE, problems);

        DatabaseAccount application = account(properties, APP_DB_URL, APP_DB_USERNAME, APP_DB_PASSWORD_FILE,
                problems);
        DatabaseAccount migration = account(properties, MIGRATION_DB_URL, MIGRATION_DB_USERNAME,
                MIGRATION_DB_PASSWORD_FILE, problems);
        if (application != null && migration != null) {
            if (application.username().equals(migration.username())) {
                problems.add(MIGRATION_DB_USERNAME + ": must differ from " + APP_DB_USERNAME
                        + " (separate accounts, D-93, D-94)");
            }
            if (sameFile(application.passwordFile(), migration.passwordFile())) {
                problems.add(MIGRATION_DB_PASSWORD_FILE + ": must differ from " + APP_DB_PASSWORD_FILE
                        + " (one secret file per account, D-105)");
            }
        }

        Path databaseCa = plainFile(properties, DB_CA_CERTIFICATE_FILE, problems);

        if (!problems.isEmpty()) {
            throw new ConfigurationException(problems);
        }
        return new ClassGuardConfiguration(address, port, certificate, privateKey, application, migration,
                databaseCa);
    }

    /** Same file also under another name (hard link): compared by device and inode, not by path. */
    private static boolean sameFile(Path first, Path second) {
        try {
            return Files.isSameFile(first, second);
        } catch (java.io.IOException e) {
            return true; // cannot be told apart: refuse rather than accept a shared secret
        }
    }

    private static String required(PropertyResolver properties, String key, List<String> problems) {
        String value = properties.getProperty(key);
        if (value == null || value.isBlank()) {
            problems.add(key + ": missing");
            return null;
        }
        return value.trim();
    }

    private static Integer port(PropertyResolver properties, List<String> problems) {
        String value = required(properties, SERVER_PORT, problems);
        if (value == null) {
            return null;
        }
        try {
            int port = Integer.parseInt(value);
            if (port < 0 || port > 65535) {
                problems.add(SERVER_PORT + ": out of range (0 to 65535)");
                return null;
            }
            return port;
        } catch (NumberFormatException e) {
            problems.add(SERVER_PORT + ": not a number");
            return null;
        }
    }

    private static Path plainFile(PropertyResolver properties, String key, List<String> problems) {
        String value = required(properties, key, problems);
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

    private Path secretFile(PropertyResolver properties, String key, List<String> problems) {
        try {
            return secretFiles.check(key, properties.getProperty(key));
        } catch (SecretFileException e) {
            problems.add(e.getMessage());
            return null;
        }
    }

    private DatabaseAccount account(PropertyResolver properties, String urlKey, String userKey, String fileKey,
            List<String> problems) {
        String url = required(properties, urlKey, problems);
        if (url != null) {
            if (url.toLowerCase(Locale.ROOT).contains("password") || url.contains("?")) {
                problems.add(urlKey + ": must not contain parameters or credentials");
                url = null;
            } else if (!JDBC_URL.matcher(url).matches()) {
                problems.add(urlKey + ": not a PostgreSQL JDBC address (jdbc:postgresql://host:port/database)");
                url = null;
            } else if (!LOOPBACK_JDBC_URL.matcher(url).matches()) {
                problems.add(urlKey + ": the database host must be a loopback address in M1 (127.0.0.1, localhost, [::1])");
                url = null;
            }
        }
        String username = required(properties, userKey, problems);
        if (username != null && !DB_USER.matcher(username).matches()) {
            problems.add(userKey + ": not a valid database account name");
            username = null;
        }
        Path passwordFile = null;
        try {
            Secret secret = secretFiles.read(fileKey, properties.getProperty(fileKey));
            secret.destroy(); // only checked here; the database connection reads it again (part 3)
            passwordFile = secretFiles.check(fileKey, properties.getProperty(fileKey));
        } catch (SecretFileException e) {
            problems.add(e.getMessage());
        }
        if (url == null || username == null || passwordFile == null) {
            return null;
        }
        return new DatabaseAccount(url, username, passwordFile);
    }
}
