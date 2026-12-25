package uz.classguard.platform.api;

/**
 * Whether the storage state of FR-AUD-004/6, /11, /12 holds (levels S or Z). In this state sign-in gets 503, and
 * among administrative changes only disabling a user (later also revoking a device) is still performed; every other
 * change is refused with 503 and not performed. Provided by the module that owns the state; others only ask.
 */
public interface AuditStorageState {

    /** True while the storage state holds; may refresh its check of the audit parts. Never throws. */
    boolean active();

    /**
     * Refuses an ordinary change in the storage state.
     *
     * @throws StorageException.StorageFull (503 with a waiting time) while the state holds
     */
    default void refuseOrdinaryChange() {
        if (active()) {
            throw new StorageException.StorageFull(null);
        }
    }
}
