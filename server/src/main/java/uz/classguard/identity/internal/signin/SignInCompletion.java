package uz.classguard.identity.internal.signin;

import uz.classguard.platform.api.StorageSession;

/**
 * What follows a correct password, inside T2 (D-132) in the context of the account's organization; afterwards the
 * service changes to the platform context, closes the attempt row and stores the pending second step. The normal
 * program has only {@link SecondFactorRequired}: a session opens only in {@link SecondFactorStep} after a correct
 * second factor (SECURITY_ARCHITECTURE §2.2, D-44, AT-004). The password-only completion exists only in the separate
 * test build.
 */
public interface SignInCompletion {

    SignInResult complete(StorageSession session, PasswordAccepted accepted);

    /**
     * The account whose password was correct, and the attempt. {@code organization} is {@code null} for a Platform
     * Operator; then the work runs in the platform context and {@code user} is the operator. The canonical names are
     * for a new known browser; {@code knownBrowser} is the valid known browser of this request, or {@code null}.
     */
    record PasswordAccepted(uz.classguard.platform.api.OrganizationId organization, java.util.UUID user,
            SignInService.Attempt attempt, String canonicalSignInName, String canonicalEmail,
            KnownBrowsers.Known knownBrowser) {
    }

    /**
     * The normal program (D-181): no session, no cookie, no record of success after the password; the next step is the
     * registration of a second factor when the account has no confirmed one, otherwise its check. The pending step is
     * stored by the password step; a refused or incomplete sign-in ends nothing (FR-IAM-004/4).
     */
    final class SecondFactorRequired implements SignInCompletion {

        private final SecondFactors factors;

        public SecondFactorRequired(SecondFactors factors) {
            this.factors = java.util.Objects.requireNonNull(factors, "factors");
        }

        @Override
        public SignInResult complete(StorageSession session, PasswordAccepted accepted) {
            boolean registered = factors.confirmed(session,
                    new SecondFactors.Account(accepted.organization(), accepted.user()));
            return new SignInResult.FactorNeeded(registered ? SignInResult.FactorNeeded.VERIFY
                    : SignInResult.FactorNeeded.REGISTER, null);
        }
    }
}
