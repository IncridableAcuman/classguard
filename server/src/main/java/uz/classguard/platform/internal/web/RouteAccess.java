package uz.classguard.platform.internal.web;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RecentVerification;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;

/**
 * The decision for one request on a route with a permission entry (FR-IAM-007, SRS §6.1). The kind of sign-in comes
 * first (ADR-009, D-158): an agent route answers only on the agent TLS name and never with a console session (else 401
 * {@code credential_refused}); its proof, the token with the device key of the connection, is checked by enrollment,
 * which records every refusal, also a missing key (D-160), and counts it for the address limit (D-159). A console route
 * never accepts a request on the agent name or with a device key (401 {@code session_ended}), even if a resumed TLS
 * session got past the name check. Then for console routes: no session gives 401 {@code session_ended}; a missing permission 403 {@code permission_missing}; a route for the whole organization with a scope limited to branches or rooms 403 {@code scope_insufficient} (D-186); a missing recent
 * verification on a "V" route 403 {@code verification_required}. A session that still has the administrator's
 * one-time password reaches only {@link #BEFORE_PASSWORD_CHANGE} (else 403 {@code password_change_required}). The organization of a record is checked later by the
 * module, with 404 for a foreign identifier (FR-ORG-004/2).
 */
final class RouteAccess {

    /** Result of the check. */
    enum Decision {
        ALLOW, SESSION_ENDED, CREDENTIAL_REFUSED, PERMISSION_MISSING, SCOPE_INSUFFICIENT, VERIFICATION_REQUIRED,
        PASSWORD_CHANGE_REQUIRED
    }

    /**
     * The routes a session with a one-time password reaches (PO decision 2026-12-26): the own account, the first
     * password change and the sign-out. Every other console route answers 403 {@code password_change_required}.
     */
    static final Set<String> BEFORE_PASSWORD_CHANGE = Set.of("GET /api/v1/me", "PUT /api/v1/me/initial-password",
            "DELETE /api/v1/session");

    private RouteAccess() {
    }

    static Decision decide(RouteRule rule, ConsolePrincipal principal, RecentVerification verification) {
        return decide(rule, principal, false, false, verification);
    }

    /**
     * @param deviceKey whether the TLS connection carries a device key as the agent name's trust manager accepts it
     * @param agentName whether the request came in on the agent TLS name
     */
    static Decision decide(RouteRule rule, ConsolePrincipal principal, boolean deviceKey, boolean agentName,
            RecentVerification verification) {
        if (rule.access() == RouteRule.Access.ENROLLMENT) {
            return agentName && principal == null ? Decision.ALLOW : Decision.CREDENTIAL_REFUSED;
        }
        if (deviceKey || agentName) {
            return Decision.SESSION_ENDED;
        }
        if (rule.access() == RouteRule.Access.OPEN) {
            return Decision.ALLOW;
        }
        if (principal == null) {
            return Decision.SESSION_ENDED;
        }
        if (principal.passwordChangeRequired()
                && !BEFORE_PASSWORD_CHANGE.contains(rule.method() + " " + rule.pattern())) {
            return Decision.PASSWORD_CHANGE_REQUIRED;
        }
        if (rule.access() == RouteRule.Access.PERMISSION && !principal.permissions().contains(rule.permission())) {
            return Decision.PERMISSION_MISSING;
        }
        if (rule.organizationWide() && !principal.scope().organizationWide()) {
            return Decision.SCOPE_INSUFFICIENT;
        }
        if (rule.verification() && !verification.isRecent(principal)) {
            return Decision.VERIFICATION_REQUIRED;
        }
        return Decision.ALLOW;
    }

    /**
     * All entries of all modules, each route once.
     *
     * @throws IllegalStateException if two entries name the same method and pattern
     */
    static List<RouteRule> collect(List<RouteRules> modules) {
        List<RouteRule> all = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (RouteRules module : modules) {
            for (RouteRule rule : module.rules()) {
                if (!seen.add(rule.method() + " " + rule.pattern())) {
                    throw new IllegalStateException("route rules: two entries for " + rule.method() + " "
                            + rule.pattern());
                }
                all.add(rule);
            }
        }
        return List.copyOf(all);
    }
}
