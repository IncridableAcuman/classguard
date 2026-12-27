package uz.classguard.organization.internal.web;

import java.util.List;
import org.springframework.stereotype.Component;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;

/** Permission entries of the organization routes of the Platform Operator (SRS §6.2, FR-ORG-001, FR-IAM-007/2). */
@Component
class OrganizationRoutes implements RouteRules {

    @Override
    public List<RouteRule> rules() {
        return List.of(
                RouteRule.verified("POST", "/api/v1/organizations", "org.manage"),
                RouteRule.permission("GET", "/api/v1/organizations", "org.manage"),
                RouteRule.verified("PATCH", "/api/v1/organizations/{id}", "org.manage"),
                // Map item 3.5: the own organization; only the Owner changes its display name.
                RouteRule.session("GET", "/api/v1/organization"),
                RouteRule.permission("PATCH", "/api/v1/organization", "organization.manage").wholeOrganization(),
                // FR-IAM-006 (D-247): the recovery contact, only the Owner; a change needs a fresh second factor.
                RouteRule.permission("GET", "/api/v1/organization/recovery-contact", "organization.manage")
                        .wholeOrganization(),
                RouteRule.verified("PUT", "/api/v1/organization/recovery-contact", "organization.manage")
                        .wholeOrganization());
    }
}
