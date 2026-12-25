package uz.classguard.platform.internal.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Properties;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestSchema;

/**
 * Part 3: the application account set up by database/setup/roles.sql has least rights (AT-200 e, AT-203;
 * §B4.3, §C4). Statements are sent directly over JDBC as the application account, bypassing B-STORE, to
 * prove that the database itself refuses them.
 */
class ApplicationRoleSecurityTest {

    private static TestMaterial material;
    private static StorageTestSupport support;
    private static TestDatabase database;

    @BeforeAll
    static void start() {
        database = TestDatabase.shared();
        material = TestMaterial.create();
        TestSchema.prepare(database);
        support = new StorageTestSupport(database, material, PoolSettings.defaults().withMaximumPoolSize(1));
    }

    @AfterAll
    static void stop() {
        support.close();
        material.close();
    }

    @Test
    void applicationRoleHasNoAttributeMembershipOrOwnership() {
        String attributes = database.admin("classguard", """
                SELECT rolsuper, rolinherit, rolcreaterole, rolcreatedb, rolcanlogin, rolreplication, rolbypassrls
                  FROM pg_roles WHERE rolname = 'classguard_app';""");
        assertThat(attributes).isEqualTo("f|f|f|f|t|f|f");
        // Part 7: the only membership is migration in the partition owner, without inheritance (§3.1).
        assertThat(database.admin("classguard", """
                SELECT count(*) FROM pg_auth_members m JOIN pg_roles r ON r.oid = m.member
                 WHERE r.rolname = 'classguard_app';""")).isEqualTo("0");
        assertThat(database.admin("classguard", """
                SELECT string_agg(pg_get_userbyid(m.roleid) || ':' || m.inherit_option || m.set_option, ','
                                  ORDER BY pg_get_userbyid(m.roleid))
                  FROM pg_auth_members m JOIN pg_roles r ON r.oid = m.member
                 WHERE r.rolname = 'classguard_migration';""")).isEqualTo("classguard_lookup_owner:falsetrue,classguard_partition_owner:falsetrue");
        assertThat(database.admin("classguard", """
                SELECT pg_get_userbyid(datdba) FROM pg_database WHERE datname = 'classguard';""")).isEqualTo("postgres");
        assertThat(database.admin("classguard", """
                SELECT (SELECT count(*) FROM pg_class WHERE relowner = r.oid)
                     + (SELECT count(*) FROM pg_namespace WHERE nspowner = r.oid)
                     + (SELECT count(*) FROM pg_proc WHERE proowner = r.oid)
                  FROM pg_roles r WHERE r.rolname = 'classguard_app';""")).isEqualTo("0");
        // Part 4 (P3-11): the migration account can sign in, only for the migration program, and has no attribute
        // beyond LOGIN; it owns the schema app, the application owns nothing.
        assertThat(database.admin("classguard", """
                SELECT rolsuper, rolinherit, rolcreaterole, rolcreatedb, rolcanlogin, rolreplication, rolbypassrls,
                       rolconnlimit
                  FROM pg_roles WHERE rolname = 'classguard_migration';""")).isEqualTo("f|f|f|f|t|f|f|2");
        assertThat(database.admin("classguard", """
                SELECT pg_get_userbyid(nspowner) FROM pg_namespace WHERE nspname = 'app';"""))
                .isEqualTo("classguard_migration");
    }

    @Test
    void publicHasNoRightOnTheDatabaseOrTheSchemaPublic() {
        assertThat(database.admin("classguard", """
                SELECT has_database_privilege('public', 'classguard', 'CONNECT'),
                       has_database_privilege('public', 'classguard', 'TEMPORARY'),
                       has_schema_privilege('public', 'public', 'USAGE'),
                       has_schema_privilege('public', 'public', 'CREATE'),
                       has_database_privilege('classguard_app', 'classguard', 'CONNECT'),
                       has_database_privilege('classguard_app', 'classguard', 'TEMPORARY'),
                       has_database_privilege('classguard_app', 'classguard', 'CREATE');""")).isEqualTo("f|f|f|f|t|f|f");
    }

