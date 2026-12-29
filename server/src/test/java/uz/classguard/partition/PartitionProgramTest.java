package uz.classguard.partition;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;

/**
 * The part maintenance program (D-143, DATABASE_ARCHITECTURE §3, §5.1): with its own account it makes the missing audit
 * parts of the present month and the next two, is idempotent, keeps every existing part and record, and refuses wrong
 * settings, the application account and a database without function 1, never showing a value.
 */
class PartitionProgramTest {

    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("yyyy_MM");

    private static TestMaterial material;
    private static TestDatabase database;

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
    }

    @AfterAll
    static void stop() {
        database.close();
        material.close();
    }

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    private record Run(int code, String out, String err) {
    }

    private static Run run(List<String> arguments) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        int code = PartitionProgram.run(arguments.toArray(String[]::new),
                new PrintStream(out, true, StandardCharsets.UTF_8), new PrintStream(err, true, StandardCharsets.UTF_8));
        return new Run(code, out.toString(StandardCharsets.UTF_8), err.toString(StandardCharsets.UTF_8));
    }

    private static String month(int ahead) {
        return YearMonth.now(ZoneOffset.UTC).plusMonths(ahead).format(MONTH);
    }

    private static String parts() {
        return sql("""
                SELECT string_agg(c.relname || ':' || pg_get_userbyid(c.relowner) || ':' || c.relrowsecurity || ':'
                       || c.relforcerowsecurity || ':' || coalesce(c.relacl::text, '-'), ',' ORDER BY c.relname)
                  FROM pg_inherits i JOIN pg_class c ON c.oid = i.inhrelid
                 WHERE i.inhparent IN ('audit.organization_record'::regclass, 'audit.platform_record'::regclass);""");
    }

    private static String records() {
        return sql("SELECT (SELECT count(*) FROM audit.organization_record) || '|'"
                + " || (SELECT count(*) FROM audit.platform_record) || '|'"
                + " || (SELECT coalesce(max(chain_value), '') FROM audit.platform_record);");
    }

    /** Missing parts are made with the rules of part 7; a second run makes none; nothing existing changes. */
    @Test
    void makesTheMissingPartsOnceAndKeepsEverythingElse() {
        String latest = month(2);
        sql("DROP TABLE audit.organization_record_" + latest + "; DROP TABLE audit.platform_record_" + latest + ";");
        sql("INSERT INTO audit.platform_record (position, id, stored_at, actor_kind, action, result, details,"
                + " previous_value, chain_value) VALUES (1000, gen_random_uuid(), now(), 'system', 'test.kept',"
                + " 'success', '{}', repeat('0', 64), repeat('a', 64)), (1001, gen_random_uuid(), now()"
                + " + interval '1 month', 'system', 'test.kept', 'success', '{}', repeat('a', 64), repeat('b', 64));");
        String partsBefore = parts();
        String recordsBefore = records();
        assertThat(recordsBefore).as("records in the present and the next part").startsWith("0|2|");

        Run first = run(database.partitionArguments(material));
        assertThat(first.code()).as(first.err()).isZero();
        assertThat(first.out()).contains("partition: done; 2 audit part(s) created");

        String partsAfter = parts();
        for (String existing : partsBefore.split(",")) {
            assertThat(partsAfter.split(",")).as("an existing part keeps its owner, rules and rights")
                    .contains(existing);
        }
        for (String parent : List.of("organization_record", "platform_record")) {
            assertThat(partsAfter).contains(parent + "_" + month(0) + ":", parent + "_" + month(1) + ":",
                    parent + "_" + latest + ":classguard_partition_owner:true:true:");
        }
        assertThat(records()).as("no record touched").isEqualTo(recordsBefore);

        Run second = run(database.partitionArguments(material));
        assertThat(second.code()).as(second.err()).isZero();
        assertThat(second.out()).contains("partition: done; 0 audit part(s) created");
        assertThat(parts()).isEqualTo(partsAfter);
        assertThat(records()).isEqualTo(recordsBefore);
    }

    /** Wrong settings give exit 2 and name the setting, never its value; the application account is refused. */
    @Test
    void wrongSettingsAreRefusedWithoutShowingAValue() {
        Run unknown = run(List.of("--classguard.partition.password=hunter2-secret", "plain"));
        assertThat(unknown.code()).isEqualTo(PartitionProgram.CONFIGURATION);
        assertThat(unknown.err()).contains("unknown setting", "not of the form --key=value", "missing")
                .doesNotContain("hunter2-secret");

        List<String> arguments = new ArrayList<>(database.partitionArguments(material));
        arguments.replaceAll(a -> a.startsWith("--classguard.partition.username=")
                ? "--classguard.partition.username=classguard_app" : a);
        Run app = run(arguments);
        assertThat(app.code()).isEqualTo(PartitionProgram.CONFIGURATION);
        assertThat(app.err()).contains("must differ from the application account");

        // D-287: a remote host is allowed, a malformed one is not.
        List<String> malformed = new ArrayList<>(database.partitionArguments(material));
        malformed.replaceAll(a -> a.startsWith("--classguard.partition.url=")
                ? "--classguard.partition.url=jdbc:postgresql://db..example.org:5432/classguard" : a);
        assertThat(run(malformed).code()).isEqualTo(PartitionProgram.CONFIGURATION);

        // The optional connect timeout: whole seconds from 1 to 120.
        List<String> slow = new ArrayList<>(database.partitionArguments(material));
        slow.add("--classguard.partition.connect-timeout=0");
        Run zero = run(slow);
        assertThat(zero.code()).isEqualTo(PartitionProgram.CONFIGURATION);
        assertThat(zero.err()).contains("classguard.partition.connect-timeout: a whole number of seconds");
        slow.set(slow.size() - 1, "--classguard.partition.connect-timeout=30");
        Run accepted = run(slow);
        assertThat(accepted.code()).as(accepted.err()).isZero();
    }

    /** A wrong password and a database without function 1 give exit 3, without the password in the message. */
    @Test
    void databaseFailuresGiveExit3WithoutValues() {
        List<String> arguments = new ArrayList<>(database.partitionArguments(material));
        Path wrong = material.secretFile("partition-wrong");
        arguments.replaceAll(a -> a.startsWith("--classguard.partition.password-file=")
                ? "--classguard.partition.password-file=" + wrong : a);
        Run refused = run(arguments);
        assertThat(refused.code()).isEqualTo(PartitionProgram.DATABASE);
        assertThat(refused.err()).startsWith("partition: ").doesNotContain(material.secretValues().toArray(String[]::new));

        try (TestDatabase empty = TestDatabase.dedicatedWithoutMigration("localhost")) {
            Run unmigrated = run(empty.partitionArguments(material));
            assertThat(unmigrated.code()).isEqualTo(PartitionProgram.DATABASE);
            assertThat(unmigrated.err()).contains("function audit.create_parts is missing");
        }
    }

    /**
     * The compiled program holds no SQL that changes or removes anything: its only statement besides the catalog
     * check is function 1 with two months; it never removes a part (K-19 is open) and never writes a table.
     */
    @Test
    void theCompiledProgramHoldsOnlyFunctionOne() throws Exception {
        String constants;
        try (var in = PartitionProgram.class.getResourceAsStream("PartitionProgram.class")) {
            constants = new String(in.readAllBytes(), StandardCharsets.ISO_8859_1);
        }
        assertThat(constants).contains("SELECT audit.create_parts(2)");
        for (String forbidden : List.of("DROP", "DELETE", "INSERT", "UPDATE", "TRUNCATE", "ALTER", "DETACH",
                "remove_part", "create_parts(3)", "SET ROLE", "set_config")) {
            assertThat(constants).as(forbidden).doesNotContainIgnoringCase(forbidden);
        }
    }
}
