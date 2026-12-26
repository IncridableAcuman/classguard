package uz.classguard.device.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.device.internal.AlertMail;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RequestNumber;

/**
 * Alert e-mail routes (map 12.7, D-225), all {@code policy.manage} with the whole organization:
 * {@code GET/PUT /api/v1/email-settings} (the password is never answered, only {@code passwordSet}; 409
 * {@code old_revision}), {@code POST /api/v1/email-settings/test} (a test e-mail to the asking user now; 409
 * {@code email_not_configured}), {@code GET /api/v1/email-messages} (the last 100 e-mails).
 */
@RestController
class EmailController {

    record SettingsBody(Boolean enabled, String host, Integer port, String security, String username, String password,
            String fromAddress, Long revision) {

        @Override
        public String toString() {
            return "SettingsBody[" + host + ":" + port + "]";
        }
    }

    private final AlertMail mail;

    EmailController(AlertMail mail) {
        this.mail = mail;
    }

    @GetMapping(path = "/api/v1/email-settings", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> settings(@AuthenticationPrincipal ConsolePrincipal principal) {
        return ResponseEntity.ok(settings(mail.settings(principal)));
    }

    @PutMapping(path = "/api/v1/email-settings", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> change(@RequestBody SettingsBody body, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        if (body == null) {
            return DeviceAnswers.malformed();
        }
        AlertMail.Result result = mail.change(principal, new AlertMail.Change(body.enabled(), body.host(), body.port(),
                body.security(), body.username(), body.password(), body.fromAddress(), body.revision()),
                RequestNumber.current(), request.getRemoteAddr());
        return answer(result);
    }

    @PostMapping(path = "/api/v1/email-settings/test", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> test(@AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        return answer(mail.test(principal, RequestNumber.current(), request.getRemoteAddr()));
    }

    @GetMapping(path = "/api/v1/email-messages", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> messages(@AuthenticationPrincipal ConsolePrincipal principal) {
        return ResponseEntity.ok(Map.of("items", mail.messages(principal).stream().map(m -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", m.id().toString());
            item.put("reason", m.reason());
            item.put("recipient", m.recipient());
            item.put("subject", m.subject());
            item.put("createdAt", DeviceAnswers.time(m.createdAt()));
            item.put("state", m.state());
            item.put("attempts", m.attempts());
            item.put("finishedAt", DeviceAnswers.time(m.finishedAt()));
            item.put("failure", m.failure());
            return item;
        }).toList()));
    }

    private static Map<String, Object> settings(AlertMail.Settings s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("configured", s.configured());
        m.put("enabled", s.enabled());
        m.put("host", s.host());
        m.put("port", s.port());
        m.put("security", s.security());
        m.put("username", s.username());
        m.put("passwordSet", s.passwordSet());
        m.put("fromAddress", s.fromAddress());
        m.put("revision", s.revision());
        return m;
    }

    private static ResponseEntity<?> answer(AlertMail.Result result) {
        return switch (result) {
            case AlertMail.Result.Saved s -> ResponseEntity.ok(settings(s.settings()));
            case AlertMail.Result.Sent s -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("result", "sent");
                m.put("recipient", s.recipient());
                m.put("failure", null);
                yield ResponseEntity.ok(m);
            }
            case AlertMail.Result.Failed f -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("result", "failed");
                m.put("recipient", null);
                m.put("failure", f.failure());
                yield ResponseEntity.ok(m);
            }
            case AlertMail.Result.NotConfigured n -> DeviceAnswers.conflict("email_not_configured",
                    "No SMTP server is saved.", null);
            case AlertMail.Result.OldRevision o -> DeviceAnswers.conflict("old_revision", "Changed by someone else.",
                    "revision");
            case AlertMail.Result.Invalid i -> DeviceAnswers.invalid(i.field());
        };
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> unreadable() {
        return DeviceAnswers.malformed();
    }
}
