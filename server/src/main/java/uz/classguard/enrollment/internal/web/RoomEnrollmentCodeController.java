package uz.classguard.enrollment.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Locale;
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
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.enrollment.internal.EnrollmentInvalid;
import uz.classguard.enrollment.internal.RoomEnrollmentCodes;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RequestNumber;

/**
 * Room enrollment code routes (C-7, D-176). The value appears only in the answer to its creation, with
 * {@code Cache-Control: no-store}, together with the installer command lines that carry it; never in a list, an error,
 * a log line or a record. Answers: 201 with the new code; 200 list; 204 cancelled; 404 for an unknown room or code or
 * one outside the scope (the same answer); 409 {@code state_conflict} field {@code count} above 200 open codes; 422
 * {@code invalid_value} with the field; 400 {@code malformed}.
 */
@RestController
class RoomEnrollmentCodeController {

    record CreateBody(Integer maxUses, String label) {
    }

    private final RoomEnrollmentCodes codes;

    RoomEnrollmentCodeController(RoomEnrollmentCodes codes) {
        this.codes = codes;
    }

    @GetMapping(path = "/api/v1/rooms/{id}/enrollment-codes", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> list(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal) {
        UUID room = uuid(id);
        if (room == null) {
            return notFound();
        }
        RoomEnrollmentCodes.Result result = codes.list(principal, room);
        if (result instanceof RoomEnrollmentCodes.Result.Listing listing) {
            Map<String, Object> answer = new LinkedHashMap<>();
            answer.put("items", listing.items().stream().map(RoomEnrollmentCodeController::listed).toList());
            answer.put("serverTime", Instant.now().toString());
            return ResponseEntity.ok(answer);
        }
        return answer(result);
    }

    @PostMapping(path = "/api/v1/rooms/{id}/enrollment-codes", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> create(@PathVariable("id") String id, @RequestBody CreateBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID room = uuid(id);
        if (room == null) {
            return notFound();
        }
        if (body == null) {
            return malformed();
        }
        RoomEnrollmentCodes.Result result = codes.create(principal, room, body.maxUses(), body.label(),
                RequestNumber.current(), request.getRemoteAddr());
        if (result instanceof RoomEnrollmentCodes.Result.Made made) {
            RoomEnrollmentCodes.Created c = made.code();
            Map<String, Object> answer = new LinkedHashMap<>();
            answer.put("id", c.id().toString());
            answer.put("roomId", c.roomId().toString());
            answer.put("code", c.code());
            answer.put("label", c.label());
            answer.put("maxUses", c.maxUses());
            answer.put("expiresAt", c.expiresAt().toString());
            return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(answer);
        }
        return answer(result);
    }

    @DeleteMapping(path = "/api/v1/room-enrollment-codes/{id}")
    ResponseEntity<?> cancel(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        UUID code = uuid(id);
        if (code == null) {
            return notFound();
        }
        return answer(codes.cancel(principal, code, RequestNumber.current(), request.getRemoteAddr()));
    }

    private static ResponseEntity<?> answer(RoomEnrollmentCodes.Result result) {
        return switch (result) {
            case RoomEnrollmentCodes.Result.Made m -> throw new IllegalStateException("answered by create");
            case RoomEnrollmentCodes.Result.Listing l -> throw new IllegalStateException("answered by list");
            case RoomEnrollmentCodes.Result.Cancelled c -> ResponseEntity.noContent().build();
            case RoomEnrollmentCodes.Result.NotFound n -> notFound();
            case RoomEnrollmentCodes.Result.TooManyOpen t -> ResponseEntity.status(HttpStatus.CONFLICT).body(
                    new ApiError("state_conflict", "At most " + RoomEnrollmentCodes.MAX_OPEN
                            + " room codes can be open; " + t.open() + " are open now.", "count",
                            RequestNumber.current()));
        };
    }

    private static Map<String, Object> listed(RoomEnrollmentCodes.Listed c) {
        Map<String, Object> code = new LinkedHashMap<>();
        code.put("id", c.id().toString());
        code.put("roomId", c.roomId().toString());
        code.put("label", c.label());
        code.put("state", c.state());
        code.put("maxUses", c.maxUses());
        code.put("useCount", c.useCount());
        code.put("createdAt", c.createdAt().toString());
        code.put("createdByName", c.createdByName());
        code.put("expiresAt", c.expiresAt().toString());
        code.put("cancelledAt", c.cancelledAt() == null ? null : c.cancelledAt().toString());
        code.put("cancelledByName", c.cancelledByName());
        code.put("lastUsedAt", c.lastUsedAt() == null ? null : c.lastUsedAt().toString());
        return code;
    }

    private static UUID uuid(String value) {
        try {
            UUID id = UUID.fromString(value);
            return id.toString().equals(value.toLowerCase(Locale.ROOT)) ? id : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static ResponseEntity<?> notFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiError.of("not_found", "Not found."));
    }

    private static ResponseEntity<ApiError> malformed() {
        return ResponseEntity.badRequest().body(ApiError.of("malformed", "Malformed request."));
    }

    @ExceptionHandler(EnrollmentInvalid.class)
    ResponseEntity<ApiError> invalidInput(EnrollmentInvalid e) {
        return ResponseEntity.unprocessableContent().body(new ApiError("invalid_value", "Invalid value.", e.field(),
                RequestNumber.current()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> unreadable() {
        return malformed();
    }
}
