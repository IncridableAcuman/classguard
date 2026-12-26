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
 * FR-IAM-009 routes (SRS §6.2).
 * <ul>
 * <li>{@code POST /api/v1/users/{id}/password-reset}: {@code reason}; 201 with the link (once) and {@code expiresAt};
 * 404 for an unknown or foreign account; 409 {@code state_conflict} for the own account.</li>
 * <li>{@code POST /api/v1/password-resets/complete}: {@code token}, {@code newPassword}, {@code factorCode}; 204; 401
 * {@code link_refused} for every unusable link; 401 {@code code_refused} for a wrong code; 403
 * {@code verification_required} while the factor step does not exist (B-8); 422 for a refused password.</li>
 * </ul>
 * The link has the form of M2-C1: the value after {@code #} never reaches a server log.
 */
@RestController
class PasswordResetController {

    record StartBody(String reason) {
    }

    record CompleteBody(String token, String newPassword, String factorCode) {
        @Override
        public String toString() {
            return "CompleteBody[values hidden]";
        }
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
        if (principal.organization() == null) {
            return error(HttpStatus.CONFLICT, "state_conflict", "No one-time password to replace.", null);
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
                Map<String, Object> answer = new LinkedHashMap<>();
                answer.put("id", started.id().toString());
                answer.put("link", "https://localhost:" + request.getLocalPort() + "/password-reset#"
                        + started.token().reveal());
                answer.put("expiresAt", started.expiresAt().toString());
                yield ResponseEntity.status(HttpStatus.CREATED).body(answer);
            }
            case PasswordResets.Start.NotFound n -> error(HttpStatus.NOT_FOUND, "not_found", "Not found.", null);
            case PasswordResets.Start.OwnAccount o -> error(HttpStatus.CONFLICT, "state_conflict",
                    "The own password cannot be reset here.", null);
        };
    }

    @PostMapping(path = "/api/v1/password-resets/complete", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> complete(@RequestBody CompleteBody body, HttpServletRequest request) {
        if (body == null) {
            return malformed();
        }
        return switch (resets.complete(body.token(), body.newPassword(), body.factorCode(), RequestNumber.current(),
                request.getRemoteAddr())) {
            case PasswordResets.Completion.Completed c -> ResponseEntity.noContent().build();
            case PasswordResets.Completion.LinkRefused r -> error(HttpStatus.UNAUTHORIZED, "link_refused",
                    "Link refused.", null);
            case PasswordResets.Completion.FactorRefused f -> error(HttpStatus.UNAUTHORIZED, "code_refused",
                    "Code refused.", "factorCode");
            case PasswordResets.Completion.FactorNotAvailable f -> error(HttpStatus.FORBIDDEN,
                    "verification_required", "Second factor required.", null);
            case PasswordResets.Completion.Busy b -> ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .header("Retry-After", "5").body(ApiError.of("overloaded", "Service unavailable."));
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
