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
                RouteRule.sessionVerified("PUT", "/api/v1/me/password"),
                // PO 2026-12-26: the first own password after the administrator's one-time password; the session
                // was opened with the second factor, the one-time password is asked again.
                RouteRule.session("PUT", "/api/v1/me/initial-password"));
    }
}
