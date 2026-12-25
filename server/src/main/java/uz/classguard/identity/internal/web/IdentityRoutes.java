package uz.classguard.identity.internal.web;

import java.util.List;
import org.springframework.stereotype.Component;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;

/** Permission entries of the identity routes (SRS §6.2, FR-IAM-007/2). */
@Component
class IdentityRoutes implements RouteRules {

    @Override
    public List<RouteRule> rules() {
        return List.of(
                RouteRule.open("POST", "/api/v1/session"),
                RouteRule.open("POST", "/api/v1/operator-session"),
                RouteRule.session("GET", "/api/v1/me"),
                RouteRule.session("DELETE", "/api/v1/session"));
    }
}
