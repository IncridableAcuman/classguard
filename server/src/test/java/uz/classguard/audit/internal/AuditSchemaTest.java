package uz.classguard.audit.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.Container.ExecResult;
import uz.classguard.support.TestDatabase;

/**
 * Structure and rights of the audit tables (D-72, D-92, DATABASE_ARCHITECTURE §3.1, §5.1; AT-180 role and function
 * part): partition owner, parts of the present and the next two months, no default part, forced row rules on every
 * part, function 1 only for partition maintenance, the parts it creates belong to the partition owner, and the
 * maintenance account has no right on any table.
 */
class AuditSchemaTest {

    private static TestDatabase database;

    @BeforeAll
    static void start() {
        database = TestDatabase.dedicated("localhost");
    }

    @AfterAll
    static void stop() {
        database.close();
    }

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    private static String month(int ahead) {
        return LocalDate.now(ZoneOffset.UTC).withDayOfMonth(1).plusMonths(ahead)
                .format(DateTimeFormatter.ofPattern("yyyy_MM"));
    }

    @Test
    void partsOfThePresentAndTheNextTwoMonthsExistWithoutADefaultPart() {
        String parts = sql("""
                SELECT string_agg(c.relname || ':' || pg_get_userbyid(c.relowner) || ':' || c.relrowsecurity
                                  || c.relforcerowsecurity || ':' || coalesce(c.relacl::text, '-'), ',' ORDER BY c.relname)
                  FROM pg_inherits i JOIN pg_class c ON c.oid = i.inhrelid
                 WHERE i.inhparent IN ('audit.organization_record'::regclass, 'audit.platform_record'::regclass);""");
        for (String table : new String[] {"organization_record", "platform_record"}) {
            for (int ahead = 0; ahead <= 2; ahead++) {
                assertThat(parts).contains(table + "_" + month(ahead) + ":classguard_partition_owner:truetrue:");
            }
        }
        assertThat(parts).doesNotContain("classguard_app").doesNotContain("classguard_partition_maintenance");
        assertThat(sql("SELECT count(*) FROM pg_partitioned_table WHERE partdefid <> 0 AND partrelid IN"
                + " ('audit.organization_record'::regclass, 'audit.platform_record'::regclass);")).isEqualTo("0");
        assertThat(sql("SELECT string_agg(relname || ':' || pg_get_userbyid(relowner) || ':' || relforcerowsecurity,"
                + " ',' ORDER BY relname) FROM pg_class WHERE oid IN ('audit.organization_record'::regclass,"
                + " 'audit.platform_record'::regclass);"))
                .isEqualTo("organization_record:classguard_partition_owner:true,"
                        + "platform_record:classguard_partition_owner:true");
    }

    @Test
    void rightsFollowTheTableOfDatabaseArchitecture() {
        assertThat(sql("""
                SELECT has_table_privilege('classguard_app', 'audit.organization_record', 'SELECT'),
                       has_table_privilege('classguard_app', 'audit.organization_record', 'INSERT'),
                       has_table_privilege('classguard_app', 'audit.organization_record', 'UPDATE'),
                       has_table_privilege('classguard_app', 'audit.organization_record', 'DELETE'),
                       has_table_privilege('classguard_app', 'audit.organization_record', 'TRUNCATE'),
                       has_table_privilege('classguard_app', 'audit.platform_record', 'SELECT,INSERT'),
                       has_table_privilege('classguard_app', 'audit.platform_record', 'UPDATE'),
                       has_table_privilege('classguard_app', 'app.organization_chain', 'SELECT,INSERT,UPDATE'),
                       has_table_privilege('classguard_app', 'app.organization_chain', 'DELETE'),
                       has_table_privilege('classguard_app', 'app.platform_chain', 'SELECT,UPDATE'),
                       has_table_privilege('classguard_app', 'app.platform_chain', 'INSERT'),
                       has_table_privilege('classguard_app', 'app.platform_chain', 'DELETE'),
                       has_schema_privilege('classguard_app', 'audit', 'CREATE'),
                       has_schema_privilege('classguard_migration', 'audit', 'CREATE');"""))
                .isEqualTo("t|t|f|f|f|t|f|t|f|t|f|f|f|f");
        assertThat(sql("SELECT has_table_privilege('classguard_app', 'audit.organization_record_" + month(0)
                + "', 'SELECT'), has_table_privilege('classguard_app', 'audit.organization_record_" + month(0)
                + "', 'INSERT');")).as("no right on a part itself").isEqualTo("f|f");
    }

