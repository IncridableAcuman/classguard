package uz.classguard.organization.internal.web;

import java.util.List;
import org.springframework.stereotype.Component;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;

/**
 * Permission entries of map section 18: the operations view for service.view (FR-ADM-004); job actions, maintenance
 * mode and features for org.manage (D-222 to D-224); the service state of the own organization for every session.
 */
@Component
class OperationsRoutes implements RouteRules {

    @Override
    public List<RouteRule> rules() {
        return List.of(
                RouteRule.permission("GET", "/api/v1/operations", "service.view"),
                RouteRule.permission("POST", "/api/v1/operations/jobs/{name}/run", "org.manage"),
                RouteRule.permission("POST", "/api/v1/operations/jobs/{name}/pause", "org.manage"),
                RouteRule.permission("POST", "/api/v1/operations/jobs/{name}/resume", "org.manage"),
                RouteRule.permission("PUT", "/api/v1/operations/maintenance", "org.manage"),
                RouteRule.permission("GET", "/api/v1/organizations/{id}/features", "org.manage"),
                RouteRule.permission("PUT", "/api/v1/organizations/{id}/features/{feature}", "org.manage"),
                RouteRule.session("GET", "/api/v1/service-state"),
                // Map 19.8 (D-230): the monitoring token is checked by ServerMetricsController itself.
                RouteRule.open("GET", "/metrics"));
    }
}
