package uz.classguard.enrollment.internal.web;

import java.util.List;
import org.springframework.stereotype.Component;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;

/**
 * Permission entries of the room enrollment code routes (C-7, D-176): session and {@code device.enroll}, no "V"; the
 * room must be in the user's scope (checked by {@code RoomEnrollmentCodes}, D-186).
 */
@Component
class RoomEnrollmentCodeRoutes implements RouteRules {

    @Override
    public List<RouteRule> rules() {
        return List.of(
                RouteRule.permission("GET", "/api/v1/rooms/{id}/enrollment-codes", "device.enroll"),
                RouteRule.permission("POST", "/api/v1/rooms/{id}/enrollment-codes", "device.enroll"),
                RouteRule.permission("DELETE", "/api/v1/room-enrollment-codes/{id}", "device.enroll"));
    }
}