    @Test
    void functionOneIsOnlyForPartitionMaintenance() {
        assertThat(sql("""
                SELECT pg_get_userbyid(proowner), prosecdef, array_to_string(proconfig, ',')
                  FROM pg_proc WHERE oid = 'audit.create_parts(integer)'::regprocedure;"""))
                .isEqualTo("classguard_partition_owner|t|search_path=pg_catalog, audit, pg_temp,lock_timeout=2s");
        assertThat(sql("""
                SELECT has_function_privilege('classguard_partition_maintenance', 'audit.create_parts(integer)', 'EXECUTE'),
                       has_function_privilege('classguard_app', 'audit.create_parts(integer)', 'EXECUTE'),
                       has_function_privilege('classguard_migration', 'audit.create_parts(integer)', 'EXECUTE'),
                       has_function_privilege('public', 'audit.create_parts(integer)', 'EXECUTE');"""))
                .isEqualTo("t|f|f|f");
    }

    /** NV point of §3.2: a part made inside the definer function belongs to the function owner. */
    @Test
    void partsMadeByTheMaintenanceAccountBelongToThePartitionOwner() {
        assertThat(sql("SET ROLE classguard_partition_maintenance; SELECT audit.create_parts(3);")).isEqualTo("2");
        assertThat(sql("SET ROLE classguard_partition_maintenance; SELECT audit.create_parts(3);"))
                .as("idempotent").isEqualTo("0");
        assertThat(sql("SELECT pg_get_userbyid(relowner) || ':' || relforcerowsecurity FROM pg_class"
                + " WHERE oid = 'audit.platform_record_" + month(3) + "'::regclass;"))
                .isEqualTo("classguard_partition_owner:true");
        ExecResult tooFar = database.psql("classguard",
                "SET ROLE classguard_partition_maintenance; SELECT audit.create_parts(4);");
        assertThat(tooFar.getExitCode()).isNotZero();
        assertThat(tooFar.getStderr()).contains("22023");
    }

    @Test
    void theMaintenanceAccountHasNoRightOnAnyTable() {
        assertThat(sql("""
                SELECT count(*) FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
                 WHERE n.nspname IN ('app', 'audit') AND c.relkind IN ('r', 'p')
                   AND (has_table_privilege('classguard_partition_maintenance', c.oid, 'SELECT')
                     OR has_table_privilege('classguard_partition_maintenance', c.oid, 'INSERT')
                     OR has_table_privilege('classguard_partition_maintenance', c.oid, 'UPDATE')
                     OR has_table_privilege('classguard_partition_maintenance', c.oid, 'DELETE'));"""))
                .isEqualTo("0");
        assertThat(sql("""
                SELECT rolcanlogin, rolinherit, rolsuper, rolbypassrls, rolconnlimit
                  FROM pg_roles WHERE rolname = 'classguard_partition_maintenance';""")).isEqualTo("t|f|f|f|1");
        assertThat(sql("SELECT rolcanlogin, rolbypassrls FROM pg_roles WHERE rolname = 'classguard_partition_owner';"))
                .isEqualTo("f|f");
    }

    @Test
    void onlyMigrationIsAMemberOfThePartitionOwnerAndWithoutInheritance() {
        assertThat(sql("""
                SELECT string_agg(pg_get_userbyid(member) || '>' || pg_get_userbyid(roleid) || ':' || inherit_option
                                  || set_option || admin_option, ','
                                  ORDER BY pg_get_userbyid(roleid))
                  FROM pg_auth_members
                 WHERE pg_get_userbyid(member) LIKE 'classguard%' OR pg_get_userbyid(roleid) LIKE 'classguard%';"""))
                .isEqualTo("classguard_migration>classguard_lookup_owner:falsetruefalse,"
                        + "classguard_migration>classguard_partition_owner:falsetruefalse");
    }
}
