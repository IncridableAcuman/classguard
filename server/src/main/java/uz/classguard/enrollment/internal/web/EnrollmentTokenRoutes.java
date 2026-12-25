package uz.classguard.enrollment.internal.web;

import java.util.List;
import org.springframework.stereotype.Component;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;

/**
 * Permission entries of the enrollment-token routes (SRS §6.3, FR-DEV-001): session and {@code device.enroll}, no
 * "V". There is no route for an agent: redemption ({@code POST /agent/v1/enroll}) is not authorized (D-110, D-155).
 */
@Component
class EnrollmentTokenRoutes implements RouteRules {

    @Override
    public List<RouteRule> rules() {
        return List.of(
                RouteRule.permission("POST", "/api/v1/enrollment-tokens", "device.enroll"),
                RouteRule.permission("GET", "/api/v1/enrollment-tokens", "device.enroll"),
                RouteRule.permission("DELETE", "/api/v1/enrollment-tokens/{id}", "device.enroll"));
    }
}
