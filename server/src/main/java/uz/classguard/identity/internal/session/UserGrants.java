package uz.classguard.identity.internal.session;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import uz.classguard.platform.api.AccessScope;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.StorageSession;

/**
 * What a user of an organization is granted (map section 2, D-185 to D-188): role, permissions and scope. Read inside
 * the caller's transaction in the organization's context, so a change of role, custom role or scope applies to the
 * next request.
 */
public final class UserGrants {

    /**
     * @param role stored role code
     * @param customRoleId the custom role, or {@code null}
     * @param customRoleName its name, or {@code null}
     * @param permissions effective permission codes
     * @param organizationWide whether the scope is the whole organization
     * @param branches branches named in the scope
     * @param rooms rooms named in the scope (not the inherited ones)
     */
    public record Grant(String role, UUID customRoleId, String customRoleName, Set<String> permissions,
            boolean organizationWide, Set<UUID> branches, Set<UUID> rooms) {

        public Grant {
            permissions = Set.copyOf(permissions);
            branches = Set.copyOf(branches);
            rooms = Set.copyOf(rooms);
        }
    }

    /** The columns {@link #fromRow} needs, for {@code app.user_account u} joined with {@code app.custom_role c}. */
    public static final String COLUMNS = "u.role, u.custom_role_id, u.scope, c.name AS custom_role_name,"
            + " array_to_string(c.permissions, ',') AS custom_permissions";

    /** The join {@link #COLUMNS} needs. */
    public static final String JOIN = " FROM app.user_account u LEFT JOIN app.custom_role c"
            + " ON c.organization_id = u.organization_id AND c.id = u.custom_role_id";

    private UserGrants() {
    }

    /** The grant of one user, or empty when the user does not exist in the organization. */
    public static Optional<Grant> read(StorageSession s, UUID user) {
        return s.queryOne("SELECT " + COLUMNS + JOIN + " WHERE u.id = ?", user).map(r -> fromRow(s, user, r));
    }

    /** The grant of a row with {@link #COLUMNS}; reads the scope rows of a limited user. */
    public static Grant fromRow(StorageSession s, UUID user, Row r) {
        String role = r.getString("role");
        boolean whole = !"limited".equals(r.getString("scope"));
        Set<UUID> branches = new HashSet<>();
        Set<UUID> rooms = new HashSet<>();
        if (!whole) {
            List<Row> rows = s.query("SELECT branch_id, room_id FROM app.user_scope WHERE user_id = ?", user);
            for (Row x : rows) {
                if (x.getUuid("branch_id") != null) {
                    branches.add(x.getUuid("branch_id"));
                } else {
                    rooms.add(x.getUuid("room_id"));
                }
            }
        }
        return new Grant(role, r.getUuid("custom_role_id"), r.getString("custom_role_name"),
                Permissions.of(role, r.getString("custom_permissions")), whole, branches, rooms);
    }

    /** The reach of a grant: named branches and every room reached, named or inherited from a branch. */
    public static AccessScope reach(StorageSession s, UUID user, Grant grant) {
        if (grant.organizationWide()) {
            return AccessScope.ORGANIZATION;
        }
        Set<UUID> rooms = new HashSet<>();
        for (Row x : s.query("SELECT room_id FROM app.user_room_scope WHERE user_id = ?", user)) {
            rooms.add(x.getUuid("room_id"));
        }
        return AccessScope.limited(grant.branches(), rooms);
    }
}
