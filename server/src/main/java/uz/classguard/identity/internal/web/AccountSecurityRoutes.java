package uz.classguard.identity.internal.web;

import java.util.List;
import org.springframework.stereotype.Component;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;

/** Permission entries of own sessions, sign-in history and forced sign-out (D-184, FR-IAM-007/2). */
@Component
class AccountSecurityRoutes implements RouteRules {

    @Override
    public List<RouteRule> rules() {
        return List.of(
                RouteRule.session("GET", "/api/v1/me/sessions"),
                RouteRule.session("DELETE", "/api/v1/me/sessions"),
                RouteRule.session("DELETE", "/api/v1/me/sessions/{id}"),
                RouteRule.session("GET", "/api/v1/me/sign-ins"),
                RouteRule.permission("DELETE", "/api/v1/users/{id}/sessions", "user.manage"));
    }
}
