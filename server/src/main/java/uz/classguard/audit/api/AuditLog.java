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
}
