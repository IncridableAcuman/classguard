package uz.classguard.audit.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.StorageSession;

/**
 * The activity of one user (map 4.10, D-242): the audit records of the organization whose actor is that user, newest
 * first by chain position, without their details. The caller decides who may read it (whoever may manage the user,
 * D-187) and checks that in the same transaction before calling; this reader records the reading like any audit
 * reading (at most once per reader and UTC clock hour, FR-AUD-003 criterion 4) in that transaction, before the records
 * are read.
 */
public interface UserActivity {

    /** The largest page. */
    int MAX_PAGE = 50;

    /** One record as the audit list shows it (SRS §6.3), without the details. */
    record Entry(UUID id, long position, Instant time, String actorKind, UUID actorId, String actorName,
            String action, String targetKind, UUID targetId, String targetName, String result, String address,
            String chainValue) {
    }

    /** {@code nextCursor} is the chain position to continue below, or {@code null} on the last page. */
    record Page(List<Entry> items, Long nextCursor) {
    }

    /**
     * @param s the caller's transaction in the reader's organization, writable
     * @param reader the signed-in reader, already allowed to see the user
     * @param user the actor whose records are read
     * @param before the cursor (a chain position, at least 1), or {@code null} for the first page
     * @param limit 1 to {@value #MAX_PAGE}
     */
    Page of(StorageSession s, ConsolePrincipal reader, UUID user, Long before, int limit, String requestId,
            String networkAddress);
}
