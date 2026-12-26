package uz.classguard.device.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.device.internal.UnwantedSoftware;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RequestNumber;

/**
 * Unwanted software routes (APP-01, application map 9.6). {@code GET /api/v1/unwanted-software}: the patterns with
 * the number of matching devices; {@code GET /api/v1/unwanted-software/findings}: the matching programs by device;
 * {@code POST} adds a pattern (409 {@code already_exists}, 409 {@code state_conflict} at the limit), {@code DELETE}
 * removes one.
 */
@RestController
class UnwantedSoftwareController {

    record AddBody(String pattern, String note) {
    }

    private final UnwantedSoftware unwanted;

    UnwantedSoftwareController(UnwantedSoftware unwanted) {
        this.unwanted = unwanted;
    }

    @GetMapping(path = "/api/v1/unwanted-software", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> list(@AuthenticationPrincipal ConsolePrincipal principal) {
        return ResponseEntity.ok(Map.of("items", unwanted.list(principal).stream()
                .map(UnwantedSoftwareController::pattern).toList()));
    }

    @GetMapping(path = "/api/v1/unwanted-software/findings", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> findings(@AuthenticationPrincipal ConsolePrincipal principal) {
        var found = unwanted.findings(principal);
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("items", found.stream().map(f -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("deviceId", f.deviceId().toString());
            m.put("deviceName", f.deviceName());
            m.put("program", f.program());
            m.put("version", f.version());
            m.put("patternId", f.patternId().toString());
            m.put("pattern", f.pattern());
            return m;
        }).toList());
        answer.put("truncated", found.size() >= UnwantedSoftware.MAX_FINDINGS);
        return ResponseEntity.ok(answer);
    }

    @PostMapping(path = "/api/v1/unwanted-software", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> add(@RequestBody AddBody body, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        if (body == null) {
            return DeviceAnswers.malformed();
        }
        return answer(unwanted.add(principal, body.pattern(), body.note(), RequestNumber.current(),
                request.getRemoteAddr()));
    }

    @DeleteMapping(path = "/api/v1/unwanted-software/{id}")
    ResponseEntity<?> remove(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        UUID pattern = DeviceAnswers.uuid(id);
        if (pattern == null) {
            return DeviceAnswers.notFound();
        }
        return answer(unwanted.remove(principal, pattern, RequestNumber.current(), request.getRemoteAddr()));
    }

    private static ResponseEntity<?> answer(UnwantedSoftware.Result result) {
        return switch (result) {
            case UnwantedSoftware.Result.Done d -> d.pattern() == null ? ResponseEntity.noContent().build()
                    : ResponseEntity.status(HttpStatus.CREATED).body(pattern(d.pattern()));
            case UnwantedSoftware.Result.Used u -> DeviceAnswers.conflict("already_exists",
                    "This pattern is already listed.", "pattern");
            case UnwantedSoftware.Result.Full f -> DeviceAnswers.conflict("state_conflict",
                    "At most " + UnwantedSoftware.MAX_PATTERNS + " patterns.", "pattern");
            case UnwantedSoftware.Result.NotFound n -> DeviceAnswers.notFound();
            case UnwantedSoftware.Result.Invalid i -> DeviceAnswers.invalid(i.field());
        };
    }

    private static Map<String, Object> pattern(UnwantedSoftware.Pattern p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", p.id().toString());
        m.put("pattern", p.pattern());
        m.put("note", p.note());
        m.put("createdAt", DeviceAnswers.time(p.createdAt()));
        m.put("createdByName", p.createdByName());
        m.put("devices", p.devices());
        return m;
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> unreadable() {
        return DeviceAnswers.malformed();
    }
}
