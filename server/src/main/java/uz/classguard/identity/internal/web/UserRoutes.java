package uz.classguard.identity.internal.web;

import java.util.List;
import org.springframework.stereotype.Component;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;

/** Permission entries of the user and invitation routes (SRS §6.2, FR-ORG-002, FR-ORG-003, FR-IAM-007/2). */
@Component
class UserRoutes implements RouteRules {

    @Override
    public List<RouteRule> rules() {
        return List.of(
                RouteRule.permission("GET", "/api/v1/users", "user.manage"),
                RouteRule.verified("PATCH", "/api/v1/users/{id}", "user.manage"),
                RouteRule.verified("POST", "/api/v1/invitations", "user.manage"),
                RouteRule.permission("DELETE", "/api/v1/invitations/{id}", "user.manage"),
                // Custom roles (D-185): read by every holder of user.manage, changed only with the whole organization.
                RouteRule.permission("GET", "/api/v1/roles", "user.manage"),
                RouteRule.verified("POST", "/api/v1/roles", "user.manage").wholeOrganization(),
                RouteRule.verified("PATCH", "/api/v1/roles/{id}", "user.manage").wholeOrganization(),
                RouteRule.verified("DELETE", "/api/v1/roles/{id}", "user.manage").wholeOrganization(),
                // The invitation link is the proof (SRS §6.2 Auth "Invitation link"); no session.
                RouteRule.open("POST", "/api/v1/invitations/accept"));
    }
}
