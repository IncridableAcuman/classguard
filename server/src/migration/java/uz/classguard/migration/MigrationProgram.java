package uz.classguard.migration;

import java.io.PrintStream;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Properties;
import liquibase.GlobalConfiguration;
import liquibase.Scope;
import liquibase.analytics.configuration.AnalyticsArgs;
import liquibase.command.CommandScope;
import liquibase.command.core.UpdateCommandStep;
import liquibase.command.core.helpers.DbUrlConnectionArgumentsCommandStep;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import liquibase.resource.ClassLoaderResourceAccessor;
import liquibase.resource.ResourceAccessor;
import uz.classguard.platform.internal.secret.Secret;
import uz.classguard.platform.internal.secret.SecretFilePolicy;
import uz.classguard.platform.internal.storage.StructureVersion;
import uz.classguard.platform.internal.storage.TestMark;

/**
 * The migration program of ClassGuard (M1 part 4, D-94): an own small program of the same build with its own entry
 * point. It applies the change files (D-95) with the migration account, forward only (ADR-006), and ends with an
 * error unless every file was applied and the structure version is {@link StructureVersion#EXPECTED}. The server
 * never migrates; it refuses to start on another version.
 * <p>
 * Exit codes: 0 done; 2 settings refused (nothing connected); 3 database or change file failed. A failed change
 * file is undone in its own transaction, so the database keeps its earlier version.
 */
public final class MigrationProgram {

    /** The change files, packaged in this program. */
    static final String CHANGELOG = "db/changelog/changelog.xml";
    /** Schema of the product objects and of Liquibase's journal and lock tables. */
    static final String SCHEMA = "app";
    static final String APPLICATION_NAME = "classguard-migrate";
    /** A second run waits at most this long for the lock of a first one (one migration at a time, D-95). */
    static final long LOCK_WAIT_MINUTES = 1;

    /**
     * What the program accepts of the test mark (SECURITY_ARCHITECTURE §2.2, AT-004): a refusal or {@code null}. This
     * program has only {@link #NORMAL}; the rule that requires the mark exists only in the insecure-test build.
     */
    interface MarkRule {
        String refusal(boolean marked);
    }

    /** The normal program refuses a test database. */
    static final MarkRule NORMAL = marked -> marked ? TestMark.NORMAL_REFUSAL : null;

    private MigrationProgram() {
    }

    public static void main(String[] arguments) {
        System.exit(run(arguments, System.out, System.err));
    }

    /** Runs the program and returns its exit code; never throws. Public for the tests of the server's database. */
    public static int run(String[] arguments, PrintStream out, PrintStream err) {
        return run(arguments, out, err, NORMAL);
    }

    /** As {@link #run(String[], PrintStream, PrintStream)}, with the given rule for the test mark. */
    static int run(String[] arguments, PrintStream out, PrintStream err, MarkRule markRule) {
        try {
            MigrationSettings settings = MigrationSettings.parse(arguments, new SecretFilePolicy());
            Result result = migrate(settings, new ClassLoaderResourceAccessor(MigrationProgram.class.getClassLoader()),
                    CHANGELOG, LOCK_WAIT_MINUTES, markRule);
            out.println("migration: done; " + result.applied() + " change set(s) applied; structure version "
                    + result.version());
            return 0;
        } catch (MigrationException e) {
            err.println(e.getMessage());
            return e.exitCode();
        } catch (RuntimeException e) {
            err.println("migration: unexpected failure (" + e.getClass().getSimpleName() + ")");
            return MigrationException.DATABASE;
        }
    }

    record Result(int applied, int version) {
    }

    /**
     * Applies the change log and checks the result. Package-private so that tests can give their own change log
     * (for example a failing or changed file) through another resource accessor.
     */
    static Result migrate(MigrationSettings settings, ResourceAccessor resources, String changelog) {
        return migrate(settings, resources, changelog, LOCK_WAIT_MINUTES);
    }

    /** As above, with the longest wait for the lock of another run (0: try once; for tests). */
    static Result migrate(MigrationSettings settings, ResourceAccessor resources, String changelog,
            long lockWaitMinutes) {
        return migrate(settings, resources, changelog, lockWaitMinutes, NORMAL);
    }

    static Result migrate(MigrationSettings settings, ResourceAccessor resources, String changelog,
            long lockWaitMinutes, MarkRule markRule) {
        try (Connection connection = connect(settings)) {
            requireMigrationAccount(connection);
            // AT-004: the normal migration program refuses a test database (the insecure-test build has its own).
            String markRefusal = markRule.refusal(TestMark.present(connection));
            if (markRefusal != null) {
                throw new MigrationException(MigrationException.DATABASE, markRefusal);
            }
            int before = journalRows(connection);
            update(connection, resources, changelog, lockWaitMinutes);
            int after = journalRows(connection);
            OptionalInt version = StructureVersion.read(connection);
            if (version.isEmpty() || version.getAsInt() != StructureVersion.EXPECTED) {
                throw new MigrationException(MigrationException.DATABASE, "migration: structure version is "
                        + (version.isEmpty() ? "missing" : version.getAsInt()) + ", expected "
                        + StructureVersion.EXPECTED);
            }
            return new Result(after - before, version.getAsInt());
        } catch (SQLException e) {
            throw new MigrationException(MigrationException.DATABASE,
                    "migration: database failure (SQLSTATE " + e.getSQLState() + ")", e);
        }
    }