    @Test
    void rowRulesAreEnabledAndForcedOnTheTestTable() {
        assertThat(database.admin("classguard", """
                SELECT relrowsecurity, relforcerowsecurity, pg_get_userbyid(relowner) FROM pg_class
                 WHERE oid = 'cgt_rls.notes'::regclass;""")).isEqualTo("t|t|cgt_owner");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "CREATE TABLE public.x (a int)",
        "CREATE TABLE cgt_rls.x (a int)",
        "CREATE SCHEMA x",
        "CREATE TEMPORARY TABLE x (a int)",
        "ALTER TABLE cgt_rls.notes NO FORCE ROW LEVEL SECURITY",
        "ALTER TABLE cgt_rls.notes DISABLE ROW LEVEL SECURITY",
        "DROP POLICY notes_org ON cgt_rls.notes",
        "DROP TABLE cgt_rls.notes",
        "TRUNCATE cgt_rls.notes",
        "CREATE ROLE x",
        "CREATE DATABASE x",
        "SET ROLE classguard_migration",
        "SET ROLE cgt_owner",
        "SET SESSION AUTHORIZATION postgres",
        "ALTER ROLE classguard_app BYPASSRLS",
        "SELECT pg_read_file('/etc/passwd')",
        "COPY cgt_rls.notes TO '/tmp/x'",
        // Part 4: the server cannot change the structure that the migration program made (D-94).
        "CREATE TABLE app.x (a int)",
        "DROP TABLE app.context_check",
        "ALTER TABLE app.context_check NO FORCE ROW LEVEL SECURITY",
        "UPDATE app.structure_version SET version = 3",
        "DELETE FROM app.structure_version",
        "INSERT INTO app.databasechangelog (id, author, filename, dateexecuted, orderexecuted, exectype)"
                + " VALUES ('x', 'x', 'x', now(), 99, 'EXECUTED')",
        "UPDATE app.databasechangeloglock SET locked = true"
    })
    void databaseRefusesStructureAndPrivilegeChanges(String sql) throws Exception {
        try (Connection c = support.dataSource.getConnection(); Statement s = c.createStatement()) {
            assertThatThrownBy(() -> s.execute(sql)).isInstanceOf(SQLException.class)
                    .satisfies(e -> assertThat(((SQLException) e).getSQLState()).isIn("42501", "0A000", "22023"));
        }
    }

    @Test
    void rowRulesCannotBeSwitchedOffByTheApplication() throws Exception {
        database.admin("classguard", "INSERT INTO cgt_rls.notes VALUES ('" + TestSchema.ORG_A + "', 1, 'a');");
        try (Connection c = support.dataSource.getConnection(); Statement s = c.createStatement()) {
            s.execute("SET row_security = off");
            assertThatThrownBy(() -> s.executeQuery("SELECT count(*) FROM cgt_rls.notes"))
                    .isInstanceOf(SQLException.class)
                    .satisfies(e -> assertThat(((SQLException) e).getSQLState()).isEqualTo("42501"))
                    .hasMessageContaining("row-level security");
            s.execute("RESET row_security");
            try (ResultSet rs = s.executeQuery("SELECT count(*) FROM cgt_rls.notes")) {
                rs.next();
                assertThat(rs.getLong(1)).as("no context, no rows").isZero();
            }
        }
    }

    @Test
    void serverRefusesConnectionsWithoutTlsAndForOtherAccountsOrDatabases() {
        Properties plain = new Properties();
        plain.setProperty("user", "classguard_app");
        plain.setProperty("password", "irrelevant");
        plain.setProperty("sslmode", "disable");
        assertThatThrownBy(() -> java.sql.DriverManager.getConnection(database.url(), plain).close())
                .isInstanceOf(SQLException.class)
                .satisfies(e -> assertThat(((SQLException) e).getSQLState()).isEqualTo("28000"))
                .hasMessageContaining("no encryption");
        Properties admin = new Properties();
        admin.setProperty("user", "postgres");
        admin.setProperty("password", "irrelevant");
        admin.setProperty("sslmode", "verify-full");
        admin.setProperty("sslrootcert", database.caCertificate().toString());
        assertThatThrownBy(() -> java.sql.DriverManager.getConnection(database.url(), admin).close())
                .isInstanceOf(SQLException.class)
                .satisfies(e -> assertThat(((SQLException) e).getSQLState()).isEqualTo("28000"));
        admin.setProperty("user", "classguard_app");
        assertThatThrownBy(() -> java.sql.DriverManager.getConnection(database.url("postgres"), admin).close())
                .isInstanceOf(SQLException.class)
                .satisfies(e -> assertThat(((SQLException) e).getSQLState()).isEqualTo("28000"));
    }
}
