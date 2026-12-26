package uz.classguard.identity.internal.web;

import java.util.List;
import org.springframework.stereotype.Component;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;

/** Work details of users (map 4.12, D-194): the own ones for every session, others' with user.manage. */
@Component
class WorkDetailsRoutes implements RouteRules {

    @Override
    public List<RouteRule> rules() {
        return List.of(
                RouteRule.session("GET", "/api/v1/me/details"),
                RouteRule.session("PUT", "/api/v1/me/details"),
                RouteRule.permission("GET", "/api/v1/users/{id}/details", "user.manage"),
                RouteRule.permission("PUT", "/api/v1/users/{id}/details", "user.manage"));
    }
}
