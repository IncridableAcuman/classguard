package uz.classguard.identity.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.identity.internal.notice.EmailVerification;
import uz.classguard.identity.internal.notice.SecurityNoticeMail;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationMail;
import uz.classguard.platform.api.RequestNumber;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;
import uz.classguard.platform.api.Storage;

/**
 * E-mail verification of the own account (D-241, map 1.16).
 * <ul>
 * <li>{@code GET /api/v1/me/email-verification}: {@code verified}, {@code verifiedAt}, {@code emailAvailable} (the
 * organization's e-mail is on), {@code codeSentAt} and {@code codeExpiresAt} of a code still valid.</li>
 * <li>{@code POST /api/v1/me/email-verification}: e-mails a new code; 202 {@code expiresAt}; 409
 * {@code already_verified} or {@code email_not_available}; 429 {@code too_soon} with Retry-After.</li>
 * <li>{@code POST /api/v1/me/email-verification/confirm} {@code {code}}: 204 verified; 422 {@code wrong_code} with
 * {@code attemptsLeft}; 410 {@code no_code} when none is valid (ask for a new one); 409 {@code already_verified}.</li>
 * </ul>
 * An operator has no address here: 404.
 */
@RestController
class EmailVerificationController {

    record ConfirmBody(String code) {
    }

    private final EmailVerification verification;

    EmailVerificationController(EmailVerification verification) {
        this.verification = verification;
    }

    @GetMapping(path = "/api/v1/me/email-verification", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> state(@AuthenticationPrincipal ConsolePrincipal principal) {
        return verification.state(principal).<ResponseEntity<?>>map(state -> {
            Map<String, Object> answer = new LinkedHashMap<>();
            answer.put("verified", state.verified());
            answer.put("verifiedAt", state.verifiedAt() == null ? null : state.verifiedAt().toString());
            answer.put("emailAvailable", state.emailAvailable());
            answer.put("codeSentAt", state.codeSentAt() == null ? null : state.codeSentAt().toString());
            answer.put("codeExpiresAt", state.codeExpiresAt() == null ? null : state.codeExpiresAt().toString());
            return ResponseEntity.ok(answer);
        }).orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiError.of("not_found", "Not found.")));
    }

    @PostMapping(path = "/api/v1/me/email-verification", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> send(@AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        if (principal.organization() == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiError.of("not_found", "Not found."));
        }
        return switch (verification.send(principal, RequestNumber.current(), request.getRemoteAddr())) {
            case EmailVerification.Sent.CodeSent sent ->
                    ResponseEntity.accepted().body(Map.of("expiresAt", sent.expiresAt().toString()));
            case EmailVerification.Sent.AlreadyVerified a -> ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(ApiError.of("already_verified", "The e-mail address is already verified."));
            case EmailVerification.Sent.EmailNotAvailable n -> ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(ApiError.of("email_not_available", "The organization's e-mail is not set up or is off."));
            case EmailVerification.Sent.TooSoon t -> ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .header("Retry-After", Long.toString(t.retryAfterSeconds()))
                    .body(ApiError.of("too_soon", "A code was sent less than a minute ago."));
        };
    }

    @PostMapping(path = "/api/v1/me/email-verification/confirm", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> confirm(@RequestBody(required = false) ConfirmBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        if (principal.organization() == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiError.of("not_found", "Not found."));
        }
        String code = body == null ? null : body.code();
        if (code == null || code.length() > 20) {
            return ResponseEntity.unprocessableContent().body(new ApiError("invalid_value", "Invalid value.", "code",
                    RequestNumber.current()));
        }
        return switch (verification.confirm(principal, code, RequestNumber.current(), request.getRemoteAddr())) {
            case EmailVerification.Confirmed.Verified v -> ResponseEntity.noContent().build();
            case EmailVerification.Confirmed.AlreadyVerified a -> ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(ApiError.of("already_verified", "The e-mail address is already verified."));
            case EmailVerification.Confirmed.WrongCode w -> {
                Map<String, Object> answer = new LinkedHashMap<>();
                answer.put("code", "wrong_code");
                answer.put("message", "The code is not right.");
                answer.put("field", "code");
                answer.put("requestId", RequestNumber.current());
                answer.put("attemptsLeft", w.attemptsLeft());
                yield ResponseEntity.unprocessableContent().body(answer);
            }
            case EmailVerification.Confirmed.NoCode n -> ResponseEntity.status(HttpStatus.GONE)
                    .body(ApiError.of("no_code", "No valid code: ask for a new one."));
        };
    }

    @Component
    static class Routes implements RouteRules {
        @Override
        public List<RouteRule> rules() {
            return List.of(RouteRule.session("GET", "/api/v1/me/email-verification"),
                    RouteRule.session("POST", "/api/v1/me/email-verification"),
                    RouteRule.session("POST", "/api/v1/me/email-verification/confirm"));
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class Beans {
        @Bean
        EmailVerification emailVerification(Storage storage, AuditLog audit, ObjectProvider<OrganizationMail> mail) {
            return new EmailVerification(storage, audit, mail.getIfAvailable(() -> OrganizationMail.NONE),
                    Clock.systemUTC());
        }

        /** D-240: security notices are also e-mailed, by a job of their own. */
        @Bean(destroyMethod = "close")
        SecurityNoticeMail securityNoticeMail(Storage storage, ObjectProvider<OrganizationMail> mail) {
            return SecurityNoticeMail.started(storage, mail.getIfAvailable(() -> OrganizationMail.NONE));
        }
    }
}
