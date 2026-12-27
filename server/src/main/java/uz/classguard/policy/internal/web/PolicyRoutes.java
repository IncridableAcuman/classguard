package uz.classguard.policy.internal.web;

import java.util.List;
import org.springframework.stereotype.Component;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;

/**
 * Permission entries of the policy routes (SRS §6.3). Publishing is "V". Assigning is "V" except for the preview, so
 * its entry checks the permission and {@link PolicyController} checks the verification for a real change with the
 * same {@link uz.classguard.platform.api.RecentVerification} and the same 403 answer.
 * {@code GET /api/v1/policies/{id}/results} (FR-POL-004) is not built: results come only from the agent (B-11).
 */
@Component
class PolicyRoutes implements RouteRules {

    @Override
    public List<RouteRule> rules() {
        return List.of(
                RouteRule.permission("GET", "/api/v1/policies", "policy.read").wholeOrganization(),
                RouteRule.permission("GET", "/api/v1/policies/{id}", "policy.read").wholeOrganization(),
                // FR-POL-004 (D-240): the results of the policy on its devices.
                RouteRule.permission("GET", "/api/v1/policies/{id}/results", "policy.read").wholeOrganization(),
                RouteRule.permission("POST", "/api/v1/policies", "policy.manage").wholeOrganization(),
                RouteRule.permission("PATCH", "/api/v1/policies/{id}", "policy.manage").wholeOrganization(),
                RouteRule.permission("DELETE", "/api/v1/policies/{id}", "policy.manage").wholeOrganization(),
                RouteRule.verified("POST", "/api/v1/policies/{id}/versions", "policy.manage").wholeOrganization(),
                RouteRule.permission("PUT", "/api/v1/policies/{id}/assignments", "policy.manage").wholeOrganization(),
                // Classroom track C-2 (D-165): website rules; publishing needs a recent verification like policies.
                RouteRule.permission("GET", "/api/v1/site-rules", "policy.read"),
                RouteRule.permission("GET", "/api/v1/site-rule-templates", "policy.read"),
                RouteRule.permission("GET", "/api/v1/site-rules/{id}", "policy.read"),
                RouteRule.permission("POST", "/api/v1/site-rules", "policy.manage").wholeOrganization(),
                RouteRule.permission("PATCH", "/api/v1/site-rules/{id}", "policy.manage").wholeOrganization(),
                RouteRule.permission("DELETE", "/api/v1/site-rules/{id}", "policy.manage").wholeOrganization(),
                RouteRule.verified("POST", "/api/v1/site-rules/{id}/versions", "policy.manage").wholeOrganization(),
                RouteRule.permission("PUT", "/api/v1/site-rules/{id}/rooms", "policy.manage"),
                // Classroom track C-3 (D-168): lesson timetables and the organization's time zone.
                RouteRule.permission("GET", "/api/v1/rooms/{id}/timetable", "policy.read"),
                RouteRule.permission("PUT", "/api/v1/rooms/{id}/timetable", "policy.manage"),
                RouteRule.permission("GET", "/api/v1/timetable-settings", "policy.read"),
                RouteRule.permission("PUT", "/api/v1/timetable-settings", "policy.manage").wholeOrganization());
    }
}
