package uz.classguard.device.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.device.internal.DeviceAlerts;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RequestNumber;

/**
 * Alert routes (map section 12). {@code GET /api/v1/alerts?state=open|closed}: alerts of reached devices with the
 * reader's number of new ones; {@code POST /api/v1/alerts/{id}/acknowledge} (409 {@code state_conflict} once closed);
 * {@code GET/PUT /api/v1/alert-settings}: kinds the organization does not raise and the escalation delay (409
 * {@code old_revision}); {@code GET/PUT /api/v1/me/alert-preferences}: kinds the user does not count as new and
 * whether the user gets alert e-mails.
 */
@RestController
class AlertController {

    record SettingsBody(List<String> disabledKinds, Integer escalateAfterMinutes, Long revision) {
    }

    record PreferencesBody(List<String> mutedKinds, Boolean email) {
    }

    private final DeviceAlerts alerts;

    AlertController(DeviceAlerts alerts) {
        this.alerts = alerts;
    }

    @GetMapping(path = "/api/v1/alerts", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> list(@RequestParam(name = "state", required = false) String state,
            @AuthenticationPrincipal ConsolePrincipal principal) {
        if (state != null && !"open".equals(state) && !"closed".equals(state)) {
            return DeviceAnswers.invalid("state");
        }
        DeviceAlerts.Listing listing = alerts.list(principal, state == null ? "open" : state);
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("items", listing.items().stream().map(a -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", a.id().toString());
            m.put("deviceId", a.deviceId().toString());
            m.put("deviceName", a.deviceName());
            m.put("kind", a.kind());
            m.put("level", a.level());
            m.put("openedAt", DeviceAnswers.time(a.openedAt()));
            m.put("seenAt", DeviceAnswers.time(a.seenAt()));
            m.put("closedAt", DeviceAnswers.time(a.closedAt()));
            m.put("acknowledgedAt", DeviceAnswers.time(a.acknowledgedAt()));
            m.put("acknowledgedByName", a.acknowledgedByName());
            m.put("escalatedAt", DeviceAnswers.time(a.escalatedAt()));
            return m;
        }).toList());
        answer.put("fresh", listing.fresh());
        return ResponseEntity.ok(answer);
    }

    @PostMapping(path = "/api/v1/alerts/{id}/acknowledge")
    ResponseEntity<?> acknowledge(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        UUID alert = DeviceAnswers.uuid(id);
        if (alert == null) {
            return DeviceAnswers.notFound();
        }
        return answer(alerts.acknowledge(principal, alert, RequestNumber.current(), request.getRemoteAddr()));
    }

    @GetMapping(path = "/api/v1/alert-settings", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> settings(@AuthenticationPrincipal ConsolePrincipal principal) {
        return ResponseEntity.ok(settings(alerts.settings(principal)));
    }

    @PutMapping(path = "/api/v1/alert-settings", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> changeSettings(@RequestBody SettingsBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        if (body == null) {
            return DeviceAnswers.malformed();
        }
        return answer(alerts.changeSettings(principal, body.disabledKinds(), body.escalateAfterMinutes(),
                body.revision(), RequestNumber.current(), request.getRemoteAddr()));
    }

    @GetMapping(path = "/api/v1/me/alert-preferences", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> preferences(@AuthenticationPrincipal ConsolePrincipal principal) {
        return ResponseEntity.ok(preferences(alerts.preferences(principal)));
    }

    @PutMapping(path = "/api/v1/me/alert-preferences", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> changePreferences(@RequestBody PreferencesBody body,
            @AuthenticationPrincipal ConsolePrincipal principal) {
        if (body == null) {
            return DeviceAnswers.malformed();
        }
        DeviceAlerts.Result result = alerts.changePreferences(principal, body.mutedKinds(), body.email());
        if (result instanceof DeviceAlerts.Result.Invalid i) {
            return DeviceAnswers.invalid(i.field());
        }
        return ResponseEntity.ok(preferences(alerts.preferences(principal)));
    }

    private static Map<String, Object> preferences(DeviceAlerts.Preferences p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("mutedKinds", p.mutedKinds());
        m.put("email", p.email());
        m.put("emailAvailable", p.emailAvailable());
        return m;
    }

    private static Map<String, Object> settings(DeviceAlerts.Settings s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("disabledKinds", s.disabledKinds());
        m.put("escalateAfterMinutes", s.escalateAfterMinutes());
        m.put("revision", s.revision());
        m.put("kinds", DeviceAlerts.KINDS);
        return m;
    }

    private static ResponseEntity<?> answer(DeviceAlerts.Result result) {
        return switch (result) {
            case DeviceAlerts.Result.Done d -> ResponseEntity.noContent().build();
            case DeviceAlerts.Result.SettingsDone s -> ResponseEntity.ok(settings(s.settings()));
            case DeviceAlerts.Result.NotFound n -> DeviceAnswers.notFound();
            case DeviceAlerts.Result.AlreadyClosed c -> DeviceAnswers.conflict("state_conflict",
                    "The alert is closed.", "id");
            case DeviceAlerts.Result.OldRevision o -> DeviceAnswers.conflict("old_revision",
                    "Changed by someone else.", "revision");
            case DeviceAlerts.Result.Invalid i -> DeviceAnswers.invalid(i.field());
        };
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> unreadable() {
        return DeviceAnswers.malformed();
    }
}
