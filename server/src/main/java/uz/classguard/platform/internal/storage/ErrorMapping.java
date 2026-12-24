package uz.classguard.platform.internal.storage;

import java.sql.SQLException;
import java.sql.SQLTransientConnectionException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.TransactionTimedOutException;
import uz.classguard.platform.api.StorageException;

/** Maps a failure of the database or the pool to the kinds of {@link StorageException} (§B8.2, §B21). */
final class ErrorMapping {

    private ErrorMapping() {
    }

    static StorageException map(Throwable failure) {
        if (failure instanceof StorageException storage) {
            return storage;
        }
        String state = sqlState(failure);
        if (state != null) {
            StorageException mapped = byState(state);
            if (mapped != null) {
                return mapped;
            }
        }
        if (contains(failure, TransactionTimedOutException.class)) {
            return new StorageException.Timeout(state);
        }
        if (contains(failure, SQLTransientConnectionException.class)
                || contains(failure, CannotCreateTransactionException.class)
                || contains(failure, DataAccessResourceFailureException.class)) {
            return new StorageException.Unavailable(state);
        }
        return new StorageException.Failed(state);
    }

    private static StorageException byState(String state) {
        if (state.startsWith("08") || state.equals("57P01") || state.equals("57P02") || state.equals("57P03")
                || state.equals("53300")) {
            return new StorageException.Unavailable(state);
        }
        switch (state) {
            case "57014", "55P03", "25P03", "25P04":
                return new StorageException.Timeout(state);
            case "40P01", "40001", "23505":
                return new StorageException.Conflict(state);
            case "42501":
                return new StorageException.NotPermitted(state);
            case "53100":
                return new StorageException.StorageFull(state);
            default:
                return null;
        }
    }

    /** The first SQLSTATE in the chain of causes. */
    static String sqlState(Throwable failure) {
        for (Throwable t = failure; t != null; t = t.getCause()) {
            if (t instanceof SQLException sql && sql.getSQLState() != null) {
                return sql.getSQLState();
            }
        }
        return null;
    }

    private static boolean contains(Throwable failure, Class<? extends Throwable> type) {
        for (Throwable t = failure; t != null; t = t.getCause()) {
            if (type.isInstance(t)) {
                return true;
            }
        }
        return false;
    }
}
