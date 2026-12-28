package uz.classguard.operatorsetup;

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
import uz.classguard.identity.internal.password.PasswordHashing;
import uz.classguard.identity.internal.setup.OperatorSetup;
import uz.classguard.organization.api.EmailAddress;
import uz.classguard.organization.api.InvalidInput;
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
 * The operator setup command of ClassGuard (D-64 as changed by the PO on 2026-12-27, D-246): the only way to make a
 * Platform Operator account. It has no network route; the server administrator runs it on the server with the database
 * account {@code classguard_operator_setup}:
 * <pre>
 * java -jar classguard-operator-setup.jar --action=create --email=ops@example.org --name="Ops" \
 *     --classguard.operator-setup.url=jdbc:postgresql://127.0.0.1:5432/classguard \
 *     --classguard.operator-setup.username=classguard_operator_setup \
 *     --classguard.operator-setup.password-file=/etc/classguard/operator-setup/operator-setup-db \
 *     --classguard.operator-setup.ca-certificate-file=/etc/classguard/operator-setup/ca.crt
 * </pre>
 * {@code --action=create} makes a new account and prints its one-time password once; {@code --action=reissue} prints a
 * new one for an account that has not yet set its own. At the first sign-in the operator registers the second factor
 * and must set an own password. Only the one-time password is printed, nothing is logged.
 * <p>
 * Settings only as {@code --key=value} arguments; the database secret only from a file (D-105, D-113). The command
 * refuses the application account, an account with superuser or row-rule bypass, a database with the test mark (AT-004)
 * and another structure version than its own build's. Exit codes: 0 done; 2 settings refused; 3 database refused or
 * failed; 4 refused by the rules of D-64 (nothing changed, recorded in the platform log).
 */
public final class OperatorSetupProgram {

    static final String URL = "classguard.operator-setup.url";
    static final String USERNAME = "classguard.operator-setup.username";
    static final String PASSWORD_FILE = "classguard.operator-setup.password-file";
    static final String CA_CERTIFICATE_FILE = "classguard.operator-setup.ca-certificate-file";
    static final String ACTION = "action";
    static final String EMAIL = "email";
    static final String NAME = "name";
    static final int CONFIGURATION = 2;
    static final int DATABASE = 3;
    static final int REFUSED = 4;

    private static final Set<String> KEYS = Set.of(URL, USERNAME, PASSWORD_FILE, CA_CERTIFICATE_FILE, ACTION, EMAIL,
            NAME);
    private static final Pattern DB_USER = Pattern.compile("[a-z_][a-z0-9_]{0,62}");
    /** D-287: a loopback or a remote host (such as a hosted PostgreSQL); TLS verify-full stays required. */
    private static final Pattern DATABASE_JDBC_URL = Pattern.compile(
            "jdbc:postgresql://([A-Za-z0-9]([A-Za-z0-9-]*[A-Za-z0-9])?(\\.[A-Za-z0-9]([A-Za-z0-9-]*[A-Za-z0-9])?)*|\\[[0-9A-Fa-f:]+\\])(:[0-9]{1,5})?/[A-Za-z0-9_]+");

    /** What the command accepts of the test mark (AT-004): a refusal or {@code null}. */
    interface MarkRule {
        String refusal(boolean marked);
    }

    static final MarkRule NORMAL = marked -> marked ? "this database has the test mark; the normal operator setup"
            + " command does not run on a test database" : null;

    private OperatorSetupProgram() {
    }

    public static void main(String[] arguments) {
        System.exit(run(arguments, System.out, System.err));
    }

    /** Runs the command and returns its exit code; never throws. */
    public static int run(String[] arguments, PrintStream out, PrintStream err) {
        return run(arguments, out, err, NORMAL);
    }

    /** As {@link #run(String[], PrintStream, PrintStream)}, with the given rule for the test mark. */
    static int run(String[] arguments, PrintStream out, PrintStream err, MarkRule markRule) {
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
        String action = required(values, ACTION, problems);
        if (action != null && !action.equals("create") && !action.equals("reissue")) {
            problems.add(ACTION + ": create or reissue");
        }
        EmailAddress email = null;
        String typedEmail = required(values, EMAIL, problems);
        if (typedEmail != null) {
            try {
                email = EmailAddress.parse(typedEmail, EMAIL);
            } catch (InvalidInput e) {
                problems.add(EMAIL + ": not a valid e-mail address");
            }
        }
        String name = values.get(NAME);
        if ("create".equals(action) && OperatorSetup.validName(name) == null) {
            problems.add(NAME + ": 1 to 200 characters without control characters (needed for create)");
        } else if ("reissue".equals(action) && name != null) {
            problems.add(NAME + ": only with create");
        }
        if (!problems.isEmpty()) {
            err.println("operator setup settings refused: " + String.join("; ", problems));
            return CONFIGURATION;
        }
        DatabaseAccount account = new DatabaseAccount(url, username, passwordFile);
        PoolSettings settings = PoolSettings.defaults().withMaximumPoolSize(1);
        try (HikariDataSource dataSource = new DataSourceFactory(new SecretFilePolicy()).create(account,
                caCertificate, settings)) {
            String refusal = refusal(dataSource, markRule);
            if (refusal != null) {
                err.println("operator setup: " + refusal);
                return DATABASE;
            }
            JdbcStorage storage = new JdbcStorage(dataSource, new DataSourceTransactionManager(dataSource), settings);
            OperatorSetup setup = new OperatorSetup(storage, AuditLogs.jdbc(), new PasswordHashing(),
                    Clock.systemUTC());
            OperatorSetup.Outcome outcome = "create".equals(action) ? setup.create(email, name) : setup.reissue(email);
            return switch (outcome) {
                case OperatorSetup.Outcome.Created c -> {
                    out.println("operator setup: account created for " + email.value() + " (" + c.operator() + ")");
                    printPassword(out, c.temporaryPassword());
                    yield 0;
                }
                case OperatorSetup.Outcome.Reissued r -> {
                    out.println("operator setup: new one-time password for " + email.value() + "; "
                            + r.sessionsEnded() + " session(s) ended, an unfinished second factor removed");
                    printPassword(out, r.temporaryPassword());
                    yield 0;
                }
                case OperatorSetup.Outcome.Refused r -> {
                    err.println("operator setup refused: " + r.message());
                    yield REFUSED;
                }
            };
        } catch (StorageException e) {
            err.println("operator setup: database failure (SQLSTATE " + e.sqlState() + ")");
            return DATABASE;
        } catch (RuntimeException e) {
            err.println("operator setup: database refused or failed (" + e.getClass().getSimpleName() + ")");
            return DATABASE;
        }
    }

    private static void printPassword(PrintStream out, String password) {
        out.println("  one-time password: " + password);
        out.println("  Shown only now. Give it to the operator privately. At the first sign-in"
                + " (/sign-in?operator) the operator registers the authenticator and sets an own password.");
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
