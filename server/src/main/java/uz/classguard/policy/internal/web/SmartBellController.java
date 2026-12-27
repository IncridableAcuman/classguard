package uz.classguard.policy.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RequestNumber;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;
import uz.classguard.policy.internal.PolicyInvalid;
import uz.classguard.policy.internal.SmartBell;

/**
 * Smart Bell routes (D-275): {@code GET /api/v1/bell-settings} ({@code policy.read}) and {@code PUT}
 * {@code {enabled, atStart, atEnd, warningMinutes, sound, deviceIds, revision}} ({@code policy.manage}, whole
 * organization; 409 {@code old_revision}; 422 {@code invalid_value} with the field).
 */
@RestController
class SmartBellController {

    record SettingBody(Boolean enabled, Boolean atStart, Boolean atEnd, Integer warningMinutes, String sound,
            List<String> deviceIds, Long revision) {
    }

    private final SmartBell bell;

    SmartBellController(SmartBell bell) {
        this.bell = bell;
    }

    @GetMapping(path = "/api/v1/bell-settings", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> setting(@AuthenticationPrincipal ConsolePrincipal principal) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(answer(bell.setting(principal)));
    }

    @PutMapping(path = "/api/v1/bell-settings", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> change(@RequestBody SettingBody body, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        if (body == null) {
            return ResponseEntity.badRequest().body(ApiError.of("malformed", "Malformed request."));
        }
        List<UUID> devices = null;
        if (body.deviceIds() != null) {
            devices = new java.util.ArrayList<>();
            for (int i = 0; i < body.deviceIds().size(); i++) {
                UUID id = uuid(body.deviceIds().get(i));
                if (id == null) {
                    return invalid("deviceIds[" + (i + 1) + "]");
                }
                devices.add(id);
            }
        }
        return switch (bell.change(principal, body.enabled(), body.atStart(), body.atEnd(), body.warningMinutes(),
                body.sound(), devices, body.revision(), RequestNumber.current(), request.getRemoteAddr())) {
            case SmartBell.Change.Done d -> ResponseEntity.ok().cacheControl(CacheControl.noStore())
                    .body(answer(d.setting()));
            case SmartBell.Change.OldRevision o -> ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(new ApiError("old_revision", "Changed by someone else.", "revision", RequestNumber.current()));
            case SmartBell.Change.Invalid i -> invalid(i.field());
        };
    }

    private static Map<String, Object> answer(SmartBell.Setting s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("enabled", s.enabled());
        m.put("atStart", s.atStart());
        m.put("atEnd", s.atEnd());
        m.put("warningMinutes", s.warningMinutes());
        m.put("sound", s.sound());
        m.put("devices", s.devices().stream().map(d -> {
            Map<String, Object> x = new LinkedHashMap<>();
            x.put("id", d.id().toString());
            x.put("name", d.name());
            x.put("roomId", d.room() == null ? null : d.room().toString());
            x.put("roomName", d.roomName());
            return x;
        }).toList());
        m.put("revision", s.revision());
        m.put("changedAt", s.changedAt() == null ? null : s.changedAt().toString());
        m.put("changedByName", s.changedByName());
        return m;
    }

    private static UUID uuid(String value) {
        if (value == null || value.length() != 36) {
            return null;
        }
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static ResponseEntity<ApiError> invalid(String field) {
        return ResponseEntity.unprocessableContent().body(new ApiError("invalid_value", "Invalid value.", field,
                RequestNumber.current()));
    }

    @ExceptionHandler(PolicyInvalid.class)
    ResponseEntity<ApiError> invalidInput(PolicyInvalid e) {
        return invalid(e.field());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> unreadable() {
        return ResponseEntity.badRequest().body(ApiError.of("malformed", "Malformed request."));
    }

    /** Route rules of this controller. */
    @Component
    static class Routes implements RouteRules {
        @Override
        public List<RouteRule> rules() {
            return List.of(RouteRule.permission("GET", "/api/v1/bell-settings", "policy.read"),
                    RouteRule.permission("PUT", "/api/v1/bell-settings", "policy.manage").wholeOrganization());
        }
    }
}
