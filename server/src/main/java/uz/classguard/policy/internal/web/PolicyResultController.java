package uz.classguard.policy.internal.web;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RequestNumber;
import uz.classguard.policy.internal.PolicyInvalid;
import uz.classguard.policy.internal.PolicyResults;

/**
 * {@code GET /api/v1/policies/{id}/results?result=&cursor=} (FR-POL-004, {@code policy.read}, D-240): per eligible
 * device and managed setting its latest result; {@code currentVersion} to compare with each result's version. 404 for
 * an unknown or archived policy; 422 for a wrong result or cursor. Pages of 100.
 */
@RestController
class PolicyResultController {

    private final PolicyResults results;

    PolicyResultController(PolicyResults results) {
        this.results = results;
    }

    @GetMapping(path = "/api/v1/policies/{id}/results", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> list(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal,
            @RequestParam(name = "result", required = false) String result,
            @RequestParam(name = "cursor", required = false) String cursor) {
        UUID policy;
        try {
            policy = UUID.fromString(id);
        } catch (IllegalArgumentException e) {
            return notFound();
        }
        return results.list(principal, policy, result, cursor).<ResponseEntity<?>>map(page -> {
            Map<String, Object> answer = new LinkedHashMap<>();
            answer.put("currentVersion", page.currentVersion());
            answer.put("items", page.items().stream().map(i -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("deviceId", i.deviceId().toString());
                m.put("deviceName", i.deviceName());
                m.put("setting", i.setting());
                m.put("result", i.result());
                m.put("reason", i.reason());
                m.put("version", i.version());
                m.put("time", i.time() == null ? null : i.time().toString());
                return m;
            }).toList());
            answer.put("nextCursor", page.nextCursor());
            return ResponseEntity.ok(answer);
        }).orElseGet(PolicyResultController::notFound);
    }

    private static ResponseEntity<?> notFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ApiError("not_found", "Not found.", null, RequestNumber.current()));
    }

    @ExceptionHandler(PolicyInvalid.class)
    ResponseEntity<ApiError> invalid(PolicyInvalid e) {
        return ResponseEntity.unprocessableContent()
                .body(new ApiError("invalid_value", "Invalid value.", e.field(), RequestNumber.current()));
    }
}