    /** The same connection rules as the server (P3-7 A): TLS verify-full, SCRAM only, bound to the channel. */
    static Connection connect(MigrationSettings settings) throws SQLException {
        Properties properties = new Properties();
        properties.setProperty("user", settings.username());
        Secret secret = new SecretFilePolicy().read(MigrationSettings.PASSWORD_FILE, settings.passwordFile().toString());
        char[] value = secret.copyValue();
        try {
            properties.setProperty("password", new String(value)); // the driver keeps a String
        } finally {
            Arrays.fill(value, '\0');
            secret.destroy();
        }
        properties.setProperty("ssl", "true");
        properties.setProperty("sslmode", "verify-full");
        properties.setProperty("sslrootcert", settings.caCertificateFile().toString());
        properties.setProperty("channelBinding", "require");
        properties.setProperty("requireAuth", "scram-sha-256");
        properties.setProperty("gssEncMode", "disable");
        properties.setProperty("connectTimeout", "10");
        properties.setProperty("loginTimeout", "10");
        properties.setProperty("ApplicationName", APPLICATION_NAME);
        Connection connection = DriverManager.getConnection(settings.url(), properties);
        properties.remove("password");
        return connection;
    }

    /**
     * Refuses to run as any account other than the migration account: never as the application account, never
     * with superuser or row-rule bypass, and only as the owner of the schema app (made by the setup).
     */
    static void requireMigrationAccount(Connection connection) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT current_user, r.rolsuper, r.rolbypassrls, r.rolcreaterole,
                       (SELECT pg_get_userbyid(nspowner) FROM pg_namespace WHERE nspname = ?)
                  FROM pg_roles r WHERE r.rolname = current_user""")) {
            statement.setString(1, SCHEMA);
            try (ResultSet row = statement.executeQuery()) {
                row.next();
                String account = row.getString(1);
                if (MigrationSettings.APPLICATION_ROLE.equals(account)) {
                    throw refused("the application account may not change the structure");
                }
                if (row.getBoolean(2) || row.getBoolean(3) || row.getBoolean(4)) {
                    throw refused("the account has superuser, BYPASSRLS or CREATEROLE");
                }
                if (!account.equals(row.getString(5))) {
                    throw refused("the account does not own the schema " + SCHEMA
                            + " (run database/scripts/setup.sh first)");
                }
            }
        }
    }

    private static MigrationException refused(String reason) {
        return new MigrationException(MigrationException.DATABASE, "migration: account refused: " + reason);
    }

    private static int journalRows(Connection connection) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT count(*) FROM pg_tables WHERE schemaname = ? AND tablename = 'databasechangelog'")) {
            statement.setString(1, SCHEMA);
            try (ResultSet row = statement.executeQuery()) {
                row.next();
                if (row.getInt(1) == 0) {
                    return 0;
                }
            }
        }
        try (PreparedStatement statement = connection.prepareStatement("SELECT count(*) FROM app.databasechangelog");
                ResultSet row = statement.executeQuery()) {
            row.next();
            return row.getInt(1);
        }
    }

    private static void update(Connection connection, ResourceAccessor resources, String changelog,
            long lockWaitMinutes) {
        // Usage data of Liquibase off (ADR-006; key read in liquibase-core 5.0.5: AnalyticsArgs.ENABLED). A second
        // run waits at most one minute for the lock of a first one (only one migration runs at a time).
        Map<String, Object> values = Map.of(
                AnalyticsArgs.ENABLED.getKey(), Boolean.FALSE,
                GlobalConfiguration.CHANGELOGLOCK_WAIT_TIME.getKey(), lockWaitMinutes,
                GlobalConfiguration.LIQUIBASE_SCHEMA_NAME.getKey(), SCHEMA,
                Scope.Attr.resourceAccessor.name(), resources);
        try {
            Scope.child(values, () -> {
                Database database = DatabaseFactory.getInstance()
                        .findCorrectDatabaseImplementation(new JdbcConnection(connection));
                database.setDefaultSchemaName(SCHEMA);
                database.setLiquibaseSchemaName(SCHEMA);
                new CommandScope(UpdateCommandStep.COMMAND_NAME)
                        .addArgumentValue(DbUrlConnectionArgumentsCommandStep.DATABASE_ARG, database)
                        .addArgumentValue(UpdateCommandStep.CHANGELOG_FILE_ARG, changelog)
                        .execute();
            });
        } catch (MigrationException e) {
            throw e;
        } catch (Exception e) {
            throw new MigrationException(MigrationException.DATABASE, "migration: stopped; the failing change set"
                    + " was not applied, earlier ones stay (" + reason(e) + ")", e);
        }
    }

    /**
     * The deepest message on one line, at most 400 characters: names the change set and the database error or
     * the failed check (such as a changed checksum). Change files hold no secret, and no value of the settings is
     * part of a Liquibase message.
     */
    private static String reason(Throwable failure) {
        Throwable deepest = failure;
        while (deepest.getCause() != null && deepest.getCause() != deepest) {
            deepest = deepest.getCause();
        }
        String message = (deepest.getClass().getSimpleName() + ": " + deepest.getMessage()).replaceAll("\\s+", " ");
        return message.length() <= 400 ? message : message.substring(0, 400) + "...";
    }
}
