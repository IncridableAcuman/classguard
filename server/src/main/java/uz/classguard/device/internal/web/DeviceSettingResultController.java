package uz.classguard.device.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.device.internal.DeviceSettingResults;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.DeviceKeys;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;

/**
 * Results of the managed device settings (FR-POL-004, FR-POL-005, D-240).
 * <ul>
 * <li>{@code POST /agent/v1/policy-results} {@code {policyChecksum, results: [{setting, result, reason?, policyId?,
 * policyVersion?, time}]}} on the agent name with the device key: 200 {@code {changed}}; 401
 * {@code credential_refused}, 403 {@code organization_suspended}, 409 {@code device_not_active}, 422
 * {@code invalid_value}. Up to 10 results per request (SRS §6.3 names the fields of one).</li>
 * <li>{@code GET /api/v1/devices/{id}/setting-results} ({@code device.read}): the latest result per managed setting;
 * 404 for a foreign or unreached device.</li>
 * </ul>
 */
@RestController
class DeviceSettingResultController {

    record ResultBody(String setting, String result, String reason, String policyId, Integer policyVersion,
            String time) {
    }

    record ReportBody(String policyChecksum, List<ResultBody> results) {
    }

    private final DeviceSettingResults results;

    DeviceSettingResultController(DeviceSettingResults results) {
        this.results = results;
    }

    @PostMapping(path = "/agent/v1/policy-results", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> report(@RequestBody ReportBody body, HttpServletRequest request) {
        if (body == null) {
            return DeviceAnswers.malformed();
        }
        List<DeviceSettingResults.Reported> reported = null;
        if (body.results() != null) {
            reported = new ArrayList<>();
            for (int i = 0; i < body.results().size(); i++) {
                ResultBody r = body.results().get(i);
                if (r == null) {
                    reported.add(null);
                    continue;
                }
                UUID policy = null;
                if (r.policyId() != null && (policy = DeviceAnswers.uuid(r.policyId())) == null) {
                    return DeviceAnswers.invalid("results[" + (i + 1) + "].policyId");
                }
                Instant time;
                try {
                    time = r.time() == null ? null : Instant.parse(r.time());
                } catch (DateTimeParseException e) {
                    return DeviceAnswers.invalid("results[" + (i + 1) + "].time");
                }
                reported.add(new DeviceSettingResults.Reported(r.setting(), r.result(), r.reason(), policy,
                        r.policyVersion(), time));
            }
        }
        return switch (results.report(request.getAttribute(DeviceKeys.CERTIFICATE_ATTRIBUTE), body.policyChecksum(),
                reported)) {
            case DeviceSettingResults.Outcome.Saved s -> ResponseEntity.ok().cacheControl(CacheControl.noStore())
                    .body(Map.of("changed", s.changed()));
            case DeviceSettingResults.Outcome.NotActive n -> ResponseEntity.status(HttpStatus.CONFLICT)
                    .cacheControl(CacheControl.noStore())
                    .body(ApiError.of("device_not_active", "The device is not active."));
            case DeviceSettingResults.Outcome.Refused r -> ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .cacheControl(CacheControl.noStore())
                    .body(ApiError.of("credential_refused", "Credential refused."));
            case DeviceSettingResults.Outcome.Suspended s -> ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .cacheControl(CacheControl.noStore())
                    .body(ApiError.of("organization_suspended", "The organization is suspended."));
            case DeviceSettingResults.Outcome.Invalid i -> DeviceAnswers.invalid(i.field());
        };
    }

    @GetMapping(path = "/api/v1/devices/{id}/setting-results", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> read(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal) {
        UUID device = DeviceAnswers.uuid(id);
        if (device == null) {
            return DeviceAnswers.notFound();
        }
        return results.read(principal, device).<ResponseEntity<?>>map(items -> {
            Map<String, Object> answer = new LinkedHashMap<>();
            answer.put("items", items.stream().map(DeviceSettingResults::answer).toList());
            return ResponseEntity.ok(answer);
        }).orElseGet(DeviceAnswers::notFound);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> malformed() {
        return ResponseEntity.badRequest().body(ApiError.of("malformed", "Malformed request."));
    }

    /** Route rules of this controller. */
    @Component
    static class Routes implements RouteRules {
        @Override
        public List<RouteRule> rules() {
            return List.of(RouteRule.enrollment("POST", "/agent/v1/policy-results"),
                    RouteRule.permission("GET", "/api/v1/devices/{id}/setting-results", "device.read"));
        }
    }
}
