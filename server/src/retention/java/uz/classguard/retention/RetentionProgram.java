package uz.classguard.retention;

import com.zaxxer.hikari.HikariDataSource;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import uz.classguard.audit.internal.AuditLogs;
import uz.classguard.audit.internal.retention.AuditRetention;
import uz.classguard.enrollment.internal.retention.EnrollmentTokenRetention;
import uz.classguard.identity.internal.retention.SignInFailureRetention;
import uz.classguard.platform.api.StorageException;
import uz.classguard.platform.internal.config.DatabaseAccount;
import uz.classguard.platform.internal.secret.SecretFileException;
import uz.classguard.platform.internal.secret.SecretFilePolicy;
import uz.classguard.platform.internal.storage.DataSourceFactory;
import uz.classguard.platform.internal.storage.JdbcStorage;
import uz.classguard.platform.internal.storage.PoolSettings;
import uz.classguard.platform.internal.storage.StructureVersion;
import uz.classguard.platform.internal.storage.TestMark;

/**
 * The retention program of Guardix (DATABASE_ARCHITECTURE §3: separate program, daily, own account and system
 * user). It deletes failed sign-ins after 24 hours (D-41, D-53) and enrollment tokens 30 days after their end (SRS
 * §7.1, one organization after the other), and records each run in the audit log. It is
 * started by command (later by a daily timer) and in tests; the server never runs it.
 * <p>
 * Settings only as {@code --key=value} arguments; the secret only from a file (D-105, D-113). The program refuses the
 * application account, an account with superuser or row-rule bypass, a database with the test mark (AT-004) and
 * another structure version than its own build's. Exit codes: 0 done; 2 settings refused; 3 database refused or
 * failed. Messages name the reason, never a value.
 */
public final class RetentionProgram {

    static final String URL = "classguard.retention.url";
    static final String USERNAME = "classguard.retention.username";
    static final String PASSWORD_FILE = "classguard.retention.password-file";
    static final String CA_CERTIFICATE_FILE = "classguard.retention.ca-certificate-file";
    /** Optional: seconds to open the connection (PoolSettings#connectTimeoutProblem). */
    static final String CONNECT_TIMEOUT = "classguard.retention.connect-timeout";
    static final int CONFIGURATION = 2;
    static final int DATABASE = 3;

    private static final Set<String> KEYS = Set.of(URL, USERNAME, PASSWORD_FILE, CA_CERTIFICATE_FILE, CONNECT_TIMEOUT);
    private static final Pattern DB_USER = Pattern.compile("[a-z_][a-z0-9_]{0,62}");
    /** D-287: a loopback or a remote host (such as a hosted PostgreSQL); TLS verify-full stays required. */
    private static final Pattern DATABASE_JDBC_URL = Pattern.compile(
            "jdbc:postgresql://([A-Za-z0-9]([A-Za-z0-9-]*[A-Za-z0-9])?(\\.[A-Za-z0-9]([A-Za-z0-9-]*[A-Za-z0-9])?)*|\\[[0-9A-Fa-f:]+\\])(:[0-9]{1,5})?/[A-Za-z0-9_]+");

    /**
     * What the program accepts of the test mark (AT-004): a refusal or {@code null}. This program has only
     * {@link #NORMAL}; the rule that requires the mark exists only in the insecure-test build.
     */
    interface MarkRule {
        String refusal(boolean marked);
    }

    static final MarkRule NORMAL = marked -> marked ? "this database has the test mark; the normal retention program"
            + " does not run on a test database" : null;

    private RetentionProgram() {
    }

    public static void main(String[] arguments) {
        System.exit(run(arguments, System.out, System.err));
    }

    /** Runs the program and returns its exit code; never throws. */
    public static int run(String[] arguments, PrintStream out, PrintStream err) {
        return run(arguments, out, err, NORMAL);
    }

