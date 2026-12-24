package uz.classguard.platform.api;

/**
 * Failure of a storage call (P3-12). The message names the kind and the SQLSTATE only, never SQL text,
 * values or server details. The web layer maps {@link Unavailable} and {@link Timeout} to 503.
 */
public abstract sealed class StorageException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final String sqlState;

    private StorageException(String kind, String sqlState) {
        super(kind + (sqlState == null ? "" : " (SQLSTATE " + sqlState + ")"));
        this.sqlState = sqlState;
    }

    /** SQLSTATE of the database, or {@code null} when the failure did not come from the database. */
    public String sqlState() {
        return sqlState;
    }

    /** The database cannot be reached, or no connection was free in time. */
    public static final class Unavailable extends StorageException {
        private static final long serialVersionUID = 1L;

        public Unavailable(String sqlState) {
            super("database unavailable", sqlState);
        }
    }

    /** A time limit was reached: statement, lock, idle transaction, or transaction. */
    public static final class Timeout extends StorageException {
        private static final long serialVersionUID = 1L;

        public Timeout(String sqlState) {
            super("database time limit reached", sqlState);
        }
    }

    /** Deadlock, serialization failure or unique violation; the module decides. */
    public static final class Conflict extends StorageException {
        private static final long serialVersionUID = 1L;

        public Conflict(String sqlState) {
            super("database conflict", sqlState);
        }
    }

    /** The database refused the right (42501). Must never happen in correct code. */
    public static final class NotPermitted extends StorageException {
        private static final long serialVersionUID = 1L;

        public NotPermitted(String sqlState) {
            super("database refused the operation", sqlState);
        }
    }

    /** The disk of the database is full (53100). */
    public static final class StorageFull extends StorageException {
        private static final long serialVersionUID = 1L;

        public StorageFull(String sqlState) {
            super("database storage full", sqlState);
        }
    }

    /** Any other failure. */
    public static final class Failed extends StorageException {
        private static final long serialVersionUID = 1L;

        public Failed(String sqlState) {
            super("database operation failed", sqlState);
        }
    }
}
