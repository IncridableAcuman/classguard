package uz.classguard.identity.internal.signin;

import uz.classguard.platform.api.StorageSession;

/**
 * What follows a correct password, inside T2 (D-132) in the context of the account's organization; afterwards the
 * service changes to the platform context and closes the attempt row. The normal program has only
 * {@link SecondFactorRequired}: it contains no code that opens a session without the second factor
 * (SECURITY_ARCHITECTURE §2.2, D-44, AT-004). The password-only completion exists only in the separate test build.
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
     * The normal program until the second factor is built (FR-IAM-002, `OPEN` step): no session, no cookie, no record
     * of success; the route answers with the next step. A refused or incomplete sign-in ends nothing (FR-IAM-004/4).
     */
    final class SecondFactorRequired implements SignInCompletion {
        @Override
        public SignInResult complete(StorageSession session, PasswordAccepted accepted) {
            return new SignInResult.FactorNeeded();
        }
    }
}
