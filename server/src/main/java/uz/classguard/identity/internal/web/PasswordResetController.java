package uz.classguard.identity.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.identity.internal.reset.PasswordChange;
import uz.classguard.identity.internal.reset.PasswordResets;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RequestNumber;
import uz.classguard.platform.api.SessionCookies;

/**
 * Password routes (SRS §6.1, §6.2; one-time passwords by the administrator, PO decision 2026-12-26).
 * <ul>
 * <li>{@code POST /api/v1/users/{id}/password-reset}: {@code reason}; 201 with a new one-time password (once); every
 * session of the user ends; 404 for an unknown or foreign account; 409 {@code state_conflict} for the own account.</li>
 * <li>{@code PUT /api/v1/me/initial-password}: the first own password after a one-time password.</li>
 * <li>{@code PUT /api/v1/me/password}: a later change of the own password.</li>
 * </ul>
 */
@RestController
class PasswordResetController {

    record StartBody(String reason) {
    }

    record ChangeBody(String currentPassword, String newPassword) {
        @Override
        public String toString() {
            return "ChangeBody[values hidden]";
        }
    }

    private final PasswordResets resets;
    private final PasswordChange change;

    PasswordResetController(PasswordResets resets, PasswordChange change) {
        this.resets = resets;
        this.change = change;
    }

    /**
     * {@code PUT /api/v1/me/password}: 204, and the session cookie is cleared, because every session of the account
     * has ended (FR-IAM-004/3); 422 {@code currentPassword} for a wrong current password, 422 {@code newPassword}
     * for a refused new one.
     */
    @PutMapping(path = "/api/v1/me/password", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> changeOwn(@RequestBody ChangeBody body, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        if (body == null) {
            return malformed();
        }
        return switch (change.change(principal, body.currentPassword(), body.newPassword(), RequestNumber.current(),
                request.getRemoteAddr())) {
            case PasswordChange.Result.Changed c -> ResponseEntity.noContent()
                    .header(HttpHeaders.SET_COOKIE, SessionCookies.clear(principal.organization() == null
                            ? ConsoleAuthentication.OPERATOR_COOKIE : ConsoleAuthentication.USER_COOKIE))
                    .build();
            case PasswordChange.Result.WrongCurrentPassword w -> error(HttpStatus.UNPROCESSABLE_CONTENT,
                    "invalid_value", "Invalid value.", "currentPassword");
            case PasswordChange.Result.NotRequired n -> throw new IllegalStateException("not a first change");
            case PasswordChange.Result.Busy b -> ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .header("Retry-After", "5").body(ApiError.of("overloaded", "Service unavailable."));
        };
    }

    /**
     * {@code PUT /api/v1/me/initial-password}: 204, this session stays; 422 {@code currentPassword} for a wrong
     * one-time password, 422 {@code newPassword} for a refused new one (also when it equals the one-time password),
     * 409 {@code state_conflict} when the account has an own password already.
     */
    @PutMapping(path = "/api/v1/me/initial-password", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> setInitial(@RequestBody ChangeBody body, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        if (body == null) {
            return malformed();
        }
        return switch (change.initial(principal, body.currentPassword(), body.newPassword(), RequestNumber.current(),
                request.getRemoteAddr())) {
            case PasswordChange.Result.Changed c -> ResponseEntity.noContent().build();
            case PasswordChange.Result.WrongCurrentPassword w -> error(HttpStatus.UNPROCESSABLE_CONTENT,
                    "invalid_value", "Invalid value.", "currentPassword");
            case PasswordChange.Result.NotRequired n -> error(HttpStatus.CONFLICT, "state_conflict",
                    "No one-time password to replace.", null);
            case PasswordChange.Result.Busy b -> ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .header("Retry-After", "5").body(ApiError.of("overloaded", "Service unavailable."));
        };
    }

    @PostMapping(path = "/api/v1/users/{id}/password-reset", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> start(@PathVariable("id") String id, @RequestBody StartBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID user;
        try {
            user = UUID.fromString(id);
        } catch (IllegalArgumentException e) {
            return error(HttpStatus.NOT_FOUND, "not_found", "Not found.", null);
        }
        if (body == null) {
            return malformed();
        }
        return switch (resets.start(principal, user, body.reason(), RequestNumber.current(),
                request.getRemoteAddr())) {
            case PasswordResets.Start.Started started -> {
                // PO 2026-12-26: a new one-time password, shown once; the user replaces it at the next sign-in.
                Map<String, Object> answer = new LinkedHashMap<>();
                answer.put("userId", started.user().toString());
                answer.put("temporaryPassword", started.temporaryPassword());
                // FR-IAM-009/4: null when it works at once, else the time it starts to work.
                answer.put("effectiveAt", started.effectiveAt() == null ? null : started.effectiveAt().toString());
                yield ResponseEntity.status(HttpStatus.CREATED).header(HttpHeaders.CACHE_CONTROL, "no-store")
                        .body(answer);
            }
            case PasswordResets.Start.Busy b -> ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .header("Retry-After", "5").body(ApiError.of("overloaded", "Service unavailable."));
            case PasswordResets.Start.NotFound n -> error(HttpStatus.NOT_FOUND, "not_found", "Not found.", null);
            case PasswordResets.Start.OwnAccount o -> error(HttpStatus.CONFLICT, "state_conflict",
                    "The own password cannot be reset here.", null);
            case PasswordResets.Start.ResetWaiting w -> error(HttpStatus.CONFLICT, "reset_waiting",
                    "Another reset of this account waits; stop it or wait until it takes effect.", null);
        };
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

    private static ResponseEntity<ApiError> error(HttpStatus status, String code, String message, String field) {
        return ResponseEntity.status(status).body(new ApiError(code, message, field, RequestNumber.current()));
    }

    private static ResponseEntity<ApiError> malformed() {
        return ResponseEntity.badRequest().body(ApiError.of("malformed", "Malformed request."));
    }
}
