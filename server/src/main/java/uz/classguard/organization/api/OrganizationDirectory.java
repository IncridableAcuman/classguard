package uz.classguard.organization.api;

import java.util.Optional;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.StorageSession;

/** Reading of the organization of a storage context (SRS §6, {@code GET /api/v1/me}). */
public interface OrganizationDirectory {

    /** Identity, name, sign-in name and state of an organization. */
    record OrganizationSummary(OrganizationId id, String name, String signInName, boolean active) {
    }

    /**
     * The organization of the session's context, inside the caller's transaction.
     *
     * @return empty if it does not exist
     * @throws IllegalStateException in the platform context
     */
    Optional<OrganizationSummary> current(StorageSession session);
}
