package uz.classguard.enrollment.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.CacheControl;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.enrollment.internal.EnrollmentInvalid;
import uz.classguard.enrollment.internal.EnrollmentTokens;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.ConsoleRequestLimit;
import uz.classguard.platform.api.RequestNumber;

/**
 * Enrollment-token routes (SRS §6.3, FR-DEV-001). The value of a token appears only in the answer to its creation,
 * with {@code Cache-Control: no-store}; it is never in a list, an error, a log line or an audit record. Answers: 201
 * with the new tokens; 404 for an unknown or foreign token (the same answer); 409 {@code state_conflict} with field
 * {@code count} above 200 open tokens or field {@code used} for a used token; 422 {@code invalid_value} with the
 * field; 400 {@code malformed}; 429 {@code limit_reached} with {@code Retry-After} above the general console limit
 * (D-159). A used token names its device ({@code deviceId}). {@code agentAddress} of SRS §6.3 is not returned
 * (D-161 open).
 */
@RestController
class EnrollmentTokenController {

    record CreateBody(Integer count, String label) {
    }

    private final EnrollmentTokens tokens;
    private final ConsoleRequestLimit limit;

    EnrollmentTokenController(EnrollmentTokens tokens, ConsoleRequestLimit limit) {
        this.tokens = tokens;
        this.limit = limit;
    }

    /** D-159: the general console limit (300 per user and minute); 429 with the waiting time. */
    private ResponseEntity<?> limited(ConsolePrincipal principal) {
        java.util.Optional<java.time.Duration> wait = limit.admit(principal == null ? null : principal.actor());
        return wait.map(w -> ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(org.springframework.http.HttpHeaders.RETRY_AFTER, Long.toString(Math.max(1, w.toSeconds())))
                .body((Object) ApiError.of("limit_reached", "Too many requests. Try again later."))).orElse(null);
    }

    @GetMapping(path = "/api/v1/enrollment-tokens", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> list(@AuthenticationPrincipal ConsolePrincipal principal,
            @RequestParam(name = "state", required = false) String state,
            @RequestParam(name = "cursor", required = false) String cursor,
            @RequestParam(name = "limit", required = false) String limit) {
        ResponseEntity<?> refused = limited(principal);
        if (refused != null) {
            return refused;
        }
        Integer size;
        try {
            size = limit == null ? null : Integer.valueOf(limit);
        } catch (NumberFormatException e) {
            return invalid("limit");
        }
        EnrollmentTokens.Page page = tokens.list(principal, state, cursor, size);
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("items", page.items().stream().map(EnrollmentTokenController::listed).toList());
        answer.put("nextCursor", page.nextCursor());
        answer.put("serverTime", Instant.now().toString());
        return ResponseEntity.ok(answer);
    }

    @PostMapping(path = "/api/v1/enrollment-tokens", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> create(@RequestBody CreateBody body, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        ResponseEntity<?> refused = limited(principal);
        if (refused != null) {
            return refused;
        }
        if (body == null) {
            return malformed();
        }
        EnrollmentTokens.Result result = tokens.create(principal, body.count(), body.label(),
                RequestNumber.current(), request.getRemoteAddr());
        if (result instanceof EnrollmentTokens.Result.Made made) {
            Map<String, Object> answer = new LinkedHashMap<>();
            answer.put("tokens", made.tokens().stream().map(t -> {
                Map<String, Object> token = new LinkedHashMap<>();
                token.put("id", t.id().toString());
                token.put("token", t.token());
                token.put("label", t.label());
                token.put("expiresAt", t.expiresAt().toString());
                return token;
            }).toList());
            return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(answer);
        }
        return answer(result);
    }

    @DeleteMapping(path = "/api/v1/enrollment-tokens/{id}")
    ResponseEntity<?> cancel(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        ResponseEntity<?> refused = limited(principal);
        if (refused != null) {
            return refused;
        }
        UUID token = uuid(id);
        if (token == null) {
            return notFound();
        }
        return answer(tokens.cancel(principal, token, RequestNumber.current(), request.getRemoteAddr()));
    }

    private static ResponseEntity<?> answer(EnrollmentTokens.Result result) {
        return switch (result) {
            case EnrollmentTokens.Result.Made m -> throw new IllegalStateException("answered by create");
            case EnrollmentTokens.Result.Cancelled c -> ResponseEntity.noContent().build();
            case EnrollmentTokens.Result.NotFound n -> notFound();
            case EnrollmentTokens.Result.TooManyOpen t -> conflict("At most " + EnrollmentTokens.MAX_OPEN
                    + " tokens can be open; " + t.open() + " are open now.", "count");
            case EnrollmentTokens.Result.StateConflict c -> conflict("used".equals(c.reason())
                    ? "The token was already used and cannot be cancelled." : "State conflict.", c.reason());
        };
    }

    private static Map<String, Object> listed(EnrollmentTokens.Listed t) {
        Map<String, Object> token = new LinkedHashMap<>();
        token.put("id", t.id().toString());
        token.put("label", t.label());
        token.put("state", t.state());
        token.put("createdAt", t.createdAt().toString());
        token.put("createdByName", t.createdByName());
        token.put("expiresAt", t.expiresAt().toString());
        token.put("cancelledAt", t.cancelledAt() == null ? null : t.cancelledAt().toString());
        token.put("cancelledByName", t.cancelledByName());
        token.put("usedAt", t.usedAt() == null ? null : t.usedAt().toString());
        token.put("deviceId", t.deviceId() == null ? null : t.deviceId().toString());
        return token;
    }

    private static UUID uuid(String value) {
        try {
            UUID id = UUID.fromString(value);
            return id.toString().equals(value.toLowerCase(java.util.Locale.ROOT)) ? id : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static ResponseEntity<?> notFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiError.of("not_found", "Not found."));
    }

    private static ResponseEntity<?> conflict(String message, String field) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new ApiError("state_conflict", message, field,
                RequestNumber.current()));
    }

    private static ResponseEntity<ApiError> invalid(String field) {
        return ResponseEntity.unprocessableContent().body(new ApiError("invalid_value", "Invalid value.", field,
                RequestNumber.current()));
    }

    private static ResponseEntity<ApiError> malformed() {
        return ResponseEntity.badRequest().body(ApiError.of("malformed", "Malformed request."));
    }

    @ExceptionHandler(EnrollmentInvalid.class)
    ResponseEntity<ApiError> invalidInput(EnrollmentInvalid e) {
        return invalid(e.field());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> unreadable() {
        return malformed();
    }
}
