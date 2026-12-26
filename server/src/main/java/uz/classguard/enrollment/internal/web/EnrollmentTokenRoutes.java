package uz.classguard.enrollment.internal.web;

import java.util.List;
import org.springframework.stereotype.Component;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;

/**
 * Permission entries of the enrollment routes: the token routes (SRS §6.3, FR-DEV-001) need a session and
 * {@code device.enroll}, no "V"; the agent's enrollment ({@code POST /agent/v1/enroll}, SRS §6.5, FR-DEV-002, D-110 A)
 * needs a device key on the agent name and checks the token itself (ADR-009: the third kind of sign-in).
 */
@Component
class EnrollmentTokenRoutes implements RouteRules {

    @Override
    public List<RouteRule> rules() {
        return List.of(
                RouteRule.permission("POST", "/api/v1/enrollment-tokens", "device.enroll"),
                RouteRule.permission("GET", "/api/v1/enrollment-tokens", "device.enroll"),
                RouteRule.permission("DELETE", "/api/v1/enrollment-tokens/{id}", "device.enroll"),
                RouteRule.enrollment("POST", "/agent/v1/enroll"));
    }
}
