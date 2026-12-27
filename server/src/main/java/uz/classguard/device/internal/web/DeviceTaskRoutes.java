package uz.classguard.device.internal.web;

import java.util.List;
import org.springframework.stereotype.Component;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;

/**
 * Typed device tasks (map section 11, D-200): creating one needs device.manage and a fresh verification; reading
 * device.read; cancelling a waiting task device.manage. The agent routes need the device key in TLS (ADR-009).
 */
@Component
class DeviceTaskRoutes implements RouteRules {

    @Override
    public List<RouteRule> rules() {
        return List.of(
                RouteRule.permission("GET", "/api/v1/devices/{id}/tasks", "device.read"),
                RouteRule.verified("POST", "/api/v1/devices/{id}/tasks", "device.manage"),
                // FR-INV-001 on request (D-239): SRS §6.3 asks for no fresh verification here.
                RouteRule.permission("POST", "/api/v1/devices/{id}/inventory-request", "device.manage"),
                RouteRule.verified("POST", "/api/v1/rooms/{id}/tasks", "device.manage"),
                RouteRule.permission("POST", "/api/v1/device-tasks/{id}/cancel", "device.manage"),
                RouteRule.enrollment("GET", "/agent/v1/tasks"),
                RouteRule.enrollment("POST", "/agent/v1/tasks/{id}/result"));
    }
}
