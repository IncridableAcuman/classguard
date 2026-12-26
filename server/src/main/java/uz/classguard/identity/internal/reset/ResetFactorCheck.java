package uz.classguard.identity.internal.reset;

import java.util.UUID;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.StorageSession;

/**
 * The second-factor code that completes a reset (SRS §6.2 {@code factorCode}; a reset does not remove the second
 * factor, FR-IAM-009/3). Runs inside the completion transaction, so that a real check can mark a code as used.
 * <p>
 * The normal program uses {@link SecondFactorResetCheck} (D-181): a confirmed TOTP factor must give a correct code.
 * {@link FactorNotAvailable} remains for tests of the refusal; only the insecure-test build skips the check.
 */
public interface ResetFactorCheck {

    enum Outcome { VERIFIED, REFUSED, NOT_AVAILABLE }

    Outcome check(StorageSession session, OrganizationId organization, UUID user, String code);

    /** A check that can never be made: nothing changes (used in tests of the refusal). */
    final class FactorNotAvailable implements ResetFactorCheck {
        @Override
        public Outcome check(StorageSession session, OrganizationId organization, UUID user, String code) {
            return Outcome.NOT_AVAILABLE;
        }
    }
}
