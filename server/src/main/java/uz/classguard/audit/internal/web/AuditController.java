package uz.classguard.audit.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.audit.internal.AuditReading;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RequestNumber;

/**
 * {@code GET /api/v1/audit-events} (SRS §6.3, FR-AUD-003): filters {@code from}, {@code to} (ISO-8601 times),
 * {@code actor}, {@code action}, {@code target}, {@code cursor}, {@code limit}. An empty result is an empty list. A
 * wrong filter value gives 422 with the field.
 */
@RestController
class AuditController {

    private final AuditReading reading;

    AuditController(AuditReading reading) {
        this.reading = reading;
    }

    @GetMapping(path = "/api/v1/audit-events", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> list(@AuthenticationPrincipal ConsolePrincipal principal,
            @RequestParam(name = "from", required = false) String from,
            @RequestParam(name = "to", required = false) String to,
            @RequestParam(name = "actor", required = false) String actor,
            @RequestParam(name = "action", required = false) String action,
            @RequestParam(name = "target", required = false) String target,
            @RequestParam(name = "cursor", required = false) String cursor,
            @RequestParam(name = "limit", required = false) String limit,
            HttpServletRequest request) {
        AuditReading.Filter filter = new AuditReading.Filter(time(from, "from"), time(to, "to"), uuid(actor, "actor"),
                action, uuid(target, "target"), number(cursor, "cursor"),
                limit == null ? null : Math.toIntExact(number(limit, "limit")));
        AuditReading.Page page = reading.read(principal, filter, RequestNumber.current(), request.getRemoteAddr());
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("items", page.items().stream().map(AuditController::item).toList());
        answer.put("nextCursor", page.nextCursor() == null ? null : page.nextCursor().toString());
        answer.put("serverTime", Instant.now().toString());
        return ResponseEntity.ok(answer);
    }

    private static Map<String, Object> item(AuditReading.Entry e) {
        Map<String, Object> actor = new LinkedHashMap<>();
        actor.put("kind", e.actorKind());
        actor.put("id", e.actorId() == null ? null : e.actorId().toString());
        actor.put("name", e.actorName());
        Map<String, Object> target = new LinkedHashMap<>();
        target.put("kind", e.targetKind());
        target.put("id", e.targetId() == null ? null : e.targetId().toString());
        target.put("name", e.targetName());
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", e.id().toString());
        item.put("time", e.time().toString());
        item.put("actor", actor);
        item.put("action", e.action());
        item.put("target", target);
        item.put("result", e.result());
        item.put("address", e.address());
        item.put("chainValue", e.chainValue());
        return item;
    }

    private static Instant time(String value, String field) {
        if (value == null) {
            return null;
        }
        try {
            return Instant.parse(value);
        } catch (DateTimeParseException e) {
            throw new AuditReading.InvalidFilter(field);
        }
    }

    private static UUID uuid(String value, String field) {
        if (value == null) {
            return null;
        }
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            throw new AuditReading.InvalidFilter(field);
        }
    }

    private static Long number(String value, String field) {
        if (value == null) {
            return null;
        }
        try {
            long n = Long.parseLong(value);
            if (field.equals("limit") && (n < Integer.MIN_VALUE || n > Integer.MAX_VALUE)) {
                throw new AuditReading.InvalidFilter(field);
            }
            return n;
        } catch (NumberFormatException e) {
            throw new AuditReading.InvalidFilter(field);
        }
    }

    @ExceptionHandler(AuditReading.InvalidFilter.class)
    ResponseEntity<ApiError> invalid(AuditReading.InvalidFilter e) {
        return ResponseEntity.unprocessableContent().body(new ApiError("invalid_value", "Invalid value.", e.field(),
                RequestNumber.current()));
    }
}