    /** As {@link #run(String[], PrintStream, PrintStream)}, with the given rule for the test mark. */
    static int run(String[] arguments, PrintStream out, PrintStream err, MarkRule markRule) {
        DatabaseAccount account;
        Path caCertificate;
        List<String> problems = new ArrayList<>();
        Map<String, String> values = values(arguments, problems);
        String url = required(values, URL, problems);
        if (url != null && !DATABASE_JDBC_URL.matcher(url).matches()) {
            problems.add(URL + ": must be jdbc:postgresql://<host>:<port>/<database>");
        }
        String username = required(values, USERNAME, problems);
        if (username != null && !DB_USER.matcher(username).matches()) {
            problems.add(USERNAME + ": not a valid database account name");
        } else if ("classguard_app".equals(username)) {
            problems.add(USERNAME + ": must differ from the application account (separate accounts)");
        }
        Path passwordFile = null;
        if (required(values, PASSWORD_FILE, problems) != null) {
            try {
                SecretFilePolicy policy = new SecretFilePolicy();
                policy.read(PASSWORD_FILE, values.get(PASSWORD_FILE)).destroy();
                passwordFile = policy.check(PASSWORD_FILE, values.get(PASSWORD_FILE));
            } catch (SecretFileException e) {
                problems.add(e.getMessage());
            }
        }
        caCertificate = plainFile(values, CA_CERTIFICATE_FILE, problems);
        String timeoutProblem = PoolSettings.connectTimeoutProblem(CONNECT_TIMEOUT, values.get(CONNECT_TIMEOUT));
        if (timeoutProblem != null) {
            problems.add(timeoutProblem);
        }
        if (!problems.isEmpty()) {
            err.println("retention settings refused: " + String.join("; ", problems));
            return CONFIGURATION;
        }
        account = new DatabaseAccount(url, username, passwordFile);
        PoolSettings settings = PoolSettings.defaults().withMaximumPoolSize(1)
                .withConnectTimeout(values.get(CONNECT_TIMEOUT));
        try (HikariDataSource dataSource = new DataSourceFactory(new SecretFilePolicy()).create(account,
                caCertificate, settings)) {
            String refusal = refusal(dataSource, markRule);
            if (refusal != null) {
                err.println("retention: " + refusal);
                return DATABASE;
            }
            JdbcStorage storage = new JdbcStorage(dataSource, new DataSourceTransactionManager(dataSource), settings);
            long deleted = new SignInFailureRetention(storage, AuditLogs.jdbc(), Clock.systemUTC()).run();
            EnrollmentTokenRetention.Outcome tokens = new EnrollmentTokenRetention(storage, AuditLogs.jdbc(),
                    Clock.systemUTC()).run();
            AuditRetention.Outcome records = new AuditRetention(storage, AuditLogs.jdbc(), Clock.systemUTC()).run();
            out.println("retention: done; " + deleted + " failed sign-in(s) deleted; " + tokens.deleted()
                    + " enrollment token(s) deleted in " + tokens.organizationsWithDeletions() + " of "
                    + tokens.organizations() + " organization(s); " + records.removed() + " audit record(s) older"
                    + " than one year removed in " + records.chainsWithRemovals() + " chain(s)");
            return 0;
        } catch (StorageException e) {
            err.println("retention: database failure (SQLSTATE " + e.sqlState() + ")");
            return DATABASE;
        } catch (RuntimeException e) {
            err.println("retention: database refused or failed (" + e.getClass().getSimpleName() + ")");
            return DATABASE;
        }
    }

    /** The account, the test mark and the structure version; {@code null} when all fit. */
    static String refusal(HikariDataSource dataSource, MarkRule markRule) {
        try (Connection connection = dataSource.getConnection()) {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT current_user, rolsuper, rolbypassrls FROM pg_roles WHERE rolname = current_user");
                    ResultSet row = statement.executeQuery()) {
                row.next();
                if ("classguard_app".equals(row.getString(1)) || row.getBoolean(2) || row.getBoolean(3)) {
                    return "account refused: the application account, superuser or BYPASSRLS";
                }
            }
            String markRefusal = markRule.refusal(TestMark.present(connection));
            if (markRefusal != null) {
                return markRefusal;
            }
            OptionalInt version = StructureVersion.read(connection);
            if (version.isEmpty() || version.getAsInt() != StructureVersion.EXPECTED) {
                return "structure version is " + (version.isEmpty() ? "missing" : version.getAsInt())
                        + ", expected " + StructureVersion.EXPECTED;
            }
            return null;
        } catch (SQLException e) {
            return "database failure (SQLSTATE " + e.getSQLState() + ")";
        }
    }

    private static Map<String, String> values(String[] arguments, List<String> problems) {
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
        return values;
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
            if (!path.isAbsolute() || !Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)
                    || !Files.isReadable(path)) {
                problems.add(key + ": not an absolute path of a readable regular file");
                return null;
            }
            return path;
        } catch (InvalidPathException e) {
            problems.add(key + ": not a valid path");
            return null;
        }
    }
}
