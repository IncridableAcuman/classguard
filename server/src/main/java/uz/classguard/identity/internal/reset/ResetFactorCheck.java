package uz.classguard.identity.internal.reset;

import java.util.UUID;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.StorageSession;

/**
 * The second-factor code that completes a reset (SRS §6.2 {@code factorCode}; a reset does not remove the second
 * factor, FR-IAM-009/3). Runs inside the completion transaction, so that a real check can mark a code as used.
 * <p>
 * The kind of factor is not decided (B-8: ADR-011 {@code PROPOSED}, SRS §6.1 step {@code OPEN}). The normal program
 * therefore has only {@link FactorNotAvailable}: no reset can be completed without a factor, exactly as no sign-in
 * opens a session without one (FR-IAM-002/4, D-44). Only the separate insecure-test build replaces it.
 */
public interface ResetFactorCheck {

    enum Outcome { VERIFIED, REFUSED, NOT_AVAILABLE }

    Outcome check(StorageSession session, OrganizationId organization, UUID user, String code);

    /** The normal program until B-8 is decided: the factor step cannot be made, nothing changes. */
    final class FactorNotAvailable implements ResetFactorCheck {
        @Override
        public Outcome check(StorageSession session, OrganizationId organization, UUID user, String code) {
            return Outcome.NOT_AVAILABLE;
        }
    }
}
