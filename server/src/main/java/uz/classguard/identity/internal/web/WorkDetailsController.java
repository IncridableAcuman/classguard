package uz.classguard.identity.internal.web;

import jakarta.servlet.http.HttpServletRequest;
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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.identity.internal.users.WorkDetails;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RequestNumber;

/**
 * Work details (map 4.12, D-194): {@code GET/PUT /api/v1/me/details} for the own account, {@code GET/PUT
 * /api/v1/users/{id}/details} for a user the actor reaches (user.manage, D-187; the PUT with {@code revision}). An empty
 * or missing field clears it. 422 {@code invalid_value} for a wrong value, 404 for an unknown or unreached user, 403
 * {@code permission_missing} for a user beyond the actor's permissions, 409 {@code old_revision}.
 */
@RestController
class WorkDetailsController {

    record DetailsBody(String jobTitle, String workPhone, Long revision) {
    }

    private final WorkDetails details;

    WorkDetailsController(WorkDetails details) {
        this.details = details;
    }

    @GetMapping(path = "/api/v1/me/details", produces = MediaType.APPLICATION_JSON_VALUE)
    Map<String, Object> own(@AuthenticationPrincipal ConsolePrincipal principal) {
        return answer(details.own(principal));
    }

    @PutMapping(path = "/api/v1/me/details", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> changeOwn(@RequestBody DetailsBody body, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        if (body == null) {
            return malformed();
        }
        return result(details.changeOwn(principal, body.jobTitle(), body.workPhone(), RequestNumber.current(),
                request.getRemoteAddr()));
    }

    @GetMapping(path = "/api/v1/users/{id}/details", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> of(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal) {
        UUID user = uuid(id);
        if (user == null) {
            return notFound();
        }
        return details.of(principal, user).<ResponseEntity<?>>map(d -> ResponseEntity.ok(answer(d)))
                .orElseGet(WorkDetailsController::notFound);
    }

    @PutMapping(path = "/api/v1/users/{id}/details", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> changeOf(@PathVariable("id") String id, @RequestBody DetailsBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID user = uuid(id);
        if (user == null) {
            return notFound();
        }
        if (body == null) {
            return malformed();
        }
        return result(details.changeOf(principal, user, body.jobTitle(), body.workPhone(), body.revision(),
                RequestNumber.current(), request.getRemoteAddr()));
    }

    private static ResponseEntity<?> result(WorkDetails.Change change) {
        return switch (change) {
            case WorkDetails.Change.Changed c -> ResponseEntity.ok(answer(c.details()));
            case WorkDetails.Change.NotFound n -> notFound();
            case WorkDetails.Change.OldRevision o -> ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(new ApiError("old_revision", "Changed by someone else.", "revision",
                            RequestNumber.current()));
            case WorkDetails.Change.NotPermitted p -> ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(new ApiError("permission_missing", "Beyond your own permissions or scope.", null,
                            RequestNumber.current()));
        };
    }

    private static Map<String, Object> answer(WorkDetails.Details d) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("jobTitle", d.jobTitle());
        item.put("workPhone", d.workPhone());
        item.put("revision", d.revision());
        return item;
    }

    private static UUID uuid(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    @ExceptionHandler(InvalidInput.class)
    ResponseEntity<ApiError> invalidInput(InvalidInput e) {
        return ResponseEntity.unprocessableContent().body(new ApiError("invalid_value", "Invalid value.", e.field(),
                RequestNumber.current()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> unreadable() {
        return malformed();
    }

    private static ResponseEntity<ApiError> malformed() {
        return ResponseEntity.badRequest().body(ApiError.of("malformed", "Malformed request."));
    }

    private static ResponseEntity<ApiError> notFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiError.of("not_found", "Not found."));
    }
}
