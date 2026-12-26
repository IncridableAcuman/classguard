package uz.classguard.audit.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.audit.internal.SecurityIncidents;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RequestNumber;

/**
 * Security incidents (device map 13.15).
 * <ul>
 * <li>{@code GET /api/v1/security-incidents?state=}: {@code items} (newest first, at most 200) and {@code unresolved};
 * {@code state} is open, investigating, closed or unresolved.</li>
 * <li>{@code POST}: {@code title}, {@code description}, {@code severity} (default medium), {@code sourceEventId}; 201
 * with the incident.</li>
 * <li>{@code GET /{id}}: the incident with its {@code notes}.</li>
 * <li>{@code PATCH /{id}}: {@code state} and/or {@code severity} with the {@code revision} read; 409
 * {@code revision_conflict}.</li>
 * <li>{@code POST /{id}/notes}: {@code text}; 201 with the incident.</li>
 * </ul>
 */
@RestController
class IncidentController {

    record OpenBody(String title, String description, String severity, String sourceEventId) {
    }

    record ChangeBody(String state, String severity, Long revision) {
    }

    record NoteBody(String text) {
    }

    private final SecurityIncidents incidents;

    IncidentController(SecurityIncidents incidents) {
        this.incidents = incidents;
    }

    @GetMapping(path = "/api/v1/security-incidents", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> list(@AuthenticationPrincipal ConsolePrincipal principal,
            @RequestParam(name = "state", required = false) String state) {
        return incidents.list(principal, state).<ResponseEntity<?>>map(l -> {
            Map<String, Object> answer = new LinkedHashMap<>();
            answer.put("items", l.items().stream().map(IncidentController::incident).toList());
            answer.put("unresolved", l.unresolved());
            return ResponseEntity.ok(answer);
        }).orElseGet(() -> invalid("state"));
    }

    @GetMapping(path = "/api/v1/security-incidents/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> get(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal) {
        UUID incident = uuid(id);
        if (incident == null) {
            return notFound();
        }
        return incidents.get(principal, incident).<ResponseEntity<?>>map(d -> ResponseEntity.ok(detail(d)))
                .orElseGet(IncidentController::notFound);
    }

    @PostMapping(path = "/api/v1/security-incidents", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> open(@RequestBody OpenBody body, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        if (body == null) {
            return malformed();
        }
        UUID source = null;
        if (body.sourceEventId() != null) {
            source = uuid(body.sourceEventId());
            if (source == null) {
                return invalid("sourceEventId");
            }
        }
        return answer(incidents.open(principal, body.title(), body.description(), body.severity(), source,
                RequestNumber.current(), request.getRemoteAddr()), HttpStatus.CREATED);
    }

    @PatchMapping(path = "/api/v1/security-incidents/{id}", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> change(@PathVariable("id") String id, @RequestBody ChangeBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID incident = uuid(id);
        if (incident == null) {
            return notFound();
        }
        if (body == null) {
            return malformed();
        }
        if (body.revision() == null) {
            return invalid("revision");
        }
        return answer(incidents.change(principal, incident, body.state(), body.severity(), body.revision(),
                RequestNumber.current(), request.getRemoteAddr()), HttpStatus.OK);
    }

    @PostMapping(path = "/api/v1/security-incidents/{id}/notes", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> note(@PathVariable("id") String id, @RequestBody NoteBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID incident = uuid(id);
        if (incident == null) {
            return notFound();
        }
        if (body == null) {
            return malformed();
        }
        return answer(incidents.addNote(principal, incident, body.text(), RequestNumber.current(),
                request.getRemoteAddr()), HttpStatus.CREATED);
    }

    private static ResponseEntity<?> answer(SecurityIncidents.Result result, HttpStatus success) {
        return switch (result) {
            case SecurityIncidents.Result.Done d -> ResponseEntity.status(success).body(detail(d.detail()));
            case SecurityIncidents.Result.NotFound n -> notFound();
            case SecurityIncidents.Result.Stale s -> ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(new ApiError("revision_conflict", "Changed by someone else.", "revision",
                            RequestNumber.current()));
            case SecurityIncidents.Result.Invalid i -> invalid(i.field());
        };
    }

    private static Map<String, Object> detail(SecurityIncidents.Detail d) {
        Map<String, Object> m = incident(d.incident());
        m.put("notes", d.notes().stream().map(n -> {
            Map<String, Object> note = new LinkedHashMap<>();
            note.put("id", n.id().toString());
            note.put("writtenAt", n.writtenAt().toString());
            note.put("authorName", n.authorName());
            note.put("text", n.text());
            return note;
        }).toList());
        return m;
    }

    private static Map<String, Object> incident(SecurityIncidents.Incident i) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", i.id().toString());
        m.put("title", i.title());
        m.put("description", i.description());
        m.put("severity", i.severity());
        m.put("state", i.state());
        m.put("sourceEventId", i.sourceEventId() == null ? null : i.sourceEventId().toString());
        m.put("sourceAction", i.sourceAction());
        m.put("sourceTime", time(i.sourceTime()));
        m.put("openedAt", time(i.openedAt()));
        m.put("openedByName", i.openedByName());
        m.put("changedAt", time(i.changedAt()));
        m.put("changedByName", i.changedByName());
        m.put("closedAt", time(i.closedAt()));
        m.put("revision", i.revision());
        return m;
    }

    private static String time(Instant t) {
        return t == null ? null : t.toString();
    }

    private static UUID uuid(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> unreadable() {
        return malformed();
    }

    private static ResponseEntity<ApiError> invalid(String field) {
        return ResponseEntity.unprocessableContent().body(new ApiError("invalid_value", "Invalid value.", field,
                RequestNumber.current()));
    }

    private static ResponseEntity<ApiError> malformed() {
        return ResponseEntity.badRequest().body(ApiError.of("malformed", "Malformed request."));
    }

    private static ResponseEntity<ApiError> notFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiError.of("not_found", "Not found."));
    }
}
