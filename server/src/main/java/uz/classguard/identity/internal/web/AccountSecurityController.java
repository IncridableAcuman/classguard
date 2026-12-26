package uz.classguard.identity.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.audit.api.SignInHistory;
import uz.classguard.identity.internal.session.OwnSessions;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RequestNumber;
import uz.classguard.platform.api.SessionCookies;

/**
 * Own sessions, own sign-in history and forced sign-out (D-184):
 * <ul>
 * <li>{@code GET /api/v1/me/sessions}: the open sessions of the signed-in account, the current one marked;</li>
 * <li>{@code DELETE /api/v1/me/sessions/{id}}: ends one own session (204); ending the current one also clears the
 * cookie; an unknown, foreign or ended id gives 404;</li>
 * <li>{@code DELETE /api/v1/me/sessions}: ends every own session but the current one (200 with the number);</li>
 * <li>{@code GET /api/v1/me/sign-ins}: access records about the signed-in user of the last 90 days (users only; an
 * operator's list is empty, the platform log is read by other means);</li>
 * <li>{@code DELETE /api/v1/users/{id}/sessions}: {@code user.manage}; ends every session of the user (200 with the
 * number), 404 for an unknown or foreign user.</li>
 * </ul>
 */
@RestController
class AccountSecurityController {

    private final OwnSessions sessions;
    private final SignInHistory history;

    AccountSecurityController(OwnSessions sessions, SignInHistory history) {
        this.sessions = sessions;
        this.history = history;
    }

    @GetMapping(path = "/api/v1/me/sessions", produces = MediaType.APPLICATION_JSON_VALUE)
    Map<String, Object> list(@AuthenticationPrincipal ConsolePrincipal principal) {
        List<Map<String, Object>> items = sessions.list(principal).stream().map(o -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", o.id().toString());
            item.put("startedAt", o.startedAt().toString());
            item.put("lastActivityAt", o.lastActivityAt().toString());
            item.put("networkAddress", o.networkAddress());
            item.put("browser", o.browser());
            item.put("current", o.current());
            return item;
        }).toList();
        return Map.of("items", items);
    }

    @DeleteMapping(path = "/api/v1/me/sessions/{id}")
    ResponseEntity<?> end(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        UUID session = uuid(id);
        if (session == null || !sessions.end(principal, session, RequestNumber.current(), request.getRemoteAddr())) {
            return notFound();
        }
        ResponseEntity.HeadersBuilder<?> answer = ResponseEntity.noContent();
        if (session.equals(principal.session())) {
            answer.header(HttpHeaders.SET_COOKIE, SessionCookies.clear(principal.organization() == null
                    ? ConsoleAuthentication.OPERATOR_COOKIE : ConsoleAuthentication.USER_COOKIE));
        }
        return answer.build();
    }

    @DeleteMapping(path = "/api/v1/me/sessions", produces = MediaType.APPLICATION_JSON_VALUE)
    Map<String, Object> endOthers(@AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        return Map.of("ended", sessions.endOthers(principal, RequestNumber.current(), request.getRemoteAddr()));
    }

    @GetMapping(path = "/api/v1/me/sign-ins", produces = MediaType.APPLICATION_JSON_VALUE)
    Map<String, Object> signIns(@AuthenticationPrincipal ConsolePrincipal principal) {
        if (principal.organization() == null) {
            return Map.of("items", List.of());
        }
        List<Map<String, Object>> items = history.of(principal.organization(), principal.actor(), 100).stream()
                .map(e -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("id", e.id().toString());
                    item.put("time", e.time().toString());
                    item.put("action", e.action());
                    item.put("result", e.result());
                    item.put("networkAddress", e.networkAddress());
                    item.put("reason", e.reason());
                    return item;
                }).toList();
        return Map.of("items", items);
    }

    @DeleteMapping(path = "/api/v1/users/{id}/sessions", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> endAllOf(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        UUID user = uuid(id);
        if (user == null) {
            return notFound();
        }
        return switch (sessions.endAllOf(principal, user, RequestNumber.current(), request.getRemoteAddr())) {
            case OwnSessions.ForcedEnd.Ended e -> ResponseEntity.ok(Map.of("ended", e.sessions()));
            case OwnSessions.ForcedEnd.NotFound n -> notFound();
        };
    }

    private static UUID uuid(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static ResponseEntity<ApiError> notFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ApiError("not_found", "Not found.", null, RequestNumber.current()));
    }
}
