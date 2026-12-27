package uz.classguard.audit.internal.web;

import java.util.List;
import org.springframework.stereotype.Component;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;

/**
 * Map section 15: reports. The catalog, building, schedules and runs need a session; each report's own permission
 * (and, for schedules and runs, the whole organization) is checked by {@link uz.classguard.audit.internal.Reports}.
 * A CSV export needs {@code data.export} here and the report's permission in the controller.
 */
@Component
class ReportRoutes implements RouteRules {

    @Override
    public List<RouteRule> rules() {
        return List.of(RouteRule.session("GET", "/api/v1/reports"),
                RouteRule.session("GET", "/api/v1/reports/{id}"),
                RouteRule.permission("GET", "/api/v1/reports/{id}/export", "data.export"),
                RouteRule.session("GET", "/api/v1/report-schedules"),
                RouteRule.session("POST", "/api/v1/report-schedules"),
                RouteRule.session("DELETE", "/api/v1/report-schedules/{id}"),
                RouteRule.permission("PATCH", "/api/v1/report-schedules/{id}", "data.export"),
                RouteRule.permission("GET", "/api/v1/report-recipients", "data.export"),
                RouteRule.session("GET", "/api/v1/report-runs"),
                RouteRule.permission("GET", "/api/v1/report-runs/{id}/content", "data.export"));
    }
}
