package uz.classguard.device.api;

import java.util.Optional;
import java.util.UUID;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.StorageSession;

/**
 * Who an agent is, from the device key of its TLS connection (ADR-009, D-156 conditions 5 and 6, D-157), for agent
 * routes outside the device module (classroom track C-4: the rules route). The same checks as the heartbeat: the key's
 * fingerprint is looked up once across organizations ({@code lookup.device_credential}); then, inside the organization,
 * the organization must be active, the device {@code pending} or {@code active} under a row lock, and its credential
 * with this fingerprint not ended and younger than {@link DeviceRegistration#CREDENTIAL_LIFETIME} by database time.
 */
public interface AgentIdentity {

    /** What the key claims: the organization and device of its credential, and the fingerprint. */
    record Claim(OrganizationId organization, UUID device, String fingerprint) {
    }

    sealed interface Check {
        /** {@code suspectedCopy}: FR-DEV-003, the device gets no new rules and no tasks. */
        record Valid(UUID device, String name, String state, boolean suspectedCopy) implements Check {
        }

        /** 401 {@code credential_refused}. */
        record Refused() implements Check {
        }

        /** 403 {@code organization_suspended}. */
        record Suspended() implements Check {
        }
    }

    /**
     * The claim of the connection's client certificates (servlet attribute {@code DeviceKeys.CERTIFICATE_ATTRIBUTE}), or
     * empty when there is no device key or no credential with its fingerprint. Runs its own platform lookup.
     */
    Optional<Claim> claim(Object connectionCertificates);

    /**
     * Checks the claim inside the caller's transaction in the claim's organization.
     *
     * @param forUpdate lock the device row FOR UPDATE (a route that changes the device) instead of FOR SHARE
     */
    Check check(StorageSession session, Claim claim, boolean forUpdate);
}
