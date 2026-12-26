package uz.classguard.device.internal.web;

import java.util.List;
import org.springframework.stereotype.Component;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;

/** Permission entries of the unwanted software routes (APP-01): read with device.read, changed with policy.manage. */
@Component
class UnwantedSoftwareRoutes implements RouteRules {

    @Override
    public List<RouteRule> rules() {
        return List.of(
                RouteRule.permission("GET", "/api/v1/unwanted-software", "device.read"),
                RouteRule.permission("GET", "/api/v1/unwanted-software/findings", "device.read"),
                RouteRule.permission("POST", "/api/v1/unwanted-software", "policy.manage").wholeOrganization(),
                RouteRule.permission("DELETE", "/api/v1/unwanted-software/{id}", "policy.manage")
                        .wholeOrganization());
    }
}
