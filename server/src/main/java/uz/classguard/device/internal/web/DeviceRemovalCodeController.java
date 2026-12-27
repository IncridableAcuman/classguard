package uz.classguard.device.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.device.internal.DeviceRemovalCodes;
import uz.classguard.device.internal.DeviceRemovalCodes.Change;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RequestNumber;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;

/**
 * The agent removal code of a device (map 6.15, D-267), all with {@code device.manage} and a scope that reaches the
 * device (404 otherwise): {@code GET /api/v1/devices/{id}/removal-code} ({@code open}, {@code expiresAt},
 * {@code createdAt}, {@code createdByName}); {@code POST} creates a new code, 201 {@code code}, {@code expiresAt}
 * (shown once, Cache-Control no-store; 409 {@code state_conflict} for a revoked or retired device, 409
 * {@code rules_key_missing} without a rules signing key); {@code DELETE} cancels an open code (204).
 */
@RestController
class DeviceRemovalCodeController {

    private final DeviceRemovalCodes codes;

    DeviceRemovalCodeController(DeviceRemovalCodes codes) {
        this.codes = codes;
    }

    @GetMapping(path = "/api/v1/devices/{id}/removal-code", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> status(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal) {
        UUID device = DeviceAnswers.uuid(id);
        if (device == null) {
            return DeviceAnswers.notFound();
        }
        return codes.status(principal, device).<ResponseEntity<?>>map(st -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("open", st.open());
            m.put("expiresAt", st.expiresAt() == null ? null : st.expiresAt().toString());
            m.put("createdAt", st.createdAt() == null ? null : st.createdAt().toString());
            m.put("createdByName", st.createdByName());
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(m);
        }).orElseGet(DeviceAnswers::notFound);
    }

    @PostMapping(path = "/api/v1/devices/{id}/removal-code", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> create(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        UUID device = DeviceAnswers.uuid(id);
        if (device == null) {
            return DeviceAnswers.notFound();
        }
        return answer(codes.create(principal, device, RequestNumber.current(), request.getRemoteAddr()),
                HttpStatus.CREATED);
    }

    @DeleteMapping(path = "/api/v1/devices/{id}/removal-code")
    ResponseEntity<?> cancel(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        UUID device = DeviceAnswers.uuid(id);
        if (device == null) {
            return DeviceAnswers.notFound();
        }
        return answer(codes.cancel(principal, device, RequestNumber.current(), request.getRemoteAddr()),
                HttpStatus.NO_CONTENT);
    }

    private static ResponseEntity<?> answer(Change change, HttpStatus done) {
        return switch (change) {
            case Change.Done d when d.code() == null -> ResponseEntity.status(HttpStatus.NO_CONTENT).build();
            case Change.Done d -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("code", d.code());
                m.put("expiresAt", d.expiresAt().toString());
                yield ResponseEntity.status(done).cacheControl(CacheControl.noStore()).body(m);
            }
            case Change.NotFound n -> DeviceAnswers.notFound();
            case Change.StateConflict c -> ResponseEntity.status(HttpStatus.CONFLICT).body(new ApiError(
                    "state_conflict", "The device is " + c.state() + "; it has no agent to remove.", null,
                    RequestNumber.current()));
            case Change.NoKey k -> ResponseEntity.status(HttpStatus.CONFLICT).body(new ApiError("rules_key_missing",
                    "The server has no rules signing key, so the agent could not check a removal code.", null,
                    RequestNumber.current()));
        };
    }

    /** Route rules: every removal code route needs device.manage; creating one also a recent verification. */
    @Component
    static class Routes implements RouteRules {
        @Override
        public List<RouteRule> rules() {
            return List.of(
                    RouteRule.permission("GET", "/api/v1/devices/{id}/removal-code", "device.manage"),
                    RouteRule.verified("POST", "/api/v1/devices/{id}/removal-code", "device.manage"),
                    RouteRule.permission("DELETE", "/api/v1/devices/{id}/removal-code", "device.manage"));
        }
    }
}
