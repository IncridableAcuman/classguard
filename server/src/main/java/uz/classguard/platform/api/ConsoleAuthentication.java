package uz.classguard.platform.api;

import java.time.Instant;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Session check of console requests (SECURITY_ARCHITECTURE §2, FR-IAM-004, FR-IAM-007). The web part of platform reads
 * the session cookie and asks this check, which a business module provides; platform holds no rule about accounts.
 * Sign-in routes and {@code /health} never use a session cookie as proof.
 */
public interface ConsoleAuthentication {

    /** Name of the cookie with the session value of a user. */
    String USER_COOKIE = "__Host-cg_user";

    /** Name of the cookie with the session value of a Platform Operator. */
    String OPERATOR_COOKIE = "__Host-cg_operator";

    /**
     * Checks the session value of a user's cookie and, for an open session, records the activity.
     *
     * @return the signed-in user, or empty for an unknown, malformed, ended or expired value; the time limits of
     *         FR-IAM-004/2 hold without storage
     * @throws StorageException when the open session cannot be read or its activity cannot be stored
     */
    java.util.Optional<ConsolePrincipal> authenticateUser(String value);

    /** Ends the session of the value, if it is open (rule for two session cookies). Never throws. */
    void endUser(String value, String reason);

    /** As {@link #authenticateUser(String)}, for the cookie of a Platform Operator. */
    java.util.Optional<ConsolePrincipal> authenticateOperator(String value);

    /** As {@link #endUser(String, String)}, for the cookie of a Platform Operator. Never throws. */
    void endOperator(String value, String reason);

    /**
     * Who is signed in.
     *
     * @param organization the organization of a user; {@code null} for a Platform Operator
     * @param actorName the name of the account, for audit records (SRS §7.5: actor by identity and name)
     * @param permissions codes of SRS §5
     * @param endsAt the end of the session if no further activity follows
     * @param verifiedAt the last verification of this session (FR-IAM-005), or {@code null}
     * @param scope the part of the organization the user reaches (D-185, D-186); whole for an operator
     * @param passwordChangeRequired the user still signs in with a one-time password from the administrator (PO
     *        decision 2026-12-26); the session then reaches only the own account, the first password change and the
     *        sign-out
     */
    record ConsolePrincipal(OrganizationId organization, UUID actor, String actorName, UUID session,
            Set<String> permissions, Instant endsAt, Instant verifiedAt, AccessScope scope,
            boolean passwordChangeRequired) {

        public ConsolePrincipal {
            Objects.requireNonNull(actor, "actor");
            Objects.requireNonNull(actorName, "actorName");
            Objects.requireNonNull(session, "session");
            Objects.requireNonNull(endsAt, "endsAt");
            Objects.requireNonNull(scope, "scope");
            permissions = Set.copyOf(permissions);
        }

        /**
         * The organization of a signed-in user who holds the permission. The routes check the permission before a
         * service runs, so anything else here is a programming error: {@code IllegalStateException}, never a refusal
         * a client could see.
         */
        public static OrganizationId organizationWith(ConsolePrincipal p, String permission) {
            if (p == null || p.organization() == null || !p.permissions().contains(permission)) {
                throw new IllegalStateException("not a user with " + permission);
            }
            return p.organization();
        }

        /** A principal with an own password. */
        public ConsolePrincipal(OrganizationId organization, UUID actor, String actorName, UUID session,
                Set<String> permissions, Instant endsAt, Instant verifiedAt, AccessScope scope) {
            this(organization, actor, actorName, session, permissions, endsAt, verifiedAt, scope, false);
        }

        /** A principal that reaches the whole organization. */
        public ConsolePrincipal(OrganizationId organization, UUID actor, String actorName, UUID session,
                Set<String> permissions, Instant endsAt, Instant verifiedAt) {
            this(organization, actor, actorName, session, permissions, endsAt, verifiedAt, AccessScope.ORGANIZATION);
        }
    }
}
