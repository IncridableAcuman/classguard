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
        return List.of(RouteRule.permission("GET", "/api/v1/audit-events", "audit.read").wholeOrganization());
    }
}
