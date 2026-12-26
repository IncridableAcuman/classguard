package uz.classguard.identity.internal.session;

import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Permissions of the built-in roles of an organization (SRS §5) and the rules for custom roles (D-185): a custom role
 * holds a set of the organization's permission codes, stored in {@code app.custom_role}; a managing permission brings
 * its reading permission with it (inheritance, D-188).
 */
public final class Permissions {

    private static final Set<String> OWNER = Set.of("user.manage", "audit.read", "device.read", "device.enroll",
            "device.manage", "group.manage", "policy.read", "policy.manage", "data.export", "organization.manage");
    private static final Set<String> IT_ADMINISTRATOR = Set.of("audit.read", "device.read", "device.enroll",
            "device.manage", "group.manage", "policy.read", "policy.manage");
    private static final Set<String> READ_ONLY = Set.of("device.read", "policy.read");

    /** SRS §5: Platform Operators belong to no organization and have only these permissions. */
    public static final Set<String> PLATFORM_OPERATOR = Set.of("org.manage", "service.view", "release.manage");

    /** Every permission code of SRS §5; a route rule may name only these (FR-IAM-007/2). */
    public static final Set<String> ALL = Set.of("org.manage", "service.view", "release.manage", "organization.manage", "user.manage",
            "audit.read", "device.read", "device.enroll", "device.manage", "group.manage", "policy.read",
            "policy.manage", "data.export");

    /** The permission codes of an organization: what a custom role may hold (D-185). */
    public static final Set<String> ORGANIZATION = Set.of("user.manage", "audit.read", "device.read",
            "device.enroll", "device.manage", "group.manage", "policy.read", "policy.manage", "data.export");

    /** A managing permission and the reading permission it brings (D-188). */
    static final Map<String, String> IMPLIES = Map.of("device.enroll", "device.read", "device.manage", "device.read",
            "group.manage", "device.read", "policy.manage", "policy.read");

    /** The built-in role codes as stored. */
    public static final Set<String> BUILT_IN = Set.of("owner", "it_administrator", "read_only");

    private Permissions() {
    }

    /** Permissions of a stored role code; an unknown code has none. */
    public static Set<String> of(String role) {
        return switch (role) {
            case "owner" -> OWNER;
            case "it_administrator" -> IT_ADMINISTRATOR;
            case "read_only" -> READ_ONLY;
            default -> Set.of();
        };
    }

    /**
     * The permissions of a user: the built-in role's, or the custom role's stored codes with their implied reading
     * permissions; codes that are not organization permissions are dropped.
     */
    public static Set<String> of(String role, String customPermissions) {
        if (!"custom".equals(role)) {
            return of(role);
        }
        if (customPermissions == null || customPermissions.isEmpty()) {
            return Set.of();
        }
        Set<String> codes = new TreeSet<>();
        for (String code : customPermissions.split(",")) {
            if (ORGANIZATION.contains(code)) {
                codes.add(code);
            }
        }
        return normalize(codes);
    }

    /** The codes with every reading permission a managing one brings (D-188). */
    public static Set<String> normalize(Set<String> codes) {
        Set<String> all = new TreeSet<>(codes);
        for (String code : codes) {
            String implied = IMPLIES.get(code);
            if (implied != null) {
                all.add(implied);
            }
        }
        return Set.copyOf(all);
    }

    /** Name of the role in the API (SRS §6, {@code GET /api/v1/me}). */
    public static String apiRole(String role) {
        return switch (role) {
            case "owner" -> "owner";
            case "it_administrator" -> "it_administrator";
            case "read_only" -> "read_only_operator";
            case "custom" -> "custom";
            default -> throw new IllegalArgumentException("unknown role");
        };
    }
}
