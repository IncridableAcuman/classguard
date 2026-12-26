package uz.classguard.audit.internal.web;

import java.util.List;
import org.springframework.stereotype.Component;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;

/** Permission entries of the security incident routes (device map 13.15): audit.read for the whole organization. */
@Component
class IncidentRoutes implements RouteRules {

    @Override
    public List<RouteRule> rules() {
        return List.of(
                RouteRule.permission("GET", "/api/v1/security-incidents", "audit.read").wholeOrganization(),
                RouteRule.permission("POST", "/api/v1/security-incidents", "audit.read").wholeOrganization(),
                RouteRule.permission("GET", "/api/v1/security-incidents/{id}", "audit.read").wholeOrganization(),
                RouteRule.permission("PATCH", "/api/v1/security-incidents/{id}", "audit.read").wholeOrganization(),
                RouteRule.permission("POST", "/api/v1/security-incidents/{id}/notes", "audit.read")
                        .wholeOrganization());
    }
}
