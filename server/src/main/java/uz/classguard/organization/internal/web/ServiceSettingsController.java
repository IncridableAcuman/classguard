package uz.classguard.organization.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.organization.internal.Operations;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RequestNumber;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;
import uz.classguard.platform.api.ServiceState;
import uz.classguard.platform.api.StartupSettings;

/**
 * Map 18.1 (D-268), the server-wide settings.
 * <ul>
 * <li>{@code GET /api/v1/operations/settings} (service.view): the settings the operator changes, their revision and
 * last change, and the startup settings of this server (secret files only as set or not set).</li>
 * <li>{@code PUT /api/v1/operations/settings} (org.manage): {@code support} (name, email, phone, link),
 * {@code announcement} (message, level, until; null for none), {@code defaultLanguage}, {@code revision}; 204, 409
 * {@code revision_conflict}, 422 {@code invalid_value} with the field.</li>
 * <li>{@code GET /api/v1/public-settings} (open, for the sign-in page): the support contact and the default
 * language.</li>
 * </ul>
 */
@RestController
class ServiceSettingsController {

    record SupportBody(String name, String email, String phone, String link) {
    }

    record AnnouncementBody(String message, String level, String until) {
    }

    record SettingsBody(SupportBody support, AnnouncementBody announcement, String defaultLanguage, Long revision) {
    }

    private final Operations operations;
    private final ServiceState state;
    private final StartupSettings startup;
    private final Clock clock;

    @Autowired
    ServiceSettingsController(Operations operations, ServiceState state, StartupSettings startup) {
        this(operations, state, startup, Clock.systemUTC());
    }

    ServiceSettingsController(Operations operations, ServiceState state, StartupSettings startup, Clock clock) {
        this.operations = operations;
        this.state = state;
        this.startup = startup;
        this.clock = clock;
    }

    @GetMapping(path = "/api/v1/operations/settings", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> view() {
        ServiceState.Settings s = state.settings();
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("support", support(s.support()));
        answer.put("announcement", s.announcement().map(a -> announcement(a, true)).orElse(null));
        answer.put("defaultLanguage", s.defaultLanguage());
        answer.put("revision", s.revision());
        answer.put("changedAt", s.changedAt() == null ? null : s.changedAt().toString());
        answer.put("changedByName", s.changedByName());
        answer.put("startup", startup.entries().stream().map(e -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("key", e.key());
            m.put("value", e.value());
            m.put("set", e.set());
            m.put("secret", e.secret());
            return m;
        }).toList());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(answer);
    }

    @PutMapping(path = "/api/v1/operations/settings", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> change(@RequestBody SettingsBody body, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        if (body == null) {
            return invalid("revision");
        }
        SupportBody support = body.support() == null ? new SupportBody(null, null, null, null) : body.support();
        AnnouncementBody announcement = body.announcement();
        Instant until = null;
        if (announcement != null && announcement.until() != null && !announcement.until().isBlank()) {
            try {
                until = Instant.parse(announcement.until());
            } catch (DateTimeParseException e) {
                return invalid("announcementUntil");
            }
        }
        Operations.Result result = operations.setSettings(new Operations.SettingsChange(support.name(),
                support.email(), support.phone(), support.link(),
                announcement == null ? null : announcement.message(), announcement == null ? null
                        : announcement.level(), until, body.defaultLanguage(), body.revision()),
                actor(principal, request));
        return switch (result) {
            case Operations.Result.Done d -> ResponseEntity.noContent().build();
            case Operations.Result.Conflict c -> ResponseEntity.status(HttpStatus.CONFLICT).body(new ApiError(
                    "revision_conflict", "Someone changed the settings meanwhile. Load them again.", "revision",
                    RequestNumber.current()));
            case Operations.Result.Invalid i -> invalid(i.field());
            case Operations.Result.NotFound n -> ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ApiError.of("not_found", "Not found."));
        };
    }

    @GetMapping(path = "/api/v1/public-settings", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> publicSettings() {
        ServiceState.Settings s = state.settings();
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("support", support(s.support()));
        answer.put("defaultLanguage", s.defaultLanguage());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(answer);
    }

    /** The announcement as the console shows it; null when it has ended (unless {@code always}). */
    Map<String, Object> announcement(ServiceState.Announcement a, boolean always) {
        if (!always && !a.shownAt(clock.instant())) {
            return null;
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("message", a.message());
        m.put("level", a.level());
        m.put("until", a.until() == null ? null : a.until().toString());
        return m;
    }

    static Map<String, Object> support(ServiceState.Support s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", s.name());
        m.put("email", s.email());
        m.put("phone", s.phone());
        m.put("link", s.link());
        return m;
    }

    private static OperatorActor actor(ConsolePrincipal principal, HttpServletRequest request) {
        if (principal == null || principal.organization() != null) {
            throw new IllegalStateException("settings route: not a Platform Operator");
        }
        return new OperatorActor(principal.actor(), principal.actorName(), request.getRemoteAddr(),
                RequestNumber.current());
    }

    private static ResponseEntity<ApiError> invalid(String field) {
        return ResponseEntity.unprocessableContent().body(new ApiError("invalid_value", "Invalid value.", field,
                RequestNumber.current()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> unreadable() {
        return ResponseEntity.badRequest().body(ApiError.of("malformed", "Malformed request."));
    }

    @Component
    static class Routes implements RouteRules {
        @Override
        public List<RouteRule> rules() {
            return List.of(
                    RouteRule.permission("GET", "/api/v1/operations/settings", "service.view"),
                    RouteRule.permission("PUT", "/api/v1/operations/settings", "org.manage"),
                    RouteRule.open("GET", "/api/v1/public-settings"));
        }
    }
}
