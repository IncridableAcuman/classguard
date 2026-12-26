package uz.classguard.organization.internal.web;

import java.util.List;
import org.springframework.stereotype.Component;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;

/** Inquiries of the landing page: sending is open; reading and handling are for the Platform Operator. */
@Component
class InquiryRoutes implements RouteRules {

    @Override
    public List<RouteRule> rules() {
        return List.of(
                RouteRule.open("POST", "/api/v1/inquiries"),
                RouteRule.permission("GET", "/api/v1/inquiries", "org.manage"),
                RouteRule.permission("PATCH", "/api/v1/inquiries/{id}", "org.manage"));
    }
}
