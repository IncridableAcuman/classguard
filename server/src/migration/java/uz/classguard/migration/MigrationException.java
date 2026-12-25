package uz.classguard.migration;

/** Ends the migration program with an exit code. The message names keys and reasons, never a secret. */
final class MigrationException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /** The settings are refused; nothing was connected. */
    static final int CONFIGURATION = 2;
    /** The database refused the account, a change file failed, or the result is not the expected structure. */
    static final int DATABASE = 3;

    private final int exitCode;

    MigrationException(int exitCode, String message) {
        super(message, null, false, false);
        this.exitCode = exitCode;
    }

    MigrationException(int exitCode, String message, Throwable cause) {
        super(message, cause, false, false);
        this.exitCode = exitCode;
    }

    int exitCode() {
        return exitCode;
    }
}
