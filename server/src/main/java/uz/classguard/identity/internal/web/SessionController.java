package uz.classguard.identity.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import java.util.List;
import uz.classguard.identity.internal.session.ConsoleSessions;
import uz.classguard.identity.internal.signin.KnownBrowsers;
import uz.classguard.identity.internal.signin.SignInResult;
import uz.classguard.identity.internal.signin.SignInService;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RequestNumber;
import uz.classguard.platform.api.RefusedRequests;
import uz.classguard.platform.api.SessionCookies;
import uz.classguard.platform.api.StorageException;

/**
 * Session routes of users (SRS §6, FR-IAM-001, FR-IAM-004, FR-IAM-007).
 * <ul>
 * <li>{@code POST /api/v1/session}: the password step. Every refusal is the same 401 {@code sign_in_refused}; overload,
 * storage state and storage failures are the same 503 {@code overloaded}, without {@code Retry-After} or any waiting
 * time (FR-IAM-001/5, /6). The normal program answers a correct password with the next step and opens no session until
 * the second factor is built (SECURITY_ARCHITECTURE §2.2). A complete sign-in (only in the separate test build) first
 * ends an earlier session of this browser, then sets the cookie; if the earlier session cannot be ended, the answer is
 * the 503 and no cookie is set, so the browser keeps a single session.</li>
 * <li>{@code POST /api/v1/operator-session}: the same for a Platform Operator, with the cookie {@code __Host-cg_operator}.
 * A complete sign-in of either kind ends the earlier session of either kind in this browser.</li>
 * <li>{@code GET /api/v1/me}: the signed-in user, organization (empty for an operator), role, permissions and end of
 * the session.</li>
 * <li>{@code DELETE /api/v1/session}: sign-out, 204 after end and record are stored; otherwise 503, not confirmed. The
 * cookie is removed in both cases (FR-IAM-004 alternative flow).</li>
 * </ul>
 */
@RestController
class SessionController {

    /** Typed input; {@link #toString()} shows nothing. */
    record SignInBody(String signInName, String email, String password) {
        @Override
        public String toString() {
            return "SignInBody[values hidden]";
        }
    }

    /** Typed input of an operator; {@link #toString()} shows nothing. */
    record OperatorSignInBody(String email, String password) {
        @Override
        public String toString() {
            return "OperatorSignInBody[values hidden]";
        }
    }

    private final SignInService signIn;
    private final ConsoleSessions sessions;
    private final RefusedRequests refused;

    SessionController(SignInService signIn, ConsoleSessions sessions, RefusedRequests refused) {
        this.refused = refused;
        this.signIn = signIn;
        this.sessions = sessions;
    }

