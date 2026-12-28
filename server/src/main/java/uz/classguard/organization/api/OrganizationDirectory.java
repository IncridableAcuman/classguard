package uz.classguard.organization.api;

import java.util.Optional;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.StorageSession;

/** Reading of the organization of a storage context (SRS §6, {@code GET /api/v1/me}). */
public interface OrganizationDirectory {

    /** Identity, name, sign-in name, state and kind (an {@link OrganizationKind} code, D-288) of an organization. */
    record OrganizationSummary(OrganizationId id, String name, String signInName, boolean active, String kind) {
    }

    /**
     * The organization of the session's context, inside the caller's transaction.
     *
     * @return empty if it does not exist
     * @throws IllegalStateException in the platform context
     */
    Optional<OrganizationSummary> current(StorageSession session);

    /**
     * The recovery contact of an organization (FR-IAM-006, D-247): {@code usableFrom} is null when it was recorded at
     * creation, else 7 days after an owner last changed it; a recovery uses it only from then on.
     */
    record RecoveryContact(String contact, java.time.Instant usableFrom) {
        @Override
        public String toString() {
            return "RecoveryContact[values hidden]";
        }
    }

    /** The recovery contact of the session's organization, if one is recorded; inside the caller's transaction. */
    Optional<RecoveryContact> recoveryContact(StorageSession session);
}
