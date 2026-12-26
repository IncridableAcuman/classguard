package uz.classguard.audit.internal.web;

import java.util.List;
import org.springframework.stereotype.Component;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;

/** Permission entry of the audit route (SRS §6.3, FR-AUD-003; a Read-only Operator gets 403, criterion 2). */
@Component
class AuditRoutes implements RouteRules {

    @Override
    public List<RouteRule> rules() {
        return List.of(RouteRule.permission("GET", "/api/v1/audit-events", "audit.read").wholeOrganization(),
                // Device map 13.9: export needs data.export here and audit.read in the controller.
                RouteRule.permission("GET", "/api/v1/audit-export", "data.export").wholeOrganization(),
                // Device map 13.7: security events.
                RouteRule.permission("GET", "/api/v1/security-events", "audit.read").wholeOrganization(),
                // FR-AUD-002: the owner copies the chain value; the operator sees the last check.
                RouteRule.permission("GET", "/api/v1/audit-chain", "organization.manage").wholeOrganization(),
                RouteRule.permission("GET", "/api/v1/platform/audit-check", "service.view"));
    }
}