    @PostMapping(path = "/api/v1/session", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> signIn(@RequestBody SignInBody body, HttpServletRequest request,
            @CookieValue(name = ConsoleAuthentication.USER_COOKIE, required = false) String earlierUser,
            @CookieValue(name = ConsoleAuthentication.OPERATOR_COOKIE, required = false) String earlierOperator,
            @CookieValue(name = SessionCookies.BROWSER, required = false) String browserCookie) {
        List<String> browsers = KnownBrowsers.parse(browserCookie);
        return answer(signIn.signIn(new SignInService.Attempt(body.signInName(), body.email(), body.password(),
                request.getRemoteAddr(), RequestNumber.current(), browsers, request.getHeader(HttpHeaders.USER_AGENT))),
                earlierUser, earlierOperator, browsers);
    }

    /** {@code POST /api/v1/operator-session}: the same neutral answers and limits as for users (SRS §6). */
    @PostMapping(path = "/api/v1/operator-session", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> signInOperator(@RequestBody OperatorSignInBody body, HttpServletRequest request,
            @CookieValue(name = ConsoleAuthentication.USER_COOKIE, required = false) String earlierUser,
            @CookieValue(name = ConsoleAuthentication.OPERATOR_COOKIE, required = false) String earlierOperator,
            @CookieValue(name = SessionCookies.BROWSER, required = false) String browserCookie) {
        List<String> browsers = KnownBrowsers.parse(browserCookie);
        return answer(signIn.signInOperator(new SignInService.OperatorAttempt(body.email(), body.password(),
                request.getRemoteAddr(), RequestNumber.current(), browsers, request.getHeader(HttpHeaders.USER_AGENT))),
                earlierUser, earlierOperator, browsers);
    }

    private ResponseEntity<?> answer(SignInResult result, String earlierUser, String earlierOperator,
            List<String> browsers) {
        return switch (result) {
            case SignInResult.FactorNeeded f -> ResponseEntity.ok(Map.of("nextStep", "register_factor"));
            case SignInResult.Refused r -> ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiError.of("sign_in_refused", "Sign-in refused."));
            case SignInResult.Unavailable u -> unavailable();
            case SignInResult.SignedIn s -> signedIn(s, earlierUser, earlierOperator, browsers);
        };
    }

    /** A complete sign-in ends the earlier session of either kind in this browser (FR-IAM-004/4, D-55). */
    private ResponseEntity<?> signedIn(SignInResult.SignedIn signedIn, String earlierUser, String earlierOperator,
            List<String> browsers) {
        try {
            if (earlierUser != null) {
                sessions.endEarlier(earlierUser);
            }
            if (earlierOperator != null) {
                sessions.endEarlierOperator(earlierOperator);
            }
        } catch (StorageException e) {
            // FR-IAM-001/8: not a sign-in; counted like every sign-in refused for storage (NFR-OBS-004).
            refused.count(RefusedRequests.Kind.STORAGE);
            return unavailable();
        }
        boolean operator = signedIn.organization() == null;
        ResponseEntity.BodyBuilder answer = ResponseEntity.ok().header(HttpHeaders.SET_COOKIE, SessionCookies.set(
                operator ? ConsoleAuthentication.OPERATOR_COOKIE : ConsoleAuthentication.USER_COOKIE,
                signedIn.token().reveal(), ConsoleSessions.LIMIT));
        String other = operator ? ConsoleAuthentication.USER_COOKIE : ConsoleAuthentication.OPERATOR_COOKIE;
        if ((operator ? earlierUser : earlierOperator) != null) {
            answer.header(HttpHeaders.SET_COOKIE, SessionCookies.clear(other));
        }
        answer.header(HttpHeaders.SET_COOKIE, SessionCookies.set(SessionCookies.BROWSER,
                KnownBrowsers.cookieAfter(browsers, signedIn.browser()), KnownBrowsers.VALIDITY));
        return answer.body(Map.of("nextStep", "none"));
    }

    private static ResponseEntity<ApiError> unavailable() {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(ApiError.of("overloaded", "Service unavailable."));
    }

    @GetMapping(path = "/api/v1/me", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> me(@AuthenticationPrincipal ConsolePrincipal principal) {
        return sessions.describe(principal).<ResponseEntity<?>>map(me -> {
            Map<String, Object> user = new LinkedHashMap<>();
            user.put("id", me.user().toString());
            user.put("name", me.name());
            user.put("email", me.email());
            Map<String, Object> organization = null;
            if (me.organization() != null) {
                organization = new LinkedHashMap<>();
                organization.put("id", me.organization().id().toString());
                organization.put("name", me.organization().name());
                organization.put("signInName", me.organization().signInName());
            }
            Map<String, Object> answer = new LinkedHashMap<>();
            answer.put("user", user);
            answer.put("organization", organization);
            answer.put("role", me.role());
            answer.put("permissions", principal.permissions().stream().sorted().toList());
            // D-186: the part of the organization the user reaches; the console hides what needs the whole one.
            Map<String, Object> scope = new LinkedHashMap<>();
            scope.put("organizationWide", principal.scope().organizationWide());
            scope.put("branches", principal.scope().branches().stream().map(Object::toString).sorted().toList());
            scope.put("rooms", principal.scope().rooms().stream().map(Object::toString).sorted().toList());
            answer.put("scope", scope);
            answer.put("sessionEndsAt", principal.endsAt().toString());
            answer.put("notices", java.util.List.of());
            return ResponseEntity.ok(answer);
        }).orElseGet(() -> ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(ApiError.of("session_ended", "No valid session.")));
    }

    @DeleteMapping(path = "/api/v1/session")
    ResponseEntity<?> signOut(@AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        String clear = SessionCookies.clear(principal.organization() == null ? ConsoleAuthentication.OPERATOR_COOKIE
                : ConsoleAuthentication.USER_COOKIE);
        try {
            sessions.signOut(principal, RequestNumber.current(), request.getRemoteAddr());
        } catch (StorageException e) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).header(HttpHeaders.SET_COOKIE, clear)
                    .body(ApiError.of("overloaded", "Service unavailable."));
        }
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, clear).build();
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> malformed() {
        return ResponseEntity.badRequest().body(ApiError.of("malformed", "Malformed request."));
    }
}
