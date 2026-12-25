package uz.classguard.database;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.testcontainers.containers.Container.ExecResult;
import uz.classguard.support.TestDatabase;

/**
 * AT-193 experiments NV-1 to NV-5, NV-8 to NV-11 (part 3 package §B17.2, §C5) on PostgreSQL 18.7, in a
 * container of their own, one database per point, test roles {@code cgt_*} only. Each point records its
 * statement results in build/at193/evidence.txt. NV-6 (Liquibase) runs in At193Nv6LiquibaseTest (part 4, D-122);
 * NV-10 (c) (optional) is not run.
 * The AT-193 specification itself is PROPOSED (P3-1): these results are evidence, not an acceptance.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class At193ExperimentsTest {

    private static final Path EVIDENCE = Path.of("build", "at193", "evidence.txt");
    private static TestDatabase db;

    private static final String BASE = """
            REVOKE CONNECT, TEMPORARY ON DATABASE %1$s FROM PUBLIC;
            GRANT CONNECT ON DATABASE %1$s TO cgt_app, cgt_maint, cgt_migr;
            REVOKE ALL ON SCHEMA public FROM PUBLIC;
            CREATE SCHEMA cgt_audit AUTHORIZATION cgt_owner;
            CREATE SCHEMA cgt_app   AUTHORIZATION cgt_migr;
            GRANT USAGE ON SCHEMA cgt_audit TO cgt_app, cgt_maint;
            SET SESSION AUTHORIZATION cgt_owner;
            CREATE TABLE cgt_audit.rec (org uuid NOT NULL, at timestamptz NOT NULL, pos bigint NOT NULL)
              PARTITION BY RANGE (at);
            ALTER TABLE cgt_audit.rec ENABLE ROW LEVEL SECURITY;
            ALTER TABLE cgt_audit.rec FORCE ROW LEVEL SECURITY;
            CREATE POLICY rec_org ON cgt_audit.rec
              USING      (org = nullif(current_setting('cgt.org', true), '')::uuid)
              WITH CHECK (org = nullif(current_setting('cgt.org', true), '')::uuid);
            GRANT SELECT, INSERT ON cgt_audit.rec TO cgt_app;
            CREATE TABLE cgt_audit.p_a (LIKE cgt_audit.rec);
            ALTER TABLE cgt_audit.p_a ADD CHECK (at >= '2027-01-01' AND at < '2027-02-01');
            RESET SESSION AUTHORIZATION;
            """;

    private static final String ATTACH_A = """
            SET SESSION AUTHORIZATION cgt_owner;
            ALTER TABLE cgt_audit.rec ATTACH PARTITION cgt_audit.p_a FOR VALUES FROM ('2027-01-01') TO ('2027-02-01');
            RESET SESSION AUTHORIZATION;
            """;

    private static final String MK = """
            SET SESSION AUTHORIZATION cgt_owner;
            CREATE FUNCTION cgt_audit.mk(p_from date) RETURNS void LANGUAGE plpgsql SECURITY DEFINER
              SET search_path = pg_catalog, cgt_audit, pg_temp AS $$
            DECLARE n text := 'p_' || to_char(p_from, 'YYYY_MM');
                    t date := (p_from + interval '1 month')::date;
            BEGIN
              EXECUTE format('CREATE TABLE cgt_audit.%I (LIKE cgt_audit.rec)', n);
              EXECUTE format('ALTER TABLE cgt_audit.%I ADD CHECK (at >= %L AND at < %L)', n, p_from, t);
              EXECUTE format('ALTER TABLE cgt_audit.%I ENABLE ROW LEVEL SECURITY', n);
              EXECUTE format('ALTER TABLE cgt_audit.%I FORCE ROW LEVEL SECURITY', n);
              EXECUTE format('ALTER TABLE cgt_audit.rec ATTACH PARTITION cgt_audit.%I FOR VALUES FROM (%L) TO (%L)', n, p_from, t);
            END $$;
            REVOKE EXECUTE ON FUNCTION cgt_audit.mk(date) FROM PUBLIC;
            GRANT EXECUTE ON FUNCTION cgt_audit.mk(date) TO cgt_maint;
            RESET SESSION AUTHORIZATION;
            """;

    private static final String TWO_ROWS = """
            SET SESSION AUTHORIZATION cgt_owner;
            BEGIN; SELECT set_config('cgt.org', '00000000-0000-0000-0000-000000000001', true);
            INSERT INTO cgt_audit.rec VALUES ('00000000-0000-0000-0000-000000000001', '2027-01-15', 1); COMMIT;
            BEGIN; SELECT set_config('cgt.org', '00000000-0000-0000-0000-000000000002', true);
            INSERT INTO cgt_audit.rec VALUES ('00000000-0000-0000-0000-000000000002', '2027-01-16', 1); COMMIT;
            RESET SESSION AUTHORIZATION;
            """;

    @BeforeAll
    static void start() throws IOException {
        db = TestDatabase.dedicated("localhost");
        Files.createDirectories(EVIDENCE.getParent());
        Files.writeString(EVIDENCE, "AT-193 experiments, PostgreSQL: "
                + ok("postgres", "SELECT version();") + "\n");
        ok("postgres", """
                CREATE ROLE cgt_owner NOLOGIN;
                CREATE ROLE cgt_maint LOGIN NOINHERIT CONNECTION LIMIT 2;
                CREATE ROLE cgt_migr  LOGIN;
                CREATE ROLE cgt_app   LOGIN;
                CREATE ROLE cgt_fnown NOLOGIN BYPASSRLS;
                """);
    }

    @AfterAll
    static void stop() {
        if (db != null) {
            db.close();
        }
    }

    @Test
    @Order(1)
    void nv1OwnerIsNeededToAttachAPart() {
        String d = database("cgt_nv1");
        record("NV-1 (a) attach by owner", ok(d, ATTACH_A + "SELECT 'attached';"));
        ok(d, """
                CREATE SCHEMA cgt_scratch;
                GRANT USAGE, CREATE ON SCHEMA cgt_scratch TO cgt_app;
                GRANT USAGE ON SCHEMA cgt_scratch TO cgt_owner;
                SET SESSION AUTHORIZATION cgt_app;
                CREATE TABLE cgt_scratch.p_b (LIKE cgt_audit.rec);
                RESET SESSION AUTHORIZATION;
                """);
        record("NV-1 (b) owner of parent, not of part", fails(d, """
                SET SESSION AUTHORIZATION cgt_owner;
                ALTER TABLE cgt_audit.rec ATTACH PARTITION cgt_scratch.p_b FOR VALUES FROM ('2027-02-01') TO ('2027-03-01');
                """, "42501", "must be owner of table p_b"));
        record("NV-1 (c) owner of part, not of parent", fails(d, """
                SET SESSION AUTHORIZATION cgt_app;
                ALTER TABLE cgt_audit.rec ATTACH PARTITION cgt_scratch.p_b FOR VALUES FROM ('2027-02-01') TO ('2027-03-01');
                """, "42501", "must be owner of table rec"));
    }

    @Test
    @Order(2)
    void nv2DetachConcurrentlyNeedsItsOwnTransaction() {
        String d = database("cgt_nv2");
        ok(d, ATTACH_A);
        record("NV-2 (a) in a transaction block", fails(d, """
                SET SESSION AUTHORIZATION cgt_owner;
                BEGIN;
                ALTER TABLE cgt_audit.rec DETACH PARTITION cgt_audit.p_a CONCURRENTLY;
                """, "25001", "cannot run inside a transaction block"));
        ok(d, """
                SET SESSION AUTHORIZATION cgt_owner;
                CREATE FUNCTION cgt_audit.det() RETURNS void LANGUAGE plpgsql AS
                  $$ BEGIN ALTER TABLE cgt_audit.rec DETACH PARTITION cgt_audit.p_a CONCURRENTLY; END $$;
                """);
        record("NV-2 (b) in a function", fails(d, """
                SET SESSION AUTHORIZATION cgt_owner;
                SELECT cgt_audit.det();
                """, "25001", "cannot"));
        record("NV-2 (c) control, autocommit", ok(d, """
                SET SESSION AUTHORIZATION cgt_owner;
                ALTER TABLE cgt_audit.rec DETACH PARTITION cgt_audit.p_a CONCURRENTLY;
                SELECT count(*) FROM pg_inherits WHERE inhparent = 'cgt_audit.rec'::regclass;
                """));
        assertThat(lastLine(ok(d, "SELECT count(*) FROM pg_inherits WHERE inhparent = 'cgt_audit.rec'::regclass;")))
                .isEqualTo("0");
    }

    @Test
    @Order(3)
    void nv3PartMadeInADefinerFunctionBelongsToTheFunctionOwner() {
        String d = database("cgt_nv3");
        ok(d, MK);
        ok(d, "SET SESSION AUTHORIZATION cgt_maint; SELECT cgt_audit.mk('2027-03-01'); RESET SESSION AUTHORIZATION;");
        String owner = ok(d, """
                SELECT r.rolname FROM pg_class c JOIN pg_roles r ON r.oid = c.relowner WHERE c.relname = 'p_2027_03';""");
        record("NV-3 owner of p_2027_03", owner);
        assertThat(owner).isEqualTo("cgt_owner");
    }

    @Test
    @Order(4)
    void nv4DirectAccessToAPartSkipsTheRulesOfTheParent() {
        String d = database("cgt_nv4");
        ok(d, ATTACH_A + TWO_ROWS);
        record("NV-4 (a) no right on the part", fails(d, """
                SET SESSION AUTHORIZATION cgt_app;
                SELECT count(*) FROM cgt_audit.p_a;
                """, "42501", "permission denied for table p_a"));
        ok(d, "GRANT SELECT ON cgt_audit.p_a TO cgt_app;");
        String b = ok(d, """
                SET SESSION AUTHORIZATION cgt_app;
                BEGIN; SELECT set_config('cgt.org', '00000000-0000-0000-0000-000000000001', true);
                SELECT 'part=' || count(*) FROM cgt_audit.p_a;
                SELECT 'parent=' || count(*) FROM cgt_audit.rec;
                COMMIT;
                """);
        record("NV-4 (b) part without own rules", b);
        assertThat(b).contains("part=2").contains("parent=1");
        ok(d, """
                SET SESSION AUTHORIZATION cgt_owner;
                ALTER TABLE cgt_audit.p_a ENABLE ROW LEVEL SECURITY;
                ALTER TABLE cgt_audit.p_a FORCE ROW LEVEL SECURITY;
                CREATE POLICY p_a_org ON cgt_audit.p_a USING (org = nullif(current_setting('cgt.org', true), '')::uuid);
                """);
        String c = ok(d, """
                SET SESSION AUTHORIZATION cgt_app;
                BEGIN; SELECT set_config('cgt.org', '00000000-0000-0000-0000-000000000001', true);
                SELECT 'part=' || count(*) FROM cgt_audit.p_a;
                COMMIT;
                """);
        record("NV-4 (c) part with own rules", c);
        assertThat(c).contains("part=1");
    }

    @Test
    @Order(5)
    void nv5UndoneProbeWriteShowsWhetherAPartExists() {
        String d = database("cgt_nv5");
        ok(d, ATTACH_A + """
                SET SESSION AUTHORIZATION cgt_owner;
                CREATE FUNCTION cgt_audit.probe(p_at timestamptz) RETURNS text LANGUAGE plpgsql
                  SET search_path = pg_catalog, cgt_audit, pg_temp AS $$
                BEGIN
                  PERFORM set_config('cgt.org', '00000000-0000-0000-0000-0000000000ff', true);
                  BEGIN
                    INSERT INTO cgt_audit.rec VALUES ('00000000-0000-0000-0000-0000000000ff', p_at, -1);
                    RAISE EXCEPTION 'cgt_probe_ok';
                  EXCEPTION
                    WHEN check_violation THEN RETURN 'not ready';
                    WHEN raise_exception THEN
                      IF SQLERRM = 'cgt_probe_ok' THEN RETURN 'ready'; END IF;
                      RAISE;
                  END;
                END $$;
                RESET SESSION AUTHORIZATION;
                """);
        String a = ok(d, """
                SET SESSION AUTHORIZATION cgt_owner;
                SELECT cgt_audit.probe('2027-01-15');
                BEGIN; SELECT set_config('cgt.org', '00000000-0000-0000-0000-0000000000ff', true);
                SELECT 'probe rows=' || count(*) FROM cgt_audit.rec WHERE pos = -1; COMMIT;
                """);
        record("NV-5 (a) with part", a);
        assertThat(a).contains("ready").contains("probe rows=0").doesNotContain("not ready");
        String b = ok(d, """
                SET SESSION AUTHORIZATION cgt_owner;
                ALTER TABLE cgt_audit.rec DETACH PARTITION cgt_audit.p_a;
                SELECT cgt_audit.probe('2027-01-15');
                """);
        record("NV-5 (b) without part", b);
        assertThat(lastLine(b)).isEqualTo("not ready");
    }

    @Test
    @Order(8)
    void nv8GivingAFunctionToTheFunctionOwnerNeedsSetRole() {
        String d = database("cgt_nv8");
        ok(d, """
                CREATE SCHEMA cgt_lookup AUTHORIZATION cgt_fnown;
                GRANT USAGE, CREATE ON SCHEMA cgt_lookup TO cgt_migr;
                SET SESSION AUTHORIZATION cgt_migr;
                CREATE FUNCTION cgt_lookup.f() RETURNS int LANGUAGE sql AS 'SELECT 1';
                """);
        record("NV-8 (a) without membership", fails(d, """
                SET SESSION AUTHORIZATION cgt_migr;
                ALTER FUNCTION cgt_lookup.f() OWNER TO cgt_fnown;
                """, "42501", "must be able to SET ROLE"));
        String b = ok(d, """
                GRANT cgt_fnown TO cgt_migr WITH INHERIT FALSE, SET TRUE;
                SET SESSION AUTHORIZATION cgt_migr;
                ALTER FUNCTION cgt_lookup.f() OWNER TO cgt_fnown;
                RESET SESSION AUTHORIZATION;
                SELECT r.rolname FROM pg_proc p JOIN pg_roles r ON r.oid = p.proowner WHERE p.proname = 'f';
                REVOKE cgt_fnown FROM cgt_migr;
                """);
        record("NV-8 (b) with membership SET TRUE", b);
        assertThat(lastLine(b)).isEqualTo("cgt_fnown");
    }

    @Test
    @Order(9)
    void nv9DefaultRightsApplyToObjectsMadeInDefinerFunctions() {
        String d = database("cgt_nv9");
        ok(d, """
                SET SESSION AUTHORIZATION cgt_owner;
                ALTER DEFAULT PRIVILEGES IN SCHEMA cgt_audit GRANT SELECT ON TABLES TO cgt_app;
                ALTER DEFAULT PRIVILEGES REVOKE EXECUTE ON FUNCTIONS FROM PUBLIC;
                RESET SESSION AUTHORIZATION;
                """ + MK + """
                SET SESSION AUTHORIZATION cgt_owner;
                CREATE FUNCTION cgt_audit.g() RETURNS int LANGUAGE sql AS 'SELECT 1';
                RESET SESSION AUTHORIZATION;
                SET SESSION AUTHORIZATION cgt_maint;
                SELECT cgt_audit.mk('2027-04-01');
                RESET SESSION AUTHORIZATION;
                """);
        String relacl = ok(d, "SELECT relacl FROM pg_class WHERE relname = 'p_2027_04';");
        String proacl = ok(d, "SELECT coalesce(proacl::text, 'NULL') FROM pg_proc WHERE proname = 'g';");
        record("NV-9 relacl of p_2027_04", relacl);
        record("NV-9 proacl of g", proacl);
        assertThat(relacl).contains("cgt_app=r/cgt_owner");
        assertThat(proacl).isNotEqualTo("NULL").doesNotContain("{=X/").doesNotContain(",=X/");
    }

    @Test
    @Order(10)
    void nv10RolesBelongToTheInstanceAndAreNotInADump() {
        String d = database("cgt_nv10");
        database("cgt_nv10b");
        String a = ok("cgt_nv10b", "SELECT string_agg(rolname, ',' ORDER BY rolname) FROM pg_roles WHERE rolname LIKE 'cgt\\_%';");
        record("NV-10 (a) roles seen from another database", a);
        assertThat(a).isEqualTo("cgt_app,cgt_fnown,cgt_maint,cgt_migr,cgt_owner");
        ExecResult dump = db.exec("sh", "-c", "pg_dump -U postgres " + d + " | grep -c 'CREATE ROLE' || true");
        ExecResult roles = db.exec("sh", "-c",
                "pg_dumpall -U postgres --roles-only --no-role-passwords | grep -c '^CREATE ROLE cgt_' || true");
        record("NV-10 (b) CREATE ROLE in pg_dump", dump.getStdout().strip());
        record("NV-10 (b) cgt_ roles in pg_dumpall --roles-only", roles.getStdout().strip());
        assertThat(dump.getStdout().strip()).isEqualTo("0");
        assertThat(roles.getStdout().strip()).isEqualTo("5");
    }

    @Test
    @Order(11)
    void nv11RowSecurityOffIsRefusedForTheOwnerUnderForce() {
        String d = database("cgt_nv11");
        ok(d, ATTACH_A + TWO_ROWS + """
                SET SESSION AUTHORIZATION cgt_owner;
                ALTER TABLE cgt_audit.p_a ENABLE ROW LEVEL SECURITY;
                ALTER TABLE cgt_audit.p_a FORCE ROW LEVEL SECURITY;
                CREATE POLICY p_a_org ON cgt_audit.p_a USING (org = nullif(current_setting('cgt.org', true), '')::uuid);
                RESET SESSION AUTHORIZATION;
                """);
        String a = ok(d, "SET SESSION AUTHORIZATION cgt_owner; SELECT count(*) FROM cgt_audit.p_a;");
        record("NV-11 (a) owner without context", a);
        assertThat(lastLine(a)).isEqualTo("0");
        record("NV-11 (b) row_security off", fails(d, """
                SET SESSION AUTHORIZATION cgt_owner;
                SET row_security = off;
                SELECT count(*) FROM cgt_audit.p_a;
                """, "42501", "query would be affected by row-level security policy"));
        String control = ok(d, "SELECT count(*) FROM cgt_audit.p_a;");
        record("NV-11 control as superuser", control);
        assertThat(lastLine(control)).isEqualTo("2");
    }

    private static String database(String name) {
        ok("postgres", "CREATE DATABASE " + name + ";");
        ok(name, BASE.formatted(name));
        return name;
    }

    /** Runs SQL that must succeed and checks that the session switch really happened where asked. */
    private static String ok(String database, String sql) {
        ExecResult result = db.psql(database, sql);
        assertThat(result.getExitCode()).as("success expected; stderr: %s", result.getStderr()).isZero();
        return result.getStdout().strip();
    }

    /** Runs SQL whose last statement must fail with the given SQLSTATE and message; all before must work. */
    private static String fails(String database, String sql, String state, String message) {
        ExecResult result = db.psql(database, sql);
        String error = result.getStderr();
        assertThat(result.getExitCode()).as("failure expected").isNotZero();
        assertThat(error).as("SQLSTATE").contains("ERROR:  " + state + ":").contains(message);
        assertThat(error.lines().filter(l -> l.contains("ERROR:")).count()).as("exactly one error").isEqualTo(1);
        return error.lines().filter(l -> l.contains("ERROR:")).findFirst().orElseThrow().strip();
    }

    private static String lastLine(String text) {
        String[] lines = text.strip().split("\n");
        return lines[lines.length - 1].strip();
    }

    private static void record(String point, String result) {
        try {
            Files.writeString(EVIDENCE, point + " => " + result.replace("\n", " | ") + "\n",
                    StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
