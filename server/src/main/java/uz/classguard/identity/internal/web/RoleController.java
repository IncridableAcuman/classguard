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
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.identity.internal.users.CustomRoles;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RequestNumber;

/**
 * Role routes (map sections 2.9 to 2.11, D-185, D-188). Session, {@code user.manage}, the whole organization for
 * changes and "V" are checked before a handler runs ({@link UserRoutes}).
 * <ul>
 * <li>{@code GET /api/v1/roles}: the built-in roles and the organization's custom roles with their permissions, the
 * number of users of each custom role, and whether the reader may give the role ({@code grantable}); the permission
 * codes a custom role may hold.</li>
 * <li>{@code POST /api/v1/roles}: name and permissions; 201; 409 {@code already_exists}; 409 {@code state_conflict}
 * at 50 roles; 403 for permissions the actor does not hold.</li>
 * <li>{@code PATCH /api/v1/roles/{id}}: name and/or permissions with {@code revision}; 404, 409.</li>
 * <li>{@code DELETE /api/v1/roles/{id}}: 204; 409 {@code state_conflict} while a user or an open invitation has
 * it.</li>
 * </ul>
 */
@RestController
class RoleController {

    record RoleBody(String name, List<String> permissions, Long revision) {
    }

    private final CustomRoles roles;

    RoleController(CustomRoles roles) {
        this.roles = roles;
    }

    @GetMapping(path = "/api/v1/roles", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> list(@AuthenticationPrincipal ConsolePrincipal principal) {
        CustomRoles.Listing listing = roles.list(principal);
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("builtIn", listing.builtIn().stream().map(b -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("role", b.code());
            item.put("permissions", List.copyOf(b.permissions()));
            item.put("grantable", b.grantable());
            return item;
        }).toList());
        answer.put("custom", listing.custom().stream().map(RoleController::view).toList());
        answer.put("permissionCodes", List.copyOf(listing.codes()));
        return ResponseEntity.ok(answer);
    }

    @PostMapping(path = "/api/v1/roles", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> create(@RequestBody RoleBody body, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        if (body == null) {
            return malformed();
        }
        return answer(roles.create(principal, body.name(), body.permissions(), RequestNumber.current(),
                request.getRemoteAddr()), HttpStatus.CREATED);
    }

    @PatchMapping(path = "/api/v1/roles/{id}", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> change(@PathVariable("id") String id, @RequestBody RoleBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID role = uuid(id);
        if (role == null) {
            return notFound();
        }
        if (body == null) {
            return malformed();
        }
        return answer(roles.change(principal, role, body.name(), body.permissions(), body.revision(),
                RequestNumber.current(), request.getRemoteAddr()), HttpStatus.OK);
    }

    @DeleteMapping(path = "/api/v1/roles/{id}")
    ResponseEntity<?> delete(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        UUID role = uuid(id);
        if (role == null) {
            return notFound();
        }
        return answer(roles.delete(principal, role, RequestNumber.current(), request.getRemoteAddr()),
                HttpStatus.NO_CONTENT);
    }

    private static ResponseEntity<?> answer(CustomRoles.Result result, HttpStatus success) {
        return switch (result) {
            case CustomRoles.Result.Done done -> ResponseEntity.status(success).body(view(done.role()));
            case CustomRoles.Result.Deleted d -> ResponseEntity.noContent().build();
            case CustomRoles.Result.NotFound n -> notFound();
            case CustomRoles.Result.OldRevision o -> conflict("old_revision", "Changed by someone else.", "revision");
            case CustomRoles.Result.AlreadyExists a -> conflict("already_exists", "Name already used.", "name");
            case CustomRoles.Result.InUse u -> conflict("state_conflict", "Role in use or too many roles.", null);
            case CustomRoles.Result.NotPermitted p -> ResponseEntity.status(HttpStatus.FORBIDDEN).body(new ApiError(
                    "permission_missing", "Beyond your own permissions.", "permissions", RequestNumber.current()));
        };
    }

    private static Map<String, Object> view(CustomRoles.View v) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", v.id().toString());
        item.put("name", v.name());
        item.put("permissions", List.copyOf(v.permissions()));
        item.put("users", v.users());
        item.put("revision", v.revision());
        item.put("grantable", v.grantable());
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
