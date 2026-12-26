package uz.classguard.enrollment.internal.web;

import java.util.List;
import org.springframework.stereotype.Component;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;

/**
 * Permission entries of the enrollment-token routes (SRS §6.3, FR-DEV-001): session and {@code device.enroll}, no
 * "V". Redemption by an agent is {@code AgentEnrollmentRoutes}.
 */
@Component
class EnrollmentTokenRoutes implements RouteRules {

    @Override
    public List<RouteRule> rules() {
        return List.of(
                RouteRule.permission("POST", "/api/v1/enrollment-tokens", "device.enroll").wholeOrganization(),
                RouteRule.permission("GET", "/api/v1/enrollment-tokens", "device.enroll").wholeOrganization(),
                RouteRule.permission("DELETE", "/api/v1/enrollment-tokens/{id}", "device.enroll").wholeOrganization());
    }
}
