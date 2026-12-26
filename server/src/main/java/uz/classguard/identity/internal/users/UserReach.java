package uz.classguard.identity.internal.users;

import java.util.Set;
import java.util.UUID;
import uz.classguard.identity.internal.session.UserGrants;
import uz.classguard.identity.internal.session.UserGrants.Grant;
import uz.classguard.platform.api.AccessScope;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.StorageSession;

/**
 * Delegated administration (map section 2.12, D-187): which users a holder of {@code user.manage} may manage, and
 * which role and scope it may give. An actor manages a user, and may give a grant, only when
 * <ul>
 * <li>the user's (or the grant's) permissions are a subset of the actor's own: no one gives more than they hold, and
 * only an owner manages an owner;</li>
 * <li>the user's scope lies within the actor's: an organization-wide actor reaches everyone; a limited actor only
 * limited users whose named branches are among the actor's named branches and whose named rooms the actor reaches,
 * and never a limited user without any branch or room (that user is left to organization-wide administrators).</li>
 * </ul>
 * Everything is read in the caller's transaction in the organization's context.
 */
public final class UserReach {

    private UserReach() {
    }

    /**
     * Whether the actor may manage the user (change, disable, reset, end sessions). An unknown user gives
     * {@code false}; callers answer 404, as for a foreign identifier.
     */
    public static boolean manageable(StorageSession s, ConsolePrincipal actor, UUID target) {
        if (actor == null || actor.organization() == null || !actor.permissions().contains("user.manage")) {
            return false;
        }
        String actorRole = actorRole(s, actor);
        return UserGrants.read(s, target).map(g -> covers(actor, actorRole, g)).orElse(false);
    }

    /** The actor's stored role code, read in the transaction ({@code ""} when the account is gone). */
    static String actorRole(StorageSession s, ConsolePrincipal actor) {
        return s.queryOne("SELECT role FROM app.user_account WHERE id = ?", actor.actor())
                .map(r -> r.getString("role")).orElse("");
    }

    /** Whether the actor covers a stored grant. */
    static boolean covers(ConsolePrincipal actor, String actorRole, Grant grant) {
        return grantable(actor, actorRole, grant.role(), grant.permissions(), grant.organizationWide(),
                grant.branches(), grant.rooms());
    }

    /**
     * Whether the actor may give this role and scope.
     *
     * @param actorRole the actor's stored role code
     * @param role stored role code
     * @param permissions the role's effective permissions
     */
    static boolean grantable(ConsolePrincipal actor, String actorRole, String role, Set<String> permissions,
            boolean organizationWide, Set<UUID> branches, Set<UUID> rooms) {
        if (!actor.permissions().containsAll(permissions)) {
            return false;
        }
        if ("owner".equals(role) && !"owner".equals(actorRole)) {
            return false;
        }
        return within(actor.scope(), organizationWide, branches, rooms);
    }

    /** Whether a scope lies within the actor's reach. */
    static boolean within(AccessScope actor, boolean organizationWide, Set<UUID> branches, Set<UUID> rooms) {
        if (actor.organizationWide()) {
            return true;
        }
        if (organizationWide || (branches.isEmpty() && rooms.isEmpty())) {
            return false;
        }
        return actor.branches().containsAll(branches) && actor.rooms().containsAll(rooms);
    }
}
