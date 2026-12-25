package uz.classguard.identity.internal.session;

import java.util.Set;

/** Permissions of the fixed roles of an organization (SRS §5); roles have no table. */
public final class Permissions {

    private static final Set<String> OWNER = Set.of("user.manage", "audit.read", "device.read", "device.enroll",
            "device.manage", "group.manage", "policy.read", "policy.manage", "data.export");
    private static final Set<String> IT_ADMINISTRATOR = Set.of("audit.read", "device.read", "device.enroll",
            "device.manage", "group.manage", "policy.read", "policy.manage");
    private static final Set<String> READ_ONLY = Set.of("device.read", "policy.read");

    /** SRS §5: Platform Operators belong to no organization and have only these permissions. */
    public static final Set<String> PLATFORM_OPERATOR = Set.of("org.manage", "service.view", "release.manage");

    /** Every permission code of SRS §5; a route rule may name only these (FR-IAM-007/2). */
    public static final Set<String> ALL = Set.of("org.manage", "service.view", "release.manage", "user.manage",
            "audit.read", "device.read", "device.enroll", "device.manage", "group.manage", "policy.read",
            "policy.manage", "data.export");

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

    /** Name of the role in the API (SRS §6, {@code GET /api/v1/me}). */
    public static String apiRole(String role) {
        return switch (role) {
            case "owner" -> "owner";
            case "it_administrator" -> "it_administrator";
            case "read_only" -> "read_only_operator";
            default -> throw new IllegalArgumentException("unknown role");
        };
    }
}
