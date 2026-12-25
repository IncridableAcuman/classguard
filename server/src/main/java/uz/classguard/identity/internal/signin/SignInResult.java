package uz.classguard.identity.internal.signin;

import java.util.UUID;
import uz.classguard.platform.api.OrganizationId;

/** Outcome of the password step: a session, the one neutral 401, or the one 503 (FR-IAM-001/2, /5, /6, /7, /8). */
public sealed interface SignInResult {

    /** A session; {@code organization} is {@code null} for a Platform Operator. Only in the insecure-test build. */
    record SignedIn(OrganizationId organization, UUID user, UUID session, SessionToken token,
            KnownBrowsers.Registered browser) implements SignInResult {
    }

    /** Correct password; the second factor must follow (normal program). No session exists. */
    record FactorNeeded() implements SignInResult {
    }

    /** The same 401 for every reason; carries no reason on purpose. */
    record Refused() implements SignInResult {
    }

    /** The same 503 for overload, storage state and every storage failure; carries no reason on purpose. */
    record Unavailable() implements SignInResult {
    }
}
