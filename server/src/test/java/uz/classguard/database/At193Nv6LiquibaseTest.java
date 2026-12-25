package uz.classguard.database;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Map;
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
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.testcontainers.containers.Container.ExecResult;
import uz.classguard.support.ScramVerifier;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;

/**
 * AT-193 NV-6 (part 3 package §B17.2; D-122: run in part 4) on PostgreSQL 18.7 and the Liquibase of this build,
 * in a container of its own with test roles {@code cgt_*} only: can a migration account that may only SET ROLE to
 * an object owner (membership WITH INHERIT FALSE, SET TRUE) create objects owned by that owner while Liquibase's
 * own tables stay its own? Variant 1a resets the role inside the change set, variant 1b does not. The account
 * signs in for real over the published port with TLS and SCRAM. Results go to build/at193/nv6-evidence.txt.
 * The AT-193 specification itself stays PROPOSED until the Product Owner decides (D-122).
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class At193Nv6LiquibaseTest {

    private static final Path EVIDENCE = Path.of("build", "at193", "nv6-evidence.txt");
    private static final ClassLoaderResourceAccessor RESOURCES =
            new ClassLoaderResourceAccessor(At193Nv6LiquibaseTest.class.getClassLoader());

    private static TestDatabase db;
    private static TestMaterial material;
    private static String password;

    @BeforeAll
    static void start() throws IOException {
        db = TestDatabase.dedicatedWithoutMigration("localhost");
        material = TestMaterial.create();
        password = Files.readString(material.secretFile("cgt-migr"), java.nio.charset.StandardCharsets.UTF_8).strip();
        Files.createDirectories(EVIDENCE.getParent());
        Files.writeString(EVIDENCE, "AT-193 NV-6, PostgreSQL: " + db.admin("postgres", "SELECT version();")
                + "\nLiquibase: " + liquibase.util.LiquibaseUtil.getBuildVersion() + "\n");
        db.admin("postgres", "CREATE ROLE cgt_owner NOLOGIN;\n"
                + "CREATE ROLE cgt_migr LOGIN NOINHERIT PASSWORD '" + ScramVerifier.of(password) + "';\n"
                + "GRANT cgt_owner TO cgt_migr WITH INHERIT FALSE, SET TRUE;\n");
        // Test-only sign-in line for cgt_migr in this container (the product pg_hba.conf is not changed).
        ExecResult hba = db.exec("sh", "-c", "sed -i '1i hostssl cgt_nv6,cgt_nv6b cgt_migr all scram-sha-256'"
                + " /run/classguard/pg_hba.conf");
        assertThat(hba.getExitCode()).as(hba.getStderr()).isZero();
        db.admin("postgres", "SELECT pg_reload_conf();");
        for (String name : new String[] {"cgt_nv6", "cgt_nv6b"}) {
            db.admin("postgres", "CREATE DATABASE " + name + ";");
            db.admin(name, """
                    REVOKE CONNECT, TEMPORARY ON DATABASE %1$s FROM PUBLIC;
                    GRANT CONNECT ON DATABASE %1$s TO cgt_migr;
                    REVOKE ALL ON SCHEMA public FROM PUBLIC;
                    CREATE SCHEMA cgt_audit AUTHORIZATION cgt_owner;
                    CREATE SCHEMA cgt_app AUTHORIZATION cgt_migr;
                    """.formatted(name));
        }
    }

    @AfterAll
    static void stop() {
        if (db != null) {
            db.close();
        }
        if (material != null) {
            material.close();
        }
    }

    @Test
    @Order(1)
    void nv6aObjectOwnerByRoleChangeJournalByMigrationAccount() throws Exception {
        Exception first = update("cgt_nv6", "migration-test/nv6-1a.sql");
        assertThat(first).as("variant 1a applies").isNull();
        String owners = db.admin("cgt_nv6", """
                SELECT string_agg(n.nspname || '.' || c.relname || '=' || pg_get_userbyid(c.relowner), ', '
                                  ORDER BY n.nspname, c.relname)
                  FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
                 WHERE n.nspname IN ('cgt_audit', 'cgt_app') AND c.relkind = 'r';""");
        assertThat(owners).isEqualTo("cgt_app.databasechangelog=cgt_migr, cgt_app.databasechangeloglock=cgt_migr,"
                + " cgt_app.t6_who=cgt_migr, cgt_audit.t6=cgt_owner");
        String who = db.admin("cgt_nv6", "SELECT who FROM cgt_app.t6_who;");
        assertThat(who).isEqualTo("cgt_migr");
        String journal = db.admin("cgt_nv6",
                "SELECT string_agg(id || ':' || exectype, ',' ORDER BY orderexecuted) FROM cgt_app.databasechangelog;");
        assertThat(journal).isEqualTo("1:EXECUTED,2:EXECUTED");
        record("NV-6 1a owners", owners);
        record("NV-6 1a current_user in change set 2", who);
        record("NV-6 1a journal", journal);

        Exception second = update("cgt_nv6", "migration-test/nv6-1a.sql");
        assertThat(second).as("second run").isNull();
        String again = db.admin("cgt_nv6", "SELECT count(*) FROM cgt_app.databasechangelog;");
        assertThat(again).isEqualTo("2");
        record("NV-6 1a second run: journal rows", again + " (nothing applied)");
        record("NV-6 1a sign-in", "cgt_migr over the published port, TLS verify-full, SCRAM with channel binding");
    }

    /**
     * Variant 1b: change set 1 without RESET ROLE. Recorded result on 18.7 with Liquibase 5.0.5: no error, the
     * journal row is written by cgt_migr. Liquibase commits the change set first and writes its journal row in a
     * second transaction, so SET LOCAL ROLE has already ended. The expected 42501 does not occur; the object is
     * still owned by cgt_owner. Consequence for part 4: a change set and its journal row are not one transaction.
     */
    @Test
    @Order(2)
    void nv6bWithoutResetTheRoleEndsWithTheChangeSetTransaction() throws Exception {
        Exception failure = update("cgt_nv6b", "migration-test/nv6-1b.sql");
        SQLException sql = sqlCause(failure);
        record("NV-6 1b result", failure == null ? "no error" : "error SQLSTATE "
                + (sql == null ? "-" : sql.getSQLState() + " " + firstLine(sql.getMessage())));
        String state = db.admin("cgt_nv6b", """
                SELECT 't6 owner=' || coalesce((SELECT pg_get_userbyid(relowner) FROM pg_class
                                                 WHERE oid = to_regclass('cgt_audit.t6')), 'no t6')
                       || ' | journal rows=' || (SELECT count(*) FROM cgt_app.databasechangelog)
                       || ' | journal owner=' || (SELECT pg_get_userbyid(relowner) FROM pg_class
                                                   WHERE oid = 'cgt_app.databasechangelog'::regclass)
                       || ' | lock held=' || coalesce((SELECT bool_or(locked)::text
                                                         FROM cgt_app.databasechangeloglock), '-')
                       || ' | rights of cgt_owner on journal='
                       || has_table_privilege('cgt_owner', 'cgt_app.databasechangelog', 'INSERT');""");
        record("NV-6 1b state after", state);
        assertThat(failure).as("variant 1b").isNull();
        assertThat(state).isEqualTo("t6 owner=cgt_owner | journal rows=1 | journal owner=cgt_migr | lock held=false"
                + " | rights of cgt_owner on journal=false");
    }

    /** Runs Liquibase update as cgt_migr; returns the failure or null. Usage data off (ADR-006). */
    private static Exception update(String database, String changelog) {
        Properties properties = new Properties();
        properties.setProperty("user", "cgt_migr");
        properties.setProperty("password", password);
        properties.setProperty("sslmode", "verify-full");
        properties.setProperty("sslrootcert", db.caCertificate().toString());
        properties.setProperty("channelBinding", "require");
        properties.setProperty("requireAuth", "scram-sha-256");
        try (Connection connection = DriverManager.getConnection(db.url(database), properties)) {
            Scope.child(Map.of(AnalyticsArgs.ENABLED.getKey(), Boolean.FALSE,
                    GlobalConfiguration.CHANGELOGLOCK_WAIT_TIME.getKey(), 0L,
                    GlobalConfiguration.LIQUIBASE_SCHEMA_NAME.getKey(), "cgt_app",
                    Scope.Attr.resourceAccessor.name(), RESOURCES), () -> {
                        Database target = DatabaseFactory.getInstance()
                                .findCorrectDatabaseImplementation(new JdbcConnection(connection));
                        target.setDefaultSchemaName("cgt_app");
                        target.setLiquibaseSchemaName("cgt_app");
                        new CommandScope(UpdateCommandStep.COMMAND_NAME)
                                .addArgumentValue(DbUrlConnectionArgumentsCommandStep.DATABASE_ARG, target)
                                .addArgumentValue(UpdateCommandStep.CHANGELOG_FILE_ARG, changelog)
                                .execute();
                    });
            return null;
        } catch (Exception e) {
            return e;
        }
    }

    private static SQLException sqlCause(Throwable failure) {
        for (Throwable t = failure; t != null; t = t.getCause()) {
            if (t instanceof SQLException sql && sql.getSQLState() != null) {
                return sql;
            }
        }
        return null;
    }

    private static String firstLine(String message) {
        int end = message.indexOf('\n');
        return end < 0 ? message : message.substring(0, end);
    }

    private static void record(String point, String result) {
        try {
            Files.writeString(EVIDENCE, point + ": " + result + "\n", StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
