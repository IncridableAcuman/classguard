package uz.classguard.platform.internal.web;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import uz.classguard.platform.api.AgentKey;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RecentVerification;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;

/**
 * The decision for one request on a route with a permission entry (FR-IAM-007, SRS §6.1). Order of the checks: no
 * session gives 401 {@code session_ended}; a missing permission 403 {@code permission_missing}; a missing recent
 * verification on a "V" route 403 {@code verification_required}. The organization of a record is checked later by the
 * module, with 404 for a foreign identifier (FR-ORG-004/2).
 */
final class RouteAccess {

    /** Result of the check. */
    enum Decision {
        ALLOW, SESSION_ENDED, PERMISSION_MISSING, VERIFICATION_REQUIRED, CREDENTIAL_REFUSED
    }

    private RouteAccess() {
    }

    static Decision decide(RouteRule rule, ConsolePrincipal principal, RecentVerification verification) {
        return decide(rule, principal, null, verification);
    }

    /**
     * {@code agentKey} is the device key of a request on the agent name ({@link AgentRequestFilter}), else
     * {@code null}. An agent route needs it and never accepts a session; a console route never accepts it.
     */
    static Decision decide(RouteRule rule, ConsolePrincipal principal, AgentKey agentKey,
            RecentVerification verification) {
        if (rule.access() == RouteRule.Access.ENROLLMENT) {
            return agentKey != null ? Decision.ALLOW : Decision.CREDENTIAL_REFUSED;
        }
        if (agentKey != null) {
            return Decision.SESSION_ENDED;
        }
        if (rule.access() == RouteRule.Access.OPEN) {
            return Decision.ALLOW;
        }
        if (principal == null) {
            return Decision.SESSION_ENDED;
        }
        if (rule.access() == RouteRule.Access.PERMISSION && !principal.permissions().contains(rule.permission())) {
            return Decision.PERMISSION_MISSING;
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
