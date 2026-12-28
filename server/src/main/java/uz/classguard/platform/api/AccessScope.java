package uz.classguard.platform.api;

import java.util.Set;
import java.util.UUID;

/**
 * The part of an organization a signed-in user reaches (map section 2, D-185, D-186). The whole organization, or only
 * named branches and rooms: {@code branches} are the branches named in the user's scope, {@code rooms} every room the
 * user reaches, directly named or in a named branch (inheritance, also rooms made later). A limited scope without rows
 * reaches nothing; a deletion never widens a scope.
 *
 * @param organizationWide whether the user reaches the whole organization
 * @param branches branches named in the scope (empty when organization-wide)
 * @param rooms rooms reached, named or inherited (empty when organization-wide)
 */
public record AccessScope(boolean organizationWide, Set<UUID> branches, Set<UUID> rooms) {

    /** The whole organization (owners, Platform Operators' context, users without a limit). */
    public static final AccessScope ORGANIZATION = new AccessScope(true, Set.of(), Set.of());

    public AccessScope {
        branches = Set.copyOf(branches);
        rooms = Set.copyOf(rooms);
        if (organizationWide && (!branches.isEmpty() || !rooms.isEmpty())) {
            throw new IllegalArgumentException("access scope: organization-wide scope names no branch or room");
        }
    }

    public static AccessScope limited(Set<UUID> branches, Set<UUID> rooms) {
        return new AccessScope(false, branches, rooms);
    }

    /** Whether the room is reached; "no room" ({@code null}, e.g. a computer in no room) only organization-wide. */
    public boolean reachesRoom(UUID room) {
        return organizationWide || (room != null && rooms.contains(room));
    }

    /** Whether the whole branch is reached (named, or organization-wide); {@code null} only organization-wide. */
    public boolean reachesBranch(UUID branch) {
        return organizationWide || (branch != null && branches.contains(branch));
    }
}
