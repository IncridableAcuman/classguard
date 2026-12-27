package uz.classguard.organization.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.organization.internal.OrganizationSettings;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RequestNumber;

/**
 * The settings of the own organization (map item 3.5): {@code GET} for every user, {@code PATCH} for the Owner (display
 * name and, D-236, the language of the texts the server writes).
 */
@RestController
class OrganizationSettingsController {

    record SettingsBody(String name, String language, Long revision) {
    }

    /** {@link #toString()} shows nothing (personal data). */
    record ContactBody(String contact) {
        @Override
        public String toString() {
            return "ContactBody[values hidden]";
        }
    }

    private final OrganizationSettings settings;

    OrganizationSettingsController(OrganizationSettings settings) {
        this.settings = settings;
    }

    @GetMapping(path = "/api/v1/organization", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> read(@AuthenticationPrincipal ConsolePrincipal principal) {
        return ResponseEntity.ok(answer(settings.read(principal)));
    }

    @PatchMapping(path = "/api/v1/organization", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> rename(@RequestBody SettingsBody body, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        if (body == null) {
            return ResponseEntity.badRequest().body(ApiError.of("malformed", "Malformed request."));
        }
        return switch (settings.change(principal, body.name(), body.language(), body.revision(),
                RequestNumber.current(), request.getRemoteAddr())) {
            case OrganizationSettings.Result.Done d -> ResponseEntity.ok(answer(d.settings()));
            case OrganizationSettings.Result.OldRevision o -> ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(new ApiError("old_revision", "Changed by someone else.", "revision", RequestNumber.current()));
        };
    }

    /** FR-IAM-006 (D-247): the recovery contact, for the Owner. */
    @GetMapping(path = "/api/v1/organization/recovery-contact", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> contact(@AuthenticationPrincipal ConsolePrincipal principal) {
        return ResponseEntity.ok(contactAnswer(settings.recoveryContact(principal)));
    }

    @org.springframework.web.bind.annotation.PutMapping(path = "/api/v1/organization/recovery-contact",
            consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> changeContact(@RequestBody ContactBody body, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        if (body == null) {
            return ResponseEntity.badRequest().body(ApiError.of("malformed", "Malformed request."));
        }
        return ResponseEntity.ok(contactAnswer(settings.changeRecoveryContact(principal, body.contact(),
                RequestNumber.current(), request.getRemoteAddr())));
    }

    private static Map<String, Object> contactAnswer(OrganizationSettings.Contact c) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("contact", c.contact());
        item.put("changedAt", c.changedAt() == null ? null : c.changedAt().toString());
        item.put("usableFrom", c.usableFrom() == null ? null : c.usableFrom().toString());
        return item;
    }

    private static Map<String, Object> answer(OrganizationSettings.Settings s) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("name", s.displayName());
        item.put("signInName", s.signInName());
        item.put("state", s.state());
        item.put("createdAt", s.createdAt().toString());
        item.put("revision", s.revision());
        item.put("language", s.language());
        return item;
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
}
