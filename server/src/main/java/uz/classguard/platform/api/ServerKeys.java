package uz.classguard.platform.api;

/**
 * Keys of the server that are kept outside the database, read once at the start from secret files (D-105). A module
 * gets a copy; the server never logs or shows a key.
 */
public interface ServerKeys {

    /** Key of the protected hash of failed sign-ins (DATABASE_ARCHITECTURE §4, D-61); at least 32 bytes. */
    byte[] signInFailureKey();
}
