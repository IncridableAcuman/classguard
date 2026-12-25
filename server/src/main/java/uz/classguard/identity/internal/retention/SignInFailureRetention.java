package uz.classguard.identity.internal.retention;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.TreeMap;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.Storage;

/**
 * Deletion of failed sign-ins (SRS §7.1 SignInFailure, DATABASE_ARCHITECTURE §4, D-41, D-53): after 24 hours a row is
 * no longer used by any limit (the longest window is 1 hour, a waiting time 15 minutes), and the daily run of the
 * retention program deletes it, in normal operation at most 48 hours after the failure. Runs only with the retention
 * account, in the platform context; never in the server.
 * <p>
 * Rows are deleted in batches of {@link #BATCH}, each in its own transaction, so a large table after an attack never
 * holds one long transaction. The run ends with one platform audit record with the number of deleted rows and the
 * time limit; if that record cannot be stored, the run fails (the deleted rows stay deleted: they held no evidence,
 * only protected hashes).
 */
public final class SignInFailureRetention {

    /** D-41: rows older than this are deleted. */
    public static final Duration KEEP = Duration.ofHours(24);
    static final int BATCH = 10_000;

    private final Storage storage;
    private final AuditLog audit;
    private final Clock clock;

    public SignInFailureRetention(Storage storage, AuditLog audit, Clock clock) {
        this.storage = storage;
        this.audit = audit;
        this.clock = clock;
    }

    /** Deletes every failed sign-in older than {@link #KEEP} and records the run; returns the number deleted. */
    public long run() {
        Instant before = clock.instant().truncatedTo(ChronoUnit.MICROS).minus(KEEP);
        long deleted = 0;
        int batch;
        do {
            batch = storage.inPlatform(Access.READ_WRITE, s -> s.update("DELETE FROM app.sign_in_failure WHERE id IN"
                    + " (SELECT id FROM app.sign_in_failure WHERE occurred_at < ? LIMIT ?)", before, BATCH));
            deleted += batch;
        } while (batch == BATCH);
        TreeMap<String, String> details = new TreeMap<>();
        details.put("deleted", Long.toString(deleted));
        details.put("before", before.toString());
        storage.inPlatform(Access.READ_WRITE, s -> audit.recordInPlatform(s, new AuditRecord(null, ActorKind.SYSTEM,
                null, null, null, "retention.sign_in_failures_deleted", AuditResult.SUCCESS, null, null, null,
                details)));
        return deleted;
    }
}
