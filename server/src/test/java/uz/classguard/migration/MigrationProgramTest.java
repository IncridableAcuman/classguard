package uz.classguard.migration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Properties;
import liquibase.resource.ClassLoaderResourceAccessor;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import uz.classguard.platform.internal.secret.SecretFilePolicy;
import uz.classguard.platform.internal.storage.StructureVersion;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;

/**
 * The migration program against a temporary database (D-94, D-95, ADR-006): both change files on an empty
 * database, the same result when file 1 and file 2 are applied in two runs, nothing applied on a second run,
 * a failed change set is undone, a changed applied file is refused, one run at a time, and only the migration
 * account (owner of the schema app) may run it. The application can use the result only as granted.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class MigrationProgramTest {

    private static final ClassLoaderResourceAccessor RESOURCES =
            new ClassLoaderResourceAccessor(MigrationProgramTest.class.getClassLoader());

    /** Structure of the schema app that must not depend on how the files were applied (D-95 test rule). */
    private static final String SNAPSHOT = """
            SELECT 'table ' || c.relname || ' kind=' || c.relkind::text || ' owner=' || pg_get_userbyid(c.relowner)
                   || ' acl=' || coalesce(c.relacl::text, '-') || ' rls=' || c.relrowsecurity
                   || ' force=' || c.relforcerowsecurity
              FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace WHERE n.nspname IN ('app', 'audit')
            UNION ALL
            SELECT 'column ' || table_name || '.' || column_name || ' ' || data_type || ' null=' || is_nullable
                   || ' default=' || coalesce(column_default, '-')
              FROM information_schema.columns WHERE table_schema IN ('app', 'audit')
            UNION ALL
            SELECT 'constraint ' || conrelid::regclass || ' ' || conname || ' ' || pg_get_constraintdef(oid)
              FROM pg_constraint WHERE connamespace IN ('app'::regnamespace, 'audit'::regnamespace)
            UNION ALL
            SELECT 'policy ' || tablename || ' ' || policyname || ' ' || permissive || ' ' || roles::text || ' '
                   || cmd || ' ' || coalesce(qual, '-') || ' ' || coalesce(with_check, '-')
              FROM pg_policies WHERE schemaname IN ('app', 'audit')
            UNION ALL
            SELECT 'schema app owner=' || pg_get_userbyid(nspowner) || ' acl=' || coalesce(nspacl::text, '-')
              FROM pg_namespace WHERE nspname = 'app'
            UNION ALL
            SELECT 'function ' || p.oid::regprocedure::text || ' owner=' || pg_get_userbyid(p.proowner)
                   || ' acl=' || coalesce(p.proacl::text, '-') || ' definer=' || p.prosecdef
                   || ' config=' || coalesce(array_to_string(p.proconfig, ','), '-')
              FROM pg_proc p WHERE p.pronamespace IN ('app'::regnamespace, 'audit'::regnamespace)
            UNION ALL
            SELECT 'chain platform ' || last_position || ' ' || last_value FROM app.platform_chain
            UNION ALL
            SELECT 'version ' || version FROM app.structure_version
            UNION ALL
            SELECT 'journal ' || id || ' ' || author || ' ' || filename || ' ' || orderexecuted || ' ' || exectype
                   || ' ' || md5sum
              FROM app.databasechangelog
            ORDER BY 1;""";

    /** Change sets of the product change log (files 0001 to 0022; 0003 has two). */
    private static final int CHANGE_SETS = 23;

    private static TestDatabase database;
    private static TestMaterial material;

    @BeforeAll
    static void start() {
        database = TestDatabase.dedicatedWithoutMigration("localhost");
        material = TestMaterial.create();
    }

    @AfterAll
    static void stop() {
        database.close();
        material.close();
    }

    private static MigrationSettings settings() {
        return MigrationSettings.parse(database.migrationArguments(material).toArray(String[]::new),
                new SecretFilePolicy());
    }

    private static MigrationProgram.Result migrate(String changelog) {
        return MigrationProgram.migrate(settings(), RESOURCES, changelog);
    }

    /** Removes everything the change files made, as the one-time setup leaves it (admin only). */
    private static void resetToSetup() {
        // Every early lookup of the change files lives in schema lookup (roles.sql makes the schema, not them).
        database.admin("classguard", "DROP SCHEMA app CASCADE; DROP SCHEMA audit CASCADE;"
                + " DO $$ DECLARE f regprocedure; BEGIN FOR f IN SELECT p.oid::regprocedure FROM pg_proc p"
                + " WHERE p.pronamespace = 'lookup'::regnamespace LOOP EXECUTE 'DROP FUNCTION ' || f; END LOOP; END $$;");
        database.setup();
    }

    @Test
    @Order(1)
    void appliesBothFilesToAnEmptyDatabaseAndNothingOnASecondRun() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        String[] arguments = database.migrationArguments(material).toArray(String[]::new);
        int code = MigrationProgram.run(arguments, new PrintStream(out, true, StandardCharsets.UTF_8),
                new PrintStream(err, true, StandardCharsets.UTF_8));
        assertThat(code).as(err.toString(StandardCharsets.UTF_8)).isZero();
        assertThat(out.toString(StandardCharsets.UTF_8))
                .contains(CHANGE_SETS + " change set(s) applied; structure version " + StructureVersion.EXPECTED);

        assertThat(migrate(MigrationProgram.CHANGELOG)).isEqualTo(new MigrationProgram.Result(0, StructureVersion.EXPECTED));
        assertThat(database.admin("classguard", """
                SELECT string_agg(DISTINCT pg_get_userbyid(c.relowner), ',') || ' '
                       || bool_and(c.relname IN (SELECT relname FROM pg_class WHERE relname = 'structure_version'))::text
                  FROM pg_class c WHERE c.relnamespace = 'app'::regnamespace AND c.relkind IN ('r', 'p', 'S', 'v');"""))
                .as("every object of schema app belongs to the migration account (the full list: AT-107 test)")
                .startsWith("classguard_migration ");
        assertThat(database.admin("classguard", """
                SELECT has_table_privilege('classguard_app', 'app.structure_version', 'SELECT'),
                       has_table_privilege('classguard_app', 'app.structure_version', 'UPDATE'),
                       has_table_privilege('classguard_app', 'app.context_check', 'SELECT,INSERT,DELETE'),
                       has_table_privilege('classguard_app', 'app.context_check', 'UPDATE'),
                       has_table_privilege('classguard_app', 'app.databasechangelog', 'SELECT'),
                       has_table_privilege('classguard_app', 'app.databasechangeloglock', 'SELECT'),
                       has_table_privilege('public', 'app.structure_version', 'SELECT');"""))
                .isEqualTo("t|f|t|f|f|f|f");
        for (String secret : material.secretValues()) {
            assertThat(out.toString(StandardCharsets.UTF_8) + err.toString(StandardCharsets.UTF_8))
                    .doesNotContain(secret);
        }
    }

    /** D-95: file 1 and file 2 in one run, or file 1 first and file 2 later, give the same structure. */
    @Test
    @Order(2)
    void fileOneThenFileTwoLaterGivesTheSameStructureAsBothAtOnce() {
        String together = database.admin("classguard", SNAPSHOT);

        resetToSetup();
        // Only file 1: the program applies it and then ends with an error, because the version is not the expected
        // one (D-94: the program ends with an error unless every file is applied and the version is expected).
        assertThatThrownBy(() -> migrate("migration-test/only-file-1.xml"))
                .isInstanceOfSatisfying(MigrationException.class,
                        e -> assertThat(e.exitCode()).isEqualTo(MigrationException.DATABASE))
                .hasMessageContaining("structure version is 1, expected " + StructureVersion.EXPECTED);
        assertThat(database.admin("classguard", "SELECT version FROM app.structure_version;")).isEqualTo("1");
        assertThat(migrate(MigrationProgram.CHANGELOG)).isEqualTo(new MigrationProgram.Result(CHANGE_SETS - 1, StructureVersion.EXPECTED));

        assertThat(database.admin("classguard", SNAPSHOT)).isEqualTo(together);
        assertThat(together).contains("table context_check kind=r owner=classguard_migration",
                "rls=true force=true", "policy context_check context_check_organization",
                "policy context_check context_check_platform", "version " + StructureVersion.EXPECTED, "table organization_record kind=p owner=classguard_partition_owner",
                "function audit.create_parts(integer) owner=classguard_partition_owner",
                "schema app owner=classguard_migration");
    }

    /** ADR-006 forward only: a failed change set is undone completely; the version and the journal stay. */
    @Test
    @Order(3)
    void aFailedChangeSetIsUndoneAndTheDatabaseKeepsItsVersion() {
        String before = database.admin("classguard", SNAPSHOT);
        assertThatThrownBy(() -> migrate("migration-test/with-failing-file.xml"))
                .isInstanceOfSatisfying(MigrationException.class,
                        e -> assertThat(e.exitCode()).isEqualTo(MigrationException.DATABASE))
                .hasMessageContaining("migration: stopped; the failing change set was not applied")
                .hasMessageContaining("0 rows changed, expected 1");
        assertThat(database.admin("classguard", SNAPSHOT)).isEqualTo(before);
        assertThat(database.admin("classguard",
                "SELECT to_regclass('app.should_not_exist') IS NULL, (SELECT version FROM app.structure_version),"
                        + " (SELECT count(*) FROM app.databasechangelog),"
                        + " (SELECT bool_or(locked) FROM app.databasechangeloglock);")).isEqualTo("t|" + StructureVersion.EXPECTED + "|" + CHANGE_SETS + "|f");
    }

    /** ADR-006: an applied file is never changed; Liquibase refuses a changed one and applies nothing. */
    @Test
    @Order(4)
    void aChangedAppliedFileIsRefused() {
        String before = database.admin("classguard", SNAPSHOT);
        assertThatThrownBy(() -> migrate("migration-test/with-changed-file-1.xml"))
                .isInstanceOfSatisfying(MigrationException.class,
                        e -> assertThat(e.exitCode()).isEqualTo(MigrationException.DATABASE))
                .hasMessageContaining("check sum")
                .hasMessageContaining("db/changelog/0001-structure-version.sql::0001-structure-version::classguard");
        assertThat(database.admin("classguard", SNAPSHOT)).isEqualTo(before);
    }

    /**
     * D-95: only one migration at a time. A second run with pending change sets does not pass the lock of a first
     * one. (With nothing pending, Liquibase ends before it takes the lock.)
     */
    @Test
    @Order(5)
    void onlyOneMigrationRunsAtATime() {
        database.admin("classguard", "UPDATE app.databasechangeloglock SET locked = true, lockgranted = now(),"
                + " lockedby = 'other run' WHERE id = 1;");
        try {
            String before = database.admin("classguard", SNAPSHOT);
            assertThatThrownBy(() -> MigrationProgram.migrate(settings(), RESOURCES,
                    "migration-test/with-failing-file.xml", 0))
                    .isInstanceOfSatisfying(MigrationException.class,
                            e -> assertThat(e.exitCode()).isEqualTo(MigrationException.DATABASE))
                    .hasMessageContaining("lock")
                    .hasMessageNotContaining("rows changed");
            assertThat(database.admin("classguard", SNAPSHOT)).isEqualTo(before);
        } finally {
            database.admin("classguard", "UPDATE app.databasechangeloglock SET locked = false, lockgranted = NULL,"
                    + " lockedby = NULL WHERE id = 1;");
        }
        assertThat(migrate(MigrationProgram.CHANGELOG)).isEqualTo(new MigrationProgram.Result(0, StructureVersion.EXPECTED));
    }

    /** The program refuses an account that does not own the schema app (the setup has not run, or a wrong one). */
    @Test
    @Order(6)
    void refusesAnAccountThatDoesNotOwnTheSchema() {
        database.admin("classguard", "ALTER SCHEMA app OWNER TO postgres;");
        try {
            assertThatThrownBy(() -> migrate(MigrationProgram.CHANGELOG))
                    .hasMessageContaining("account refused: the account does not own the schema app");
        } finally {
            database.admin("classguard", "ALTER SCHEMA app OWNER TO classguard_migration;");
        }
    }

    /**
     * The migration account only migrates: it cannot read other databases, make roles or databases, or pass the
     * row rules (they are forced, also for the owner), and it cannot use the application's role.
     */
    @Test
    @Order(7)
    void theMigrationAccountHasNoRightBeyondItsSchema() throws Exception {
        MigrationSettings settings = settings();
        try (Connection c = MigrationProgram.connect(settings); Statement s = c.createStatement()) {
            for (String sql : List.of("CREATE ROLE x", "CREATE DATABASE x", "SET ROLE classguard_app",
                    "CREATE SCHEMA x", "CREATE TABLE public.x (a int)", "SELECT pg_read_file('/etc/passwd')",
                    "ALTER ROLE classguard_migration BYPASSRLS")) {
                assertThatThrownBy(() -> s.execute(sql)).as(sql).isInstanceOf(SQLException.class)
                        .satisfies(e -> assertThat(((SQLException) e).getSQLState()).isIn("42501", "22023"));
            }
            database.admin("classguard", "INSERT INTO app.context_check VALUES (NULL, 1, 'platform row');");
            try (ResultSet rows = s.executeQuery("SELECT count(*) FROM app.context_check")) {
                rows.next();
                assertThat(rows.getLong(1)).as("forced row rules also bind the owner").isZero();
            }
            try (ResultSet rows = s.executeQuery("SELECT ssl, version FROM pg_stat_ssl WHERE pid = pg_backend_pid()")) {
                rows.next();
                assertThat(rows.getBoolean(1)).isTrue();
                assertThat(rows.getString(2)).isEqualTo("TLSv1.3");
            }
        } finally {
            database.admin("classguard", "DELETE FROM app.context_check;");
        }
        Properties other = new Properties();
        other.setProperty("user", "classguard_migration");
        other.setProperty("password", "irrelevant");
        other.setProperty("sslmode", "verify-full");
        other.setProperty("sslrootcert", database.caCertificate().toString());
        assertThatThrownBy(() -> DriverManager.getConnection(database.url("postgres"), other).close())
                .isInstanceOf(SQLException.class)
                .satisfies(e -> assertThat(((SQLException) e).getSQLState()).isEqualTo("28000"));
        other.setProperty("sslmode", "disable");
        assertThatThrownBy(() -> DriverManager.getConnection(database.url(), other).close())
                .isInstanceOf(SQLException.class)
                .satisfies(e -> assertThat(((SQLException) e).getSQLState()).isEqualTo("28000"));
    }

    /** The check table of file 2: organization rows only in their organization, platform rows only in platform. */
    @Test
    @Order(8)
    void theCheckTableSeparatesOrganizationAndPlatformContext() throws Exception {
        String a = "00000000-0000-0000-0000-00000000000a";
        String b = "00000000-0000-0000-0000-00000000000b";
        database.admin("classguard", "INSERT INTO app.context_check VALUES ('" + a + "', 1, 'a'), ('" + b
                + "', 1, 'b'), (NULL, 1, 'platform');");
        try {
            assertThat(asApplication("organization", a, "SELECT string_agg(note, ',') FROM app.context_check"))
                    .isEqualTo("a");
            assertThat(asApplication("platform", "", "SELECT string_agg(note, ',') FROM app.context_check"))
                    .isEqualTo("platform");
            assertThat(asApplication("", "", "SELECT count(*)::text FROM app.context_check")).isEqualTo("0");
            assertThat(asApplication("organization", "", "SELECT count(*)::text FROM app.context_check"))
                    .isEqualTo("0");
            assertThatThrownBy(() -> asApplication("organization", a,
                    "INSERT INTO app.context_check VALUES ('" + b + "', 2, 'x') RETURNING 'x'"))
                    .isInstanceOf(SQLException.class).hasMessageContaining("row-level security");
            assertThatThrownBy(() -> asApplication("platform", "",
                    "INSERT INTO app.context_check VALUES ('" + a + "', 2, 'x') RETURNING 'x'"))
                    .isInstanceOf(SQLException.class).hasMessageContaining("row-level security");
            assertThat(asApplication("organization", a,
                    "INSERT INTO app.context_check VALUES ('" + a + "', 2, 'own') RETURNING note")).isEqualTo("own");
        } finally {
            database.admin("classguard", "DELETE FROM app.context_check;");
        }
    }

    private static String asApplication(String context, String organization, String sql) throws Exception {
        java.nio.file.Path secret = material.secretFile("app-db");
        database.setApplicationPassword(secret);
        Properties properties = new Properties();
        properties.setProperty("user", TestDatabase.APP_ROLE);
        properties.setProperty("password", java.nio.file.Files.readString(secret, StandardCharsets.UTF_8).strip());
        properties.setProperty("sslmode", "verify-full");
        properties.setProperty("sslrootcert", database.caCertificate().toString());
        try (Connection c = DriverManager.getConnection(database.url(), properties)) {
            c.setAutoCommit(false);
            try (Statement s = c.createStatement()) {
                if (!context.isEmpty()) {
                    s.execute("SELECT set_config('classguard.context', '" + context + "', true),"
                            + " set_config('classguard.organization_id', '" + organization + "', true)");
                }
                try (ResultSet rows = s.executeQuery(sql)) {
                    rows.next();
                    return rows.getString(1);
                }
            } finally {
                c.rollback();
            }
        }
    }
}
