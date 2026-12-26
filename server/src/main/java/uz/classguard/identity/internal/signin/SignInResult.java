package uz.classguard.identity.internal.signin;

import java.util.UUID;
import uz.classguard.platform.api.OrganizationId;

/** Outcome of the password step: a session, the one neutral 401, or the one 503 (FR-IAM-001/2, /5, /6, /7, /8). */
public sealed interface SignInResult {

    /** A session; {@code organization} is {@code null} for a Platform Operator. Only in the insecure-test build. */
    record SignedIn(OrganizationId organization, UUID user, UUID session, SessionToken token,
            KnownBrowsers.Registered browser) implements SignInResult {
    }

    /**
     * Correct password; the second factor must follow (normal program, D-181). No session exists. {@code step} is
     * {@code register_factor} or {@code verify_factor}; {@code challenge} is the value of the pending step for the
     * browser's cookie ({@code null} only inside T2, before the step is stored).
     */
    record FactorNeeded(String step, SessionToken challenge) implements SignInResult {

        public static final String REGISTER = "register_factor";
        public static final String VERIFY = "verify_factor";

        public FactorNeeded {
            if (!REGISTER.equals(step) && !VERIFY.equals(step)) {
                throw new IllegalArgumentException("unknown step");
            }
        }

        @Override
        public String toString() {
            return "FactorNeeded[" + step + "]";
        }
    }

    /**
     * D-192: the password of an active account was correct, but its organization is suspended. Only this case gets an
     * own answer (403 {@code organization_suspended}), never a wrong password or an unknown account; no session.
     */
    record OrganizationSuspended() implements SignInResult {
    }

    /** The same 401 for every reason; carries no reason on purpose. */
    record Refused() implements SignInResult {
    }

    /** The same 503 for overload, storage state and every storage failure; carries no reason on purpose. */
    record Unavailable() implements SignInResult {
    }
}
