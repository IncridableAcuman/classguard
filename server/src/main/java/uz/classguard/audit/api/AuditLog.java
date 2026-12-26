package uz.classguard.audit.api;

import uz.classguard.platform.api.StorageSession;

/**
 * Append-only audit log with one chain per organization and one platform chain (FR-AUD-001, FR-AUD-002). Every
 * method works inside the caller's storage transaction, so a record and the action it proves are stored together
 * or not at all ("if the record cannot be stored, the action is not performed"). Each record is linked to the one
 * before by its chain value; the chain state is locked, so positions have no gap and no repetition.
 */
public interface AuditLog {

    /**
     * Starts the chain of a new organization (creation, SRS §7.5). Must run in the context of that organization.
     *
     * @throws IllegalStateException outside an organization context, or if the chain exists already
     */
    void startOrganizationChain(StorageSession session);

    /**
     * Appends one record to the chain of the organization of the session.
     *
     * @return the stored record
     * @throws IllegalStateException outside an organization context or without a started chain
     */
    StoredAuditRecord recordInOrganization(StorageSession session, AuditRecord record);

    /**
     * Appends one record to the platform chain.
     *
     * @return the stored record
     * @throws IllegalStateException outside the platform context
     */
    StoredAuditRecord recordInPlatform(StorageSession session, AuditRecord record);

    /**
     * FR-AUD-004/1: stores a single failure record only while the log of the session's context has fewer than
     * {@code perHour} records of the same family in the present UTC hour and fewer than {@code perDay} in the present
     * UTC day. Two families have their own count: failed sign-ins (actions starting with {@code signin.}, except
     * success) and refused enrollments ({@code enrollment.refused}, D-160). The chain is locked first, so the limit also
     * holds for parallel requests (criterion 7).
     *
     * @throws IllegalArgumentException for an action of neither family
     *
     * @return the stored record, or empty when the limit is reached (the caller then counts the event)
     */
    java.util.Optional<StoredAuditRecord> recordFailureWithinLimit(StorageSession session, AuditRecord record,
            int perHour, int perDay);

    /**
     * FR-AUD-004/2, /3: counts one event in the 15-minute UTC window of the session's log. The first event of a
     * window stores its mark. A counter that reaches its highest value stays there and marks the window
     * {@code overflow}. {@code existingAccount} (or {@code null}) is counted once per window.
     */
    void count(StorageSession session, CountedKind kind, java.util.UUID existingAccount);
}
