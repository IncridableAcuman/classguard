package uz.classguard.device.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.device.internal.DeviceInsights;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RequestNumber;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;

/**
 * AI IT operations, part 1 (D-278). Reading needs {@code device.read} and shows only computers the user reaches:
 * <ul>
 * <li>{@code GET /api/v1/insights?room=}: every computer with its health score and findings, and the causes over all.</li>
 * <li>{@code GET /api/v1/insights/rooms/{id}/causes}, {@code GET /api/v1/insights/devices/{id}/causes}: likely
 * causes, what was looked at and what is not collected yet.</li>
 * <li>{@code GET /api/v1/insights/capacity}: the resources of every room.</li>
 * <li>{@code POST /api/v1/insights/ask} {@code {question}}: a question in Uzbek, Russian or English (at most 500
 * characters), answered from the same numbers; nothing leaves the server.</li>
 * <li>{@code POST /api/v1/insights/fixes} {@code {fix, deviceIds}} ({@code device.manage}, fresh verification): a
 * confirmed fix of the safe list as device tasks; 422 for another fix or more than 200 computers.</li>
 * </ul>
 */
@RestController
class InsightsController {

    record AskBody(String question) {
    }

    record FixBody(String fix, List<String> deviceIds) {
    }

    static final int MAX_QUESTION = 500;

    private final DeviceInsights insights;

    InsightsController(DeviceInsights insights) {
        this.insights = insights;
    }

    @GetMapping(path = "/api/v1/insights", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> overview(@RequestParam(name = "room", required = false) String room,
            @AuthenticationPrincipal ConsolePrincipal principal) {
        UUID r = null;
        if (room != null && !room.isBlank()) {
            r = DeviceAnswers.uuid(room);
            if (r == null) {
                return DeviceAnswers.invalid("room");
            }
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(insights.overview(principal, r));
    }

    @GetMapping(path = "/api/v1/insights/rooms/{id}/causes", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> roomCauses(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal) {
        UUID room = DeviceAnswers.uuid(id);
        if (room == null) {
            return DeviceAnswers.notFound();
        }
        return insights.roomCauses(principal, room).<ResponseEntity<?>>map(c -> ResponseEntity.ok()
                .cacheControl(CacheControl.noStore()).body(c)).orElseGet(DeviceAnswers::notFound);
    }

    @GetMapping(path = "/api/v1/insights/devices/{id}/causes", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> deviceCauses(@PathVariable("id") String id,
            @AuthenticationPrincipal ConsolePrincipal principal) {
        UUID device = DeviceAnswers.uuid(id);
        if (device == null) {
            return DeviceAnswers.notFound();
        }
        return insights.deviceCauses(principal, device).<ResponseEntity<?>>map(c -> ResponseEntity.ok()
                .cacheControl(CacheControl.noStore()).body(c)).orElseGet(DeviceAnswers::notFound);
    }

    @GetMapping(path = "/api/v1/insights/capacity", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> capacity(@AuthenticationPrincipal ConsolePrincipal principal) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(Map.of("rooms", insights.capacity(principal)));
    }

    @PostMapping(path = "/api/v1/insights/ask", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> ask(@RequestBody AskBody body, @AuthenticationPrincipal ConsolePrincipal principal) {
        if (body == null || body.question() == null || body.question().isBlank()
                || body.question().length() > MAX_QUESTION) {
            return DeviceAnswers.invalid("question");
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(insights.ask(principal, body.question()));
    }

    @PostMapping(path = "/api/v1/insights/fixes", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> fix(@RequestBody FixBody body, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        if (body == null) {
            return DeviceAnswers.malformed();
        }
        List<UUID> devices = null;
        if (body.deviceIds() != null) {
            devices = body.deviceIds().stream().map(DeviceAnswers::uuid).toList();
            if (devices.contains(null)) {
                return DeviceAnswers.invalid("deviceIds");
            }
        }
        return switch (insights.confirm(principal, body.fix(), devices, RequestNumber.current(),
                request.getRemoteAddr())) {
            case DeviceInsights.Fix.Done d -> ResponseEntity.ok(Map.of("fix", d.fix(), "created", d.created(),
                    "skipped", d.skipped()));
            case DeviceInsights.Fix.Invalid i -> DeviceAnswers.invalid(i.field());
        };
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> unreadable() {
        return DeviceAnswers.malformed();
    }

    /** Route rules (D-278): reading with device.read; a fix needs device.manage and a fresh verification. */
    @Component
    static class Routes implements RouteRules {
        @Override
        public List<RouteRule> rules() {
            return List.of(
                    RouteRule.permission("GET", "/api/v1/insights", "device.read"),
                    RouteRule.permission("GET", "/api/v1/insights/rooms/{id}/causes", "device.read"),
                    RouteRule.permission("GET", "/api/v1/insights/devices/{id}/causes", "device.read"),
                    RouteRule.permission("GET", "/api/v1/insights/capacity", "device.read"),
                    RouteRule.permission("POST", "/api/v1/insights/ask", "device.read"),
                    RouteRule.verified("POST", "/api/v1/insights/fixes", "device.manage"));
        }
    }
}
