package uz.classguard.platform.internal.storage;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;
import java.sql.SQLTransientConnectionException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.UncategorizedSQLException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.TransactionTimedOutException;
import uz.classguard.platform.api.StorageException;

/** Part 3 (§B8.2, §B21): failures are mapped by SQLSTATE; messages carry no SQL and no value. */
class ErrorMappingTest {

    @ParameterizedTest
    @CsvSource({
        "08006, Unavailable", "08001, Unavailable", "57P01, Unavailable", "57P02, Unavailable",
        "57P03, Unavailable", "53300, Unavailable",
        "57014, Timeout", "55P03, Timeout", "25P03, Timeout", "25P04, Timeout",
        "40P01, Conflict", "40001, Conflict", "23505, Conflict",
        "42501, NotPermitted", "53100, StorageFull",
        "23514, Failed", "42P01, Failed", "22P02, Failed"
    })
    void mapsBySqlState(String state, String kind) {
        SQLException cause = new SQLException("secret-looking detail SELECT * FROM x", state);
        StorageException mapped = ErrorMapping.map(new UncategorizedSQLException("task", "SELECT secret", cause));
        assertThat(mapped.getClass().getSimpleName()).isEqualTo(kind);
        assertThat(mapped.sqlState()).isEqualTo(state);
        assertThat(mapped.getMessage()).doesNotContain("SELECT").doesNotContain("secret").contains(state);
        assertThat(mapped.getCause()).isNull();
    }

    @Test
    void mapsPoolAndTransactionFailuresWithoutSqlState() {
        assertThat(ErrorMapping.map(new CannotCreateTransactionException("x",
                new SQLTransientConnectionException("pool timeout")))).isInstanceOf(StorageException.Unavailable.class);
        assertThat(ErrorMapping.map(new DataAccessResourceFailureException("x")))
                .isInstanceOf(StorageException.Unavailable.class);
        assertThat(ErrorMapping.map(new TransactionTimedOutException("x")))
                .isInstanceOf(StorageException.Timeout.class);
        assertThat(ErrorMapping.map(new IllegalStateException("x"))).isInstanceOf(StorageException.Failed.class);
    }
}
