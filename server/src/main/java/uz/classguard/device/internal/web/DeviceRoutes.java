package uz.classguard.device.internal.web;

import java.util.List;
import org.springframework.stereotype.Component;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;

/**
 * Permission entries of the device and group routes (SRS §6.3). Read-only Operators have {@code device.read} only;
 * revoking and retiring are marked "V" (FR-IAM-005/1).
 */
@Component
class DeviceRoutes implements RouteRules {

    @Override
    public List<RouteRule> rules() {
        return List.of(
                RouteRule.permission("GET", "/api/v1/devices", "device.read"),
                RouteRule.permission("GET", "/api/v1/devices/{id}", "device.read"),
                RouteRule.permission("GET", "/api/v1/devices/{id}/events", "device.read"),
                RouteRule.permission("PATCH", "/api/v1/devices/{id}", "device.manage"),
                RouteRule.verified("POST", "/api/v1/devices/{id}/revoke", "device.manage"),
                RouteRule.verified("POST", "/api/v1/devices/{id}/retire", "device.manage"),
                RouteRule.permission("GET", "/api/v1/groups", "device.read"),
                RouteRule.permission("POST", "/api/v1/groups", "group.manage"),
                RouteRule.permission("PATCH", "/api/v1/groups/{id}", "group.manage"),
                RouteRule.permission("DELETE", "/api/v1/groups/{id}", "group.manage"),
                RouteRule.permission("POST", "/api/v1/groups/{id}/members", "group.manage"));
    }
}
