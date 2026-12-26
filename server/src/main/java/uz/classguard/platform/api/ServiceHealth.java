package uz.classguard.platform.api;

import java.util.Map;

/** The parts of the service the operations view shows (FR-ADM-004): the database and the backup. */
public interface ServiceHealth {

    /** The last check of the database (a short query); never throws. */
    boolean databaseHealthy();

    /** The structure version the server runs with. */
    int structureVersion();

    /**
     * The backup state as the backup page shows it (D-216): {@code configured}, steps with their times, and
     * {@code warnings}; {@code wal_stale} means the log archive is behind.
     */
    Map<String, Object> backup();
}
