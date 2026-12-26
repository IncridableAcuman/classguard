package uz.classguard.device.internal.web;

import java.util.List;
import org.springframework.stereotype.Component;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;

/** Permission entries of the alert and alert e-mail routes (map section 12). */
@Component
class AlertRoutes implements RouteRules {

    @Override
    public List<RouteRule> rules() {
        return List.of(
                RouteRule.permission("GET", "/api/v1/alerts", "device.read"),
                RouteRule.permission("POST", "/api/v1/alerts/{id}/acknowledge", "device.manage"),
                RouteRule.permission("GET", "/api/v1/alert-settings", "device.read"),
                RouteRule.permission("PUT", "/api/v1/alert-settings", "policy.manage").wholeOrganization(),
                RouteRule.permission("GET", "/api/v1/me/alert-preferences", "device.read"),
                RouteRule.permission("PUT", "/api/v1/me/alert-preferences", "device.read"),
                // Map 12.7 (D-225): the organization's SMTP server, a test e-mail and the e-mail history.
                RouteRule.permission("GET", "/api/v1/email-settings", "policy.manage").wholeOrganization(),
                RouteRule.permission("PUT", "/api/v1/email-settings", "policy.manage").wholeOrganization(),
                RouteRule.permission("POST", "/api/v1/email-settings/test", "policy.manage").wholeOrganization(),
                RouteRule.permission("GET", "/api/v1/email-messages", "policy.manage").wholeOrganization());
    }
}
