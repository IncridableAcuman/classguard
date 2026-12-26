package uz.classguard.enrollment.internal.web;

import java.util.List;
import org.springframework.stereotype.Component;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;

/**
 * The agent route of enrollment (SRS §6.3, FR-DEV-002; D-110 option A): no session; the route needs a device key in the
 * TLS connection (ADR-009), and {@code EnrollmentRedemption} checks the token with that key. Only on the agent TLS name
 * (D-158). No other agent route exists: agent authentication waits for D-157.
 */
@Component
class AgentEnrollmentRoutes implements RouteRules {

    @Override
    public List<RouteRule> rules() {
        return List.of(RouteRule.enrollment("POST", "/agent/v1/enroll"));
    }
}
