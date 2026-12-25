package uz.classguard.identity.internal.session;

import java.util.Set;

/** Permissions of the fixed roles of an organization (SRS §5); roles have no table. */
public final class Permissions {

    private static final Set<String> OWNER = Set.of("user.manage", "audit.read", "device.read", "device.enroll",
            "device.manage", "group.manage", "policy.read", "policy.manage", "data.export");
    private static final Set<String> IT_ADMINISTRATOR = Set.of("audit.read", "device.read", "device.enroll",
            "device.manage", "group.manage", "policy.read", "policy.manage");
    private static final Set<String> READ_ONLY = Set.of("device.read", "policy.read");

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
