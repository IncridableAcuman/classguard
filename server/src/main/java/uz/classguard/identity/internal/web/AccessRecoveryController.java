package uz.classguard.identity.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.identity.internal.recovery.AccessRecoveries;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RequestNumber;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;

/**
 * Access recovery by the Platform Operator (FR-IAM-006, map 1.11, D-247):
 * <ul>
 * <li>{@code GET /api/v1/organizations/{id}/access-recovery} (operator): the recovery contact, from when it may be
 * used, and the recoveries.</li>
 * <li>{@code POST /api/v1/organizations/{id}/access-recovery} {@code {ownerEmail, lost, contactNote}} (operator, with a
 * fresh second factor): 201 {@code {id, code, earliestCompletion, waitHours}}, the code shown once; 409
 * {@code recovery_contact_missing}, {@code recovery_contact_too_new} (with {@code usableFrom}) or
 * {@code recovery_open}; 422 {@code not_an_owner}.</li>
 * <li>{@code GET /api/v1/access-recoveries} (owner): open recoveries and those of the last 30 days.</li>
 * <li>{@code DELETE /api/v1/access-recoveries/{id}} (owner): stops it, 204; 409 {@code not_open}.</li>
 * </ul>
 */
@RestController
class AccessRecoveryController {

    /** {@link #toString()} shows nothing (personal data). */
    record StartBody(String ownerEmail, String lost, String contactNote) {
        @Override
        public String toString() {
            return "StartBody[values hidden]";
        }
    }

    private final AccessRecoveries recoveries;

    AccessRecoveryController(AccessRecoveries recoveries) {
        this.recoveries = recoveries;
    }

    @GetMapping(path = "/api/v1/organizations/{id}/access-recovery", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> overview(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal) {
        UUID organization = parse(id);
        if (organization == null) {
            return notFound();
        }
        return recoveries.overview(principal, organization).<ResponseEntity<?>>map(o -> {
            Map<String, Object> answer = new LinkedHashMap<>();
            answer.put("contact", o.contact());
            answer.put("contactUsableFrom", o.contactUsableFrom() == null ? null : o.contactUsableFrom().toString());
            answer.put("items", o.recoveries().stream().map(AccessRecoveryController::item).toList());
            return ResponseEntity.ok(answer);
        }).orElseGet(AccessRecoveryController::notFound);
    }

    @PostMapping(path = "/api/v1/organizations/{id}/access-recovery", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> start(@PathVariable("id") String id, @RequestBody StartBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID organization = parse(id);
        if (organization == null) {
            return notFound();
        }
        if (body == null) {
            return ResponseEntity.badRequest().body(ApiError.of("malformed", "Malformed request."));
        }
        return switch (recoveries.start(principal, organization, body.ownerEmail(), body.lost(), body.contactNote(),
                RequestNumber.current(), request.getRemoteAddr())) {
            case AccessRecoveries.Start.Started s -> {
                Map<String, Object> answer = new LinkedHashMap<>();
                answer.put("id", s.id().toString());
                answer.put("code", s.code());
                answer.put("earliestCompletion", s.earliestCompletion().toString());
                answer.put("waitHours", s.waitHours());
                yield ResponseEntity.status(HttpStatus.CREATED).header("Cache-Control", "no-store").body(answer);
            }
            case AccessRecoveries.Start.NotFound n -> notFound();
            case AccessRecoveries.Start.ContactMissing c -> error(HttpStatus.CONFLICT, "recovery_contact_missing",
                    "The organization has no recovery contact.", null);
            case AccessRecoveries.Start.ContactTooNew c -> {
                Map<String, Object> answer = new LinkedHashMap<>();
                answer.put("code", "recovery_contact_too_new");
                answer.put("message", "The recovery contact was changed less than 7 days ago.");
                answer.put("field", null);
                answer.put("requestId", RequestNumber.current());
                answer.put("usableFrom", c.usableFrom().toString());
                yield ResponseEntity.status(HttpStatus.CONFLICT).body(answer);
            }
            case AccessRecoveries.Start.NotAnOwner o -> error(HttpStatus.UNPROCESSABLE_CONTENT, "not_an_owner",
                    "No active owner of the organization has this address.", "ownerEmail");
            case AccessRecoveries.Start.AlreadyOpen a -> error(HttpStatus.CONFLICT, "recovery_open",
                    "An access recovery of this owner is already open.", null);
        };
    }

    @GetMapping(path = "/api/v1/access-recoveries", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> list(@AuthenticationPrincipal ConsolePrincipal principal) {
        return ResponseEntity.ok(Map.of("items",
                recoveries.recoveries(principal).stream().map(AccessRecoveryController::item).toList()));
    }

    @DeleteMapping(path = "/api/v1/access-recoveries/{id}")
    ResponseEntity<?> stop(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        UUID recovery = parse(id);
        if (recovery == null) {
            return notFound();
        }
        return switch (recoveries.stop(principal, recovery, RequestNumber.current(), request.getRemoteAddr())) {
            case AccessRecoveries.Stop.Stopped s -> ResponseEntity.noContent().build();
            case AccessRecoveries.Stop.NotOpen n -> error(HttpStatus.CONFLICT, "not_open",
                    "The recovery is no longer open.", null);
            case AccessRecoveries.Stop.NotFound n -> notFound();
        };
    }

    private static Map<String, Object> item(AccessRecoveries.Recovery r) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", r.id().toString());
        item.put("ownerEmail", r.ownerEmail());
        item.put("lost", r.lost());
        item.put("state", r.state());
        item.put("startedAt", r.startedAt().toString());
        item.put("earliestCompletion", r.earliestCompletion().toString());
        item.put("waitHours", r.waitHours());
        item.put("startedByName", r.startedByName());
        item.put("contact", r.contact());
        item.put("contactNote", r.contactNote());
        item.put("finishedAt", r.finishedAt() == null ? null : r.finishedAt().toString());
        item.put("finishedByName", r.finishedByName());
        return item;
    }

    private static UUID parse(String id) {
        try {
            return UUID.fromString(id);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static ResponseEntity<?> error(HttpStatus status, String code, String message, String field) {
        return ResponseEntity.status(status).body(new ApiError(code, message, field, RequestNumber.current()));
    }

    private static ResponseEntity<?> notFound() {
        return error(HttpStatus.NOT_FOUND, "not_found", "Not found.", null);
    }

    @ExceptionHandler(InvalidInput.class)
    ResponseEntity<ApiError> invalidInput(InvalidInput e) {
        return ResponseEntity.unprocessableContent().body(new ApiError("invalid_value", "Invalid value.", e.field(),
                RequestNumber.current()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> unreadable() {
        return ResponseEntity.badRequest().body(ApiError.of("malformed", "Malformed request."));
    }

    @Component
    static class Routes implements RouteRules {
        @Override
        public List<RouteRule> rules() {
            return List.of(
                    RouteRule.permission("GET", "/api/v1/organizations/{id}/access-recovery", "org.manage"),
                    RouteRule.verified("POST", "/api/v1/organizations/{id}/access-recovery", "org.manage"),
                    RouteRule.permission("GET", "/api/v1/access-recoveries", "organization.manage")
                            .wholeOrganization(),
                    RouteRule.permission("DELETE", "/api/v1/access-recoveries/{id}", "organization.manage")
                            .wholeOrganization());
        }
    }
}
