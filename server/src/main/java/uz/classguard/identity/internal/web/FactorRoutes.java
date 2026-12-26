package uz.classguard.identity.internal.web;

import java.util.List;
import org.springframework.stereotype.Component;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;

/** Permission entries of the second factor (D-181, SRS §6.1, FR-IAM-002, FR-IAM-005, FR-IAM-006). */
@Component
class FactorRoutes implements RouteRules {

    @Override
    public List<RouteRule> rules() {
        return List.of(
                // The pending step of the password step is the proof (SRS §6.1 Auth "Password step"); no session.
                RouteRule.open("POST", "/api/v1/session/factor/registration"),
                RouteRule.open("POST", "/api/v1/session/factor"),
                RouteRule.session("POST", "/api/v1/session/verify"),
                RouteRule.session("GET", "/api/v1/me/factor"),
                RouteRule.sessionVerified("POST", "/api/v1/me/factor/recovery-codes"),
                RouteRule.verified("POST", "/api/v1/users/{id}/factor-reset", "user.manage"));
    }
}
