package uz.classguard.identity.internal.web;

import java.util.List;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import uz.classguard.identity.internal.session.ConsoleSessions;
import uz.classguard.identity.internal.signin.KnownBrowsers;
import uz.classguard.identity.internal.signin.SignInResult;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication;
import uz.classguard.platform.api.RefusedRequests;
import uz.classguard.platform.api.SessionCookies;
import uz.classguard.platform.api.StorageException;

/**
 * The answer of a complete sign-in, shared by the password step (separate test build) and the second step (D-181):
 * first the earlier session of either kind in this browser ends (FR-IAM-004/4, D-55), then the session cookie, the
 * known-browser cookie and the end of the pending-step cookie are set. If the earlier session cannot be ended, the
 * answer is the one 503 and no cookie is set, so the browser keeps a single session (FR-IAM-001/8).
 */
@Component
class SignedInAnswer {

    /** Cookie of the pending second step (D-181 Q3): HttpOnly, 5 minutes. */
    static final String STEP_COOKIE = "__Host-cg_signin_step";

    private final ConsoleSessions sessions;
    private final RefusedRequests refused;

    SignedInAnswer(ConsoleSessions sessions, RefusedRequests refused) {
        this.sessions = sessions;
        this.refused = refused;
    }

    ResponseEntity<?> answer(SignInResult.SignedIn signedIn, String earlierUser, String earlierOperator,
            List<String> browsers, Map<String, Object> body) {
        try {
            if (earlierUser != null) {
                sessions.endEarlier(earlierUser);
            }
            if (earlierOperator != null) {
                sessions.endEarlierOperator(earlierOperator);
            }
        } catch (StorageException e) {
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
        answer.header(HttpHeaders.SET_COOKIE, SessionCookies.clear(STEP_COOKIE));
        return answer.body(body);
    }

    static ResponseEntity<ApiError> unavailable() {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(ApiError.of("overloaded", "Service unavailable."));
    }
}
