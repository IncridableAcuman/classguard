package uz.classguard.organization.api;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.StorageSession;

/**
 * Invitation links of an organization (FR-ORG-002). The organization module owns the invitation table; the identity
 * module creates the account when a link is accepted. Every method except {@link #find} works inside the caller's
 * transaction in the context of one organization, so the invitation and the account change together or not at all.
 * Links are 256 random bits, stored only as SHA-256 hash, valid once and for 72 hours.
 */
public interface Invitations {

    /** A new open invitation; the token is shown once to the owner. */
    record Issued(UUID id, InvitationToken token, Instant expiresAt) {
    }

    /** The invitation of a link: organization and identity, found before any organization context exists. */
    record Found(OrganizationId organization, UUID id) {
    }

    /**
     * Role and scope an invitation gives (D-185, D-186): a built-in role, or {@link Role#CUSTOM} with the custom role;
     * the whole organization, or the named branches and rooms. An owner always gets the whole organization.
     */
    record Grant(Role role, UUID customRoleId, boolean organizationWide, Set<UUID> branches, Set<UUID> rooms) {

        public Grant {
            Objects.requireNonNull(role, "role");
            branches = Set.copyOf(branches);
            rooms = Set.copyOf(rooms);
            if ((role == Role.CUSTOM) != (customRoleId != null)) {
                throw new IllegalArgumentException("grant: a custom role, and only it, names its role");
            }
            if (organizationWide && (!branches.isEmpty() || !rooms.isEmpty())) {
                throw new IllegalArgumentException("grant: the whole organization names no branch or room");
            }
            if (role == Role.OWNER && !organizationWide) {
                throw new IllegalArgumentException("grant: an owner has the whole organization");
            }
        }

        /** A built-in role for the whole organization. */
        public static Grant of(Role role) {
            return new Grant(role, null, true, Set.of(), Set.of());
        }
    }

    /** What an accepted invitation gives to the new account. */
    record Claimed(UUID id, EmailAddress email, Grant grant) {

        public Claimed(UUID id, EmailAddress email, Role role) {
            this(id, email, Grant.of(role));
        }

        public Role role() {
            return grant.role();
        }
    }

    /** Outcome of a cancellation. */
    enum Cancellation {
        CANCELLED, NOT_FOUND, NOT_OPEN
    }

    /** Creates an open invitation for the address and role in the session's organization. */
    default Issued issue(StorageSession session, EmailAddress email, Role role, Instant now) {
        return issue(session, email, Grant.of(role), now);
    }

    /** Creates an open invitation for the address, role and scope in the session's organization. */
    Issued issue(StorageSession session, EmailAddress email, Grant grant, Instant now);

    /** Cancels an open invitation of the session's organization (a foreign identifier is not found). */
    Cancellation cancel(StorageSession session, UUID id);

    /** The grant of an invitation of the session's organization, or empty for an unknown identifier. */
    Optional<Grant> grant(StorageSession session, UUID id);

    /**
     * Finds the invitation of a link by the hash of its token, in the platform context (early lookup, way 3 of
     * DATABASE_ARCHITECTURE §3). Returns it only while it is open and not expired at {@code now}.
     */
    Optional<Found> find(StorageSession platformSession, String token, Instant now);

    /**
     * Locks the invitation, checks again that it is open and not expired, and marks it accepted.
     *
     * @return empty if it is no longer open or has expired (a refused link changes nothing)
     */
    Optional<Claimed> claim(StorageSession session, UUID id, Instant now);
}
