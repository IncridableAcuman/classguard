package uz.classguard.platform.internal.storage;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Part 3 (§B8.1, §C7): module SQL cannot change the context or the transaction. */
class SqlTextCheckTest {

    @ParameterizedTest
    @ValueSource(strings = {
        "SELECT set_config('classguard.organization_id', 'x', false)",
        "select SET_CONFIG('classguard.context','platform',true)",
        "SELECT \"set_config\"('a','b',false)",
        "SET classguard.organization_id = 'x'",
        "  set local role postgres",
        "RESET classguard.organization_id",
        "BEGIN", "COMMIT", "ROLLBACK", "SAVEPOINT a", "START TRANSACTION", "END", "DISCARD ALL",
        "SELECT 1; SELECT 2",
        "SELECT 1 -- comment",
        "SELECT /* x */ 1",
        "SELECT U&\"\\0073et_config\"('a','b',false)",
        "DO $$ BEGIN END $$",
        "CREATE TABLE t (a int)", "DROP TABLE t", "ALTER TABLE t NO FORCE ROW LEVEL SECURITY", "TRUNCATE t",
        "GRANT SELECT ON t TO PUBLIC", "COPY t TO '/tmp/x'",
        "SELECT pg_read_file('/etc/passwd')",
        "UPDATE t SET a = 1 WHERE current_setting('row_security') = 'on'",
        "WITH x AS (SELECT set_config('a', 'b', true)) SELECT * FROM x",
        "", "   "
    })
    void refusesTextThatCouldChangeTheContextOrTheTransaction(String sql) {
        assertThatThrownBy(() -> SqlTextCheck.check(sql)).isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "SELECT 1",
        "SELECT id, name FROM app.users WHERE id = ?",
        "INSERT INTO app.users (id, name) VALUES (?, ?)",
        "UPDATE app.users SET name = ? WHERE id = ?",
        "DELETE FROM app.users WHERE id = ?",
        "WITH x AS (SELECT 1 AS a) SELECT a FROM x",
        "SELECT current_setting('classguard.organization_id', true) AS org",
        "LOCK TABLE app.organizations IN SHARE MODE"
    })
    void allowsOrdinaryStatements(String sql) {
        assertThatCode(() -> SqlTextCheck.check(sql)).doesNotThrowAnyException();
    }
}
