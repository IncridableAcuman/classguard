package uz.classguard.platform.api;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Permission entry of one route (FR-IAM-007, SRS §5 and §6, AT-012, choice C-8 of part 8). Every route of the server
 * has exactly one entry; a route without an entry is refused at run time, and the route coverage test fails the build.
 * Modules contribute their entries through {@link RouteRules}; the web part of platform enforces them and holds no rule
 * about roles itself.
 *
 * @param method HTTP method, upper case
 * @param pattern path pattern with {@code {name}} variables, as in the controller mapping
 * @param access what the caller needs
 * @param permission the permission code of SRS §5 when {@code access} is {@link Access#PERMISSION}, else {@code null}
 * @param verification "V" of SRS §6.1: a verification within the last 5 minutes (FR-IAM-005)
 * @param organizationWide the route acts on the organization as a whole (D-186): a user whose scope is limited to
 *        branches or rooms is refused with 403 {@code scope_insufficient}
 */
public record RouteRule(String method, String pattern, Access access, String permission, boolean verification,
        boolean organizationWide) {

    private static final Pattern METHOD = Pattern.compile("GET|POST|PUT|PATCH|DELETE");
    private static final Pattern PERMISSION = Pattern.compile("[a-z]+\\.[a-z]+");

    /** What a caller needs for a route. */
    public enum Access {
        /** No session (sign-in, link routes, {@code /health}); a session cookie is never used as proof. */
        OPEN,
        /** Any open session, no permission of SRS §5 ({@code /api/v1/me}, sign-out). */
        SESSION,
        /** An open session whose role has the permission. */
        PERMISSION,
        /**
         * An agent route (ADR-009, D-158): only with a device key proven in the TLS connection of the agent name, never
         * with a session. Only for {@code /agent/} patterns.
         */
        ENROLLMENT
    }

    public RouteRule {
        Objects.requireNonNull(access, "access");
        if (method == null || !METHOD.matcher(method).matches()) {
            throw new IllegalArgumentException("route rule: method");
        }
        if (pattern == null || !pattern.startsWith("/")) {
            throw new IllegalArgumentException("route rule: pattern");
        }
        if ((access == Access.PERMISSION) != (permission != null)) {
            throw new IllegalArgumentException("route rule: a permission belongs exactly to PERMISSION routes");
        }
        if (permission != null && !PERMISSION.matcher(permission).matches()) {
            throw new IllegalArgumentException("route rule: permission code");
        }
        if (verification && (access == Access.OPEN || access == Access.ENROLLMENT)) {
            throw new IllegalArgumentException("route rule: verification needs a session");
        }
        if ((access == Access.ENROLLMENT) != pattern.startsWith("/agent/")) {
            throw new IllegalArgumentException("route rule: agent routes, and only they, need a device key");
        }
        if (organizationWide && access != Access.PERMISSION) {
            throw new IllegalArgumentException("route rule: only a permission route can need the whole organization");
        }
    }

    public RouteRule(String method, String pattern, Access access, String permission, boolean verification) {
        this(method, pattern, access, permission, verification, false);
    }

    /** The same rule for a route that acts on the organization as a whole (D-186). */
    public RouteRule wholeOrganization() {
        return new RouteRule(method, pattern, access, permission, verification, true);
    }

    public static RouteRule open(String method, String pattern) {
        return new RouteRule(method, pattern, Access.OPEN, null, false);
    }

    /** An agent route that needs a device key in the TLS connection (ADR-009 "each route checks the kind"). */
    public static RouteRule enrollment(String method, String pattern) {
        return new RouteRule(method, pattern, Access.ENROLLMENT, null, false);
    }

    public static RouteRule session(String method, String pattern) {
        return new RouteRule(method, pattern, Access.SESSION, null, false);
    }

    /** A route marked "V" in SRS §6 that needs no permission (own account, for example the own password). */
    public static RouteRule sessionVerified(String method, String pattern) {
        return new RouteRule(method, pattern, Access.SESSION, null, true);
    }

    public static RouteRule permission(String method, String pattern, String permission) {
        return new RouteRule(method, pattern, Access.PERMISSION, permission, false);
    }

    /** A route marked "V" in SRS §6. */
    public static RouteRule verified(String method, String pattern, String permission) {
        return new RouteRule(method, pattern, Access.PERMISSION, permission, true);
    }
}
