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
                // Map 5.16 (D-248): the tags of the reached devices; a limited reader sees its own.
                RouteRule.permission("GET", "/api/v1/device-tags", "device.read"),
                // FR-ADM-003: the filtered list as CSV; device.read is checked in the handler as well.
                RouteRule.permission("GET", "/api/v1/device-export", "data.export"),
                RouteRule.permission("GET", "/api/v1/devices/{id}/events", "device.read"),
                RouteRule.permission("GET", "/api/v1/devices/{id}/inventory", "device.read"),
                RouteRule.permission("GET", "/api/v1/devices/{id}/software", "device.read"),
                RouteRule.permission("PATCH", "/api/v1/devices/{id}", "device.manage"),
                RouteRule.verified("POST", "/api/v1/devices/{id}/revoke", "device.manage"),
                RouteRule.verified("POST", "/api/v1/devices/{id}/retire", "device.manage"),
                RouteRule.permission("GET", "/api/v1/groups", "device.read").wholeOrganization(),
                RouteRule.permission("POST", "/api/v1/groups", "group.manage").wholeOrganization(),
                RouteRule.permission("PATCH", "/api/v1/groups/{id}", "group.manage").wholeOrganization(),
                RouteRule.permission("DELETE", "/api/v1/groups/{id}", "group.manage").wholeOrganization(),
                RouteRule.permission("POST", "/api/v1/groups/{id}/members", "group.manage").wholeOrganization(),
                // Classroom track C-1 (D-165): branches and rooms, read with device.read, changed with group.manage.
                RouteRule.permission("GET", "/api/v1/branches", "device.read"),
                RouteRule.permission("POST", "/api/v1/branches", "group.manage").wholeOrganization(),
                RouteRule.permission("PATCH", "/api/v1/branches/{id}", "group.manage"),
                RouteRule.permission("DELETE", "/api/v1/branches/{id}", "group.manage").wholeOrganization(),
                RouteRule.permission("POST", "/api/v1/branches/{id}/rooms", "group.manage"),
                RouteRule.permission("GET", "/api/v1/rooms/{id}", "device.read"),
                RouteRule.permission("PATCH", "/api/v1/rooms/{id}", "group.manage"),
                RouteRule.permission("DELETE", "/api/v1/rooms/{id}", "group.manage"),
                RouteRule.permission("POST", "/api/v1/rooms/{id}/devices", "group.manage"),
                // Map section 3 (D-189, D-190): buildings, floors, the place of a room, departments.
                RouteRule.permission("POST", "/api/v1/branches/{id}/buildings", "group.manage"),
                RouteRule.permission("PATCH", "/api/v1/buildings/{id}", "group.manage"),
                RouteRule.permission("DELETE", "/api/v1/buildings/{id}", "group.manage"),
                RouteRule.permission("POST", "/api/v1/buildings/{id}/floors", "group.manage"),
                RouteRule.permission("PATCH", "/api/v1/floors/{id}", "group.manage"),
                RouteRule.permission("DELETE", "/api/v1/floors/{id}", "group.manage"),
                RouteRule.permission("PUT", "/api/v1/rooms/{id}/place", "group.manage"),
                RouteRule.permission("GET", "/api/v1/departments", "device.read").wholeOrganization(),
                RouteRule.permission("POST", "/api/v1/departments", "group.manage").wholeOrganization(),
                RouteRule.permission("GET", "/api/v1/departments/{id}", "device.read").wholeOrganization(),
                RouteRule.permission("PATCH", "/api/v1/departments/{id}", "group.manage").wholeOrganization(),
                RouteRule.permission("DELETE", "/api/v1/departments/{id}", "group.manage").wholeOrganization(),
                RouteRule.permission("POST", "/api/v1/departments/{id}/rooms", "group.manage").wholeOrganization(),
                RouteRule.permission("POST", "/api/v1/departments/{id}/members", "user.manage").wholeOrganization());
    }
}
