package uz.classguard.identity.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
import uz.classguard.identity.internal.users.UserAdministration;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RequestNumber;

/**
 * User routes (SRS §6.2, FR-ORG-003; accounts by the administrator with a one-time password, PO decision
 * 2026-12-26, in place of invitation links). Session, {@code user.manage} and "V" are checked before a handler runs
 * ({@link UserRoutes}); the organization always comes from the session (FR-ORG-004).
 * <ul>
 * <li>{@code GET /api/v1/users}: one page of the own organization's users.</li>
 * <li>{@code PATCH /api/v1/users/{id}}: role or state with {@code revision}; 404, 409 {@code old_revision}, 409
 * {@code state_conflict} for the last active owner.</li>
 * <li>{@code POST /api/v1/users}: e-mail, name, role and scope; 201 with the user and the one-time password (once);
 * 409 {@code already_exists} for an address that has an account in this organization.</li>
 * <li>Delegation (D-187): the list holds only users within the reader's scope, each with {@code manageable}; a
 * change or a new account beyond the actor's own permissions or scope answers 403 {@code permission_missing}; a user
 * outside the actor's scope is not found (404).</li>
 * </ul>
 */
@RestController
class UserController {

    /** A scope in a request: {@code organizationWide}, or lists of branch and room identities (D-186). */
    record ScopeBody(Boolean organizationWide, List<String> branches, List<String> rooms) {
    }

    record ChangeBody(String role, String customRoleId, String state, ScopeBody scope, Long revision) {
    }

    record CreateBody(String email, String name, String role, String customRoleId, ScopeBody scope) {
        @Override
        public String toString() {
            return "CreateBody[values hidden]";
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
        UserAdministration.ChangeRequest change = new UserAdministration.ChangeRequest(body.role(),
                optionalUuid(body.customRoleId(), "customRoleId"), body.state(), scope(body.scope()), body.revision());
        return switch (users.change(principal, user, change, RequestNumber.current(), request.getRemoteAddr())) {
            case UserAdministration.Change.Changed changed -> ResponseEntity.ok(user(changed.user()));
            case UserAdministration.Change.NotFound n -> notFound();
            case UserAdministration.Change.OldRevision o -> conflict("old_revision", "Changed by someone else.",
                    "revision");
            case UserAdministration.Change.LastOwner l -> conflict("state_conflict",
                    "The last active owner cannot be removed.", null);
            case UserAdministration.Change.NotPermitted n -> beyondReach();
        };
    }

    /**
     * {@code POST /api/v1/users} (PO decision 2026-12-26): 201 with the user and the one-time password, shown once
     * ({@code Cache-Control: no-store}); 409 {@code already_exists}; 403 beyond the actor's reach; 422 per field.
     */
    @PostMapping(path = "/api/v1/users", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> create(@RequestBody CreateBody body, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        if (body == null) {
            return malformed();
        }
        return switch (users.create(principal, body.email(), body.name(), body.role(),
                optionalUuid(body.customRoleId(), "customRoleId"), scope(body.scope()), RequestNumber.current(),
                request.getRemoteAddr())) {
            case UserAdministration.Creation.Created created -> {
                Map<String, Object> answer = new LinkedHashMap<>();
                answer.put("user", user(created.user()));
                answer.put("temporaryPassword", created.temporaryPassword());
                yield ResponseEntity.status(HttpStatus.CREATED)
                        .header(org.springframework.http.HttpHeaders.CACHE_CONTROL, "no-store").body(answer);
            }
            case UserAdministration.Creation.AlreadyExists a -> conflict("already_exists",
                    "An account with this address exists.", "email");
            case UserAdministration.Creation.NotPermitted n -> beyondReach();
            case UserAdministration.Creation.Busy b -> ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .header("Retry-After", "5").body(ApiError.of("overloaded", "Service unavailable."));
        };
    }

    private static Map<String, Object> user(UserAdministration.UserView u) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", u.id().toString());
        item.put("name", u.name());
        item.put("email", u.email());
        item.put("role", u.role());
        item.put("customRoleId", u.customRoleId() == null ? null : u.customRoleId().toString());
        item.put("customRoleName", u.customRoleName());
        item.put("scope", scope(u.scope()));
        item.put("state", u.state());
        item.put("revision", u.revision());
        item.put("manageable", u.manageable());
        // D-243: whether the user confirmed the e-mail address with a code.
        item.put("emailVerified", u.emailVerified());
        return item;
    }

    static Map<String, Object> scope(UserAdministration.ScopeView v) {
        Map<String, Object> scope = new LinkedHashMap<>();
        scope.put("organizationWide", v.organizationWide());
        scope.put("branches", v.branches().stream().map(e -> entry(e, false)).toList());
        scope.put("rooms", v.rooms().stream().map(e -> entry(e, true)).toList());
        return scope;
    }

    private static Map<String, Object> entry(UserAdministration.ScopeEntry e, boolean room) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", e.id().toString());
        item.put("name", e.name());
        if (room) {
            item.put("branchId", e.branchId().toString());
        }
        return item;
    }

    /** {@code null} for no scope in the body; a malformed identity is a wrong {@code scope}. */
    static UserAdministration.ScopeRequest scope(ScopeBody body) {
        if (body == null) {
            return null;
        }
        if (body.organizationWide() == null) {
            throw new InvalidInput("scope");
        }
        return new UserAdministration.ScopeRequest(body.organizationWide(), ids(body.branches()), ids(body.rooms()));
    }

    private static Set<UUID> ids(List<String> values) {
        Set<UUID> ids = new HashSet<>();
        if (values == null) {
            return ids;
        }
        if (values.size() > 50) {
            throw new InvalidInput("scope");
        }
        for (String value : values) {
            UUID id = value == null ? null : uuid(value);
            if (id == null || !ids.add(id)) {
                throw new InvalidInput("scope");
            }
        }
        return ids;
    }

    private static UUID optionalUuid(String value, String field) {
        if (value == null) {
            return null;
        }
        UUID id = uuid(value);
        if (id == null) {
            throw new InvalidInput(field);
        }
        return id;
    }

    private static ResponseEntity<ApiError> beyondReach() {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new ApiError("permission_missing",
                "Beyond your own permissions or scope.", null, RequestNumber.current()));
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
