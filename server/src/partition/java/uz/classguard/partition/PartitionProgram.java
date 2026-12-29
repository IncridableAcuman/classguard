package uz.classguard.partition;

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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import uz.classguard.platform.internal.config.DatabaseAccount;
import uz.classguard.platform.internal.secret.SecretFileException;
import uz.classguard.platform.internal.secret.SecretFilePolicy;
import uz.classguard.platform.internal.storage.DataSourceFactory;
import uz.classguard.platform.internal.storage.PoolSettings;

/**
 * The part maintenance program of Guardix (DATABASE_ARCHITECTURE §3 row "Partition maintenance", D-72, D-143):
 * a separate program with its own account and system user, started daily by a timer and by command; the server never
 * runs it.
 * <p>
 * It makes the audit parts of the present month and the next two with exactly one call,
 * {@code SELECT audit.create_parts(2)} (function 1 of part 7). The function skips parts that exist, so a run is
 * idempotent and never touches an existing part or record. Function 2 (removing a part) is never called (K-19).
 * <p>
 * The account has no table right (part 7), so the program reads only the system catalog: its own account must not be
 * the application account, a superuser or have row-rule bypass, and function 1 must exist. It writes no audit record
 * (no table right, C10-3). Settings only as {@code --key=value} arguments; the secret only from a file (D-105).
 * Exit codes: 0 done; 2 settings refused; 3 database refused or failed. Messages name the reason, never a value.
 */
public final class PartitionProgram {

    static final String URL = "classguard.partition.url";
    static final String USERNAME = "classguard.partition.username";
    static final String PASSWORD_FILE = "classguard.partition.password-file";
    static final String CA_CERTIFICATE_FILE = "classguard.partition.ca-certificate-file";
    /** Optional: seconds to open the connection (PoolSettings#connectTimeoutProblem). */
    static final String CONNECT_TIMEOUT = "classguard.partition.connect-timeout";
    static final int CONFIGURATION = 2;
    static final int DATABASE = 3;

    /** The only statement of this program besides the catalog checks. */
    static final String CREATE_PARTS = "SELECT audit.create_parts(2)";

    private static final Set<String> KEYS = Set.of(URL, USERNAME, PASSWORD_FILE, CA_CERTIFICATE_FILE, CONNECT_TIMEOUT);
    private static final Pattern DB_USER = Pattern.compile("[a-z_][a-z0-9_]{0,62}");
    /** D-287: a loopback or a remote host (such as a hosted PostgreSQL); TLS verify-full stays required. */
    private static final Pattern DATABASE_JDBC_URL = Pattern.compile(
            "jdbc:postgresql://([A-Za-z0-9]([A-Za-z0-9-]*[A-Za-z0-9])?(\\.[A-Za-z0-9]([A-Za-z0-9-]*[A-Za-z0-9])?)*|\\[[0-9A-Fa-f:]+\\])(:[0-9]{1,5})?/[A-Za-z0-9_]+");

    private PartitionProgram() {
    }

    public static void main(String[] arguments) {
        System.exit(run(arguments, System.out, System.err));
    }

    /** Runs the program and returns its exit code; never throws. */
    public static int run(String[] arguments, PrintStream out, PrintStream err) {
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
        Path caCertificate = plainFile(values, CA_CERTIFICATE_FILE, problems);
        String timeoutProblem = PoolSettings.connectTimeoutProblem(CONNECT_TIMEOUT, values.get(CONNECT_TIMEOUT));
        if (timeoutProblem != null) {
            problems.add(timeoutProblem);
        }
        if (!problems.isEmpty()) {
            err.println("partition settings refused: " + String.join("; ", problems));
            return CONFIGURATION;
        }
        DatabaseAccount account = new DatabaseAccount(url, username, passwordFile);
        try (HikariDataSource dataSource = new DataSourceFactory(new SecretFilePolicy()).create(account,
                caCertificate,
                PoolSettings.defaults().withMaximumPoolSize(1).withConnectTimeout(values.get(CONNECT_TIMEOUT)));
                Connection connection = dataSource.getConnection()) {
            String refusal = refusal(connection);
            if (refusal != null) {
                err.println("partition: " + refusal);
                return DATABASE;
            }
            int created;
            connection.setAutoCommit(false);
            try (PreparedStatement statement = connection.prepareStatement(CREATE_PARTS);
                    ResultSet row = statement.executeQuery()) {
                row.next();
                created = row.getInt(1);
                connection.commit();
            } catch (SQLException e) {
                connection.rollback();
                throw e;
            }
            out.println("partition: done; " + created + " audit part(s) created");
            return 0;
        } catch (SQLException e) {
            err.println("partition: database failure (SQLSTATE " + e.getSQLState() + ")");
            return DATABASE;
        } catch (RuntimeException e) {
            err.println("partition: database refused or failed (" + e.getClass().getSimpleName() + ")");
            return DATABASE;
        }
    }

    /** The account and function 1, from the system catalog only; {@code null} when both fit. */
    static String refusal(Connection connection) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT current_user, rolsuper, rolbypassrls,"
                        + " to_regprocedure('audit.create_parts(integer)') IS NOT NULL"
                        + " FROM pg_catalog.pg_roles WHERE rolname = current_user");
                ResultSet row = statement.executeQuery()) {
            row.next();
            if ("classguard_app".equals(row.getString(1)) || row.getBoolean(2) || row.getBoolean(3)) {
                return "account refused: the application account, superuser or BYPASSRLS";
            }
            if (!row.getBoolean(4)) {
                return "function audit.create_parts is missing (database not migrated)";
            }
            return null;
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
