package uz.classguard.platform.internal.storage;

/** The server refuses to start because the database cannot be used. The message names no secret. */
public final class DatabaseStartupException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    DatabaseStartupException(String message, Throwable cause) {
        super(message, cause);
    }
}
