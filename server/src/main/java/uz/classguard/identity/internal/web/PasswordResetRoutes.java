package uz.classguard.identity.internal.web;

import java.util.List;
import org.springframework.stereotype.Component;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;

/** Permission entries of FR-IAM-009 (SRS §6.2) and of the own password change (SRS §6.1, FR-IAM-004). The completion has no session: its proof is the link. */
@Component
class PasswordResetRoutes implements RouteRules {

    @Override
    public List<RouteRule> rules() {
        return List.of(
                RouteRule.verified("POST", "/api/v1/users/{id}/password-reset", "user.manage"),
                RouteRule.open("POST", "/api/v1/password-resets/complete"),
                RouteRule.sessionVerified("PUT", "/api/v1/me/password"));
    }
}
