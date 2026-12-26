package uz.classguard.device.internal.web;

import java.util.List;
import org.springframework.stereotype.Component;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;

/**
 * The heartbeat route of the agent (SRS §6.3, FR-MON-001; classroom track C-5a, D-157): no session; only on the agent
 * TLS name (D-158) with a device key in the TLS connection (ADR-009); {@code DeviceHeartbeat} checks that key against
 * the device's credential on every request.
 */
@Component
class AgentHeartbeatRoutes implements RouteRules {

    @Override
    public List<RouteRule> rules() {
        return List.of(RouteRule.enrollment("POST", "/agent/v1/heartbeat"),
                // FR-INV-001: inventory, with the same device key checks (DeviceInventory).
                RouteRule.enrollment("PUT", "/agent/v1/inventory"));
    }
}
