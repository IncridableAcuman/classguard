package uz.classguard.identity.internal.web;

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
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.identity.internal.users.UserAdministration;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.organization.api.Invitations;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RequestNumber;

/**
 * User and invitation routes (SRS §6.2, FR-ORG-002, FR-ORG-003). Session, {@code user.manage} and "V" are checked
 * before a handler runs ({@link UserRoutes}); the organization always comes from the session (FR-ORG-004).
 * <ul>
 * <li>{@code GET /api/v1/users}: one page of the own organization's users.</li>
 * <li>{@code PATCH /api/v1/users/{id}}: role or state with {@code revision}; 404, 409 {@code old_revision}, 409
 * {@code state_conflict} for the last active owner.</li>
 * <li>{@code POST /api/v1/invitations}: 201 with {@code id}, the link (once) and {@code expiresAt}; 409
 * {@code already_exists} for an address already active in this organization.</li>
 * <li>{@code DELETE /api/v1/invitations/{id}}: 204; 404; 409 {@code state_conflict} when no longer open.</li>
 * <li>{@code POST /api/v1/invitations/accept}: link, name and password; {@code nextStep} {@code register_factor};
 * 401 {@code link_refused} for every unusable link; 422 for a name or a password that FR-ORG-002/3 refuses.</li>
 * </ul>
 */
@RestController
class UserController {

    record ChangeBody(String role, String state, Long revision) {
    }

    record InviteBody(String email, String role) {
        @Override
        public String toString() {
            return "InviteBody[values hidden]";
        }
    }

    record AcceptBody(String token, String name, String password) {
        @Override
        public String toString() {
            return "AcceptBody[values hidden]";
        }
    }

    private final UserAdministration users;

    UserController(UserAdministration users) {
        this.users = users;
    }

    @GetMapping(path = "/api/v1/users", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> list(@AuthenticationPrincipal ConsolePrincipal principal,
            @RequestParam(name = "cursor", required = false) String cursor,
            @RequestParam(name = "limit", required = false) String limit) {
        UUID after;
        Integer size;
        try {
            after = cursor == null ? null : UUID.fromString(cursor);
        } catch (IllegalArgumentException e) {
            return invalid("cursor");
        }
        try {
            size = limit == null ? null : Integer.valueOf(limit);
        } catch (NumberFormatException e) {
            return invalid("limit");
        }
        UserAdministration.Page page = users.list(principal, after, size);
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("items", page.items().stream().map(UserController::user).toList());
        answer.put("nextCursor", page.nextCursor() == null ? null : page.nextCursor().toString());
        answer.put("serverTime", Instant.now().toString());
        return ResponseEntity.ok(answer);
    }

    @PatchMapping(path = "/api/v1/users/{id}", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> change(@PathVariable("id") String id, @RequestBody ChangeBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID user = uuid(id);
        if (user == null) {
            return notFound();
        }
        if (body == null) {
            return malformed();
        }
        return switch (users.change(principal, user, body.role(), body.state(), body.revision(),
                RequestNumber.current(), request.getRemoteAddr())) {
            case UserAdministration.Change.Changed changed -> ResponseEntity.ok(user(changed.user()));
            case UserAdministration.Change.NotFound n -> notFound();
            case UserAdministration.Change.OldRevision o -> conflict("old_revision", "Changed by someone else.",
                    "revision");
            case UserAdministration.Change.LastOwner l -> conflict("state_conflict",
                    "The last active owner cannot be removed.", null);
        };
    }

    @PostMapping(path = "/api/v1/invitations", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> invite(@RequestBody InviteBody body, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        if (body == null) {
            return malformed();
        }
        return switch (users.invite(principal, body.email(), body.role(), RequestNumber.current(),
                request.getRemoteAddr())) {
            case UserAdministration.Invitation.Invited invited -> {
                Map<String, Object> answer = new LinkedHashMap<>();
                answer.put("id", invited.issued().id().toString());
                answer.put("link", "https://localhost:" + request.getLocalPort() + "/invitation#"
                        + invited.issued().token().reveal());
                answer.put("expiresAt", invited.issued().expiresAt().toString());
                yield ResponseEntity.status(HttpStatus.CREATED).body(answer);
            }
            case UserAdministration.Invitation.AlreadyActive a -> conflict("already_exists",
                    "Address already active.", "email");
        };
    }

    @DeleteMapping(path = "/api/v1/invitations/{id}")
    ResponseEntity<?> cancel(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        UUID invitation = uuid(id);
        if (invitation == null) {
            return notFound();
        }
        Invitations.Cancellation result = users.cancelInvitation(principal, invitation, RequestNumber.current(),
                request.getRemoteAddr());
        return switch (result) {
            case CANCELLED -> ResponseEntity.noContent().build();
            case NOT_FOUND -> notFound();
            case NOT_OPEN -> conflict("state_conflict", "Invitation no longer open.", null);
        };
    }

    @PostMapping(path = "/api/v1/invitations/accept", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> accept(@RequestBody AcceptBody body, HttpServletRequest request) {
        if (body == null) {
            return malformed();
        }
        return switch (users.accept(body.token(), body.name(), body.password(), RequestNumber.current(),
                request.getRemoteAddr())) {
            case UserAdministration.Acceptance.Accepted a -> ResponseEntity.ok(Map.of("nextStep", "register_factor"));
            case UserAdministration.Acceptance.LinkRefused r -> ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiError.of("link_refused", "Link refused."));
            case UserAdministration.Acceptance.AlreadyExists e -> conflict("already_exists",
                    "Account already exists.", null);
            case UserAdministration.Acceptance.Busy b -> ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .header("Retry-After", "5").body(ApiError.of("overloaded", "Service unavailable."));
        };
    }

    private static Map<String, Object> user(UserAdministration.UserView u) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", u.id().toString());
        item.put("name", u.name());
        item.put("email", u.email());
        item.put("role", u.role());
        item.put("state", u.state());
        item.put("revision", u.revision());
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
        return invalid(e.field());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> unreadable() {
        return malformed();
    }

    private static ResponseEntity<ApiError> invalid(String field) {
        return ResponseEntity.unprocessableContent().body(new ApiError("invalid_value", "Invalid value.", field,
                RequestNumber.current()));
    }

    private static ResponseEntity<ApiError> conflict(String code, String message, String field) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new ApiError(code, message, field,
                RequestNumber.current()));
    }

    private static ResponseEntity<ApiError> malformed() {
        return ResponseEntity.badRequest().body(ApiError.of("malformed", "Malformed request."));
    }

    private static ResponseEntity<ApiError> notFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiError.of("not_found", "Not found."));
    }
}
