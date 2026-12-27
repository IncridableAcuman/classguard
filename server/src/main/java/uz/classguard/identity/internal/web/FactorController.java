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
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.identity.internal.signin.KnownBrowsers;
import uz.classguard.identity.internal.signin.SecondFactorReset;
import uz.classguard.identity.internal.signin.SecondFactorStep;
import uz.classguard.identity.internal.signin.SecondFactors;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RequestNumber;
import uz.classguard.platform.api.SessionCookies;
import uz.classguard.platform.api.StorageException;

/**
 * Second-factor routes (D-181, SRS §6.1):
 * <ul>
 * <li>{@code POST /api/v1/session/factor/registration}: with the pending step of an account without a factor, a new
 * TOTP secret ({@code secret}, {@code otpauthUri}); otherwise 401 {@code sign_in_refused}.</li>
 * <li>{@code POST /api/v1/session/factor} {@code {code}}: the second step. A correct code opens the session like a
 * complete sign-in ({@code nextStep: none}, after a registration also the 10 {@code recoveryCodes}, shown once); a
 * wrong code 401 {@code code_refused}; no pending step or a running waiting time 401 {@code sign_in_refused}, and the
 * step cookie is cleared, so the console starts again with the password.</li>
 * <li>{@code POST /api/v1/session/verify} {@code {code}}: verification "V" of the own session (FR-IAM-005): 204,
 * 401 {@code code_refused}, or 401 {@code session_ended} after 5 wrong codes in 15 minutes.</li>
 * <li>{@code GET /api/v1/me/factor}: {@code registered}, {@code confirmedAt}, {@code recoveryCodesLeft}.</li>
 * <li>{@code POST /api/v1/me/factor/recovery-codes} (V): 10 new recovery codes, the old ones end.</li>
 * <li>{@code POST /api/v1/users/{id}/factor-reset} (user.manage, V) {@code {reason}}: owner reset (FR-IAM-006/1).</li>
 * </ul>
 * Codes and secrets never appear in a log or an audit record.
 */
@RestController
class FactorController {

    /** Typed code; {@link #toString()} shows nothing. */
    record CodeBody(String code) {
        @Override
        public String toString() {
            return "CodeBody[values hidden]";
        }
    }

    record ResetBody(String reason) {
    }

    private final SecondFactorStep step;
    private final SecondFactorReset reset;
    private final SignedInAnswer signedIn;

    FactorController(SecondFactorStep step, SecondFactorReset reset, SignedInAnswer signedIn) {
        this.step = step;
        this.reset = reset;
        this.signedIn = signedIn;
    }

    @PostMapping(path = "/api/v1/session/factor/registration", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> register(@CookieValue(name = SignedInAnswer.STEP_COOKIE, required = false) String challenge) {
        try {
            return step.register(challenge).<ResponseEntity<?>>map(r -> {
                Map<String, Object> answer = new LinkedHashMap<>();
                answer.put("secret", r.secret());
                answer.put("otpauthUri", r.uri());
                return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "no-store").body(answer);
            }).orElseGet(FactorController::stepRefused);
        } catch (StorageException e) {
            return SignedInAnswer.unavailable();
        }
    }

    @PostMapping(path = "/api/v1/session/factor", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> complete(@RequestBody CodeBody body, HttpServletRequest request,
            @CookieValue(name = SignedInAnswer.STEP_COOKIE, required = false) String challenge,
            @CookieValue(name = ConsoleAuthentication.USER_COOKIE, required = false) String earlierUser,
            @CookieValue(name = ConsoleAuthentication.OPERATOR_COOKIE, required = false) String earlierOperator,
            @CookieValue(name = SessionCookies.BROWSER, required = false) String browserCookie) {
        if (body == null || body.code() == null || body.code().isBlank() || body.code().length() > 64) {
            return ResponseEntity.unprocessableContent().body(new ApiError("invalid_value", "Invalid value.", "code",
                    RequestNumber.current()));
        }
        List<String> browsers = KnownBrowsers.parse(browserCookie);
        return switch (step.complete(new SecondFactorStep.Request(challenge, body.code(), browsers,
                request.getRemoteAddr(), request.getHeader(HttpHeaders.USER_AGENT), RequestNumber.current()))) {
            case SecondFactorStep.Outcome.SignedIn s -> {
                Map<String, Object> answer = new LinkedHashMap<>();
                answer.put("nextStep", "none");
                if (!s.recoveryCodes().isEmpty()) {
                    answer.put("recoveryCodes", s.recoveryCodes());
                }
                yield signedIn.answer(s.session(), earlierUser, earlierOperator, browsers, answer);
            }
            // D-247: the code of an access recovery removed the lost factor; the same step registers a new one.
            case SecondFactorStep.Outcome.FactorRecovered f -> ResponseEntity.ok(Map.of("nextStep",
                    uz.classguard.identity.internal.signin.SignInResult.FactorNeeded.REGISTER));
            case SecondFactorStep.Outcome.CodeRefused c -> ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(new ApiError("code_refused", "Code refused.", "code", RequestNumber.current()));
            case SecondFactorStep.Outcome.Refused r -> stepRefused();
            case SecondFactorStep.Outcome.Unavailable u -> SignedInAnswer.unavailable();
        };
    }

    private static ResponseEntity<?> stepRefused() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .header(HttpHeaders.SET_COOKIE, SessionCookies.clear(SignedInAnswer.STEP_COOKIE))
                .body(ApiError.of("sign_in_refused", "Sign-in refused."));
    }

    @PostMapping(path = "/api/v1/session/verify", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> verify(@RequestBody CodeBody body, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        if (body == null || body.code() == null || body.code().length() > 64) {
            return ResponseEntity.unprocessableContent().body(new ApiError("invalid_value", "Invalid value.", "code",
                    RequestNumber.current()));
        }
        return switch (step.verify(principal, body.code(), RequestNumber.current(), request.getRemoteAddr())) {
            case VERIFIED -> ResponseEntity.noContent().build();
            case REFUSED -> ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(new ApiError("code_refused", "Code refused.", "code", RequestNumber.current()));
            case SESSION_ENDED -> ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .header(HttpHeaders.SET_COOKIE, SessionCookies.clear(principal.organization() == null
                            ? ConsoleAuthentication.OPERATOR_COOKIE : ConsoleAuthentication.USER_COOKIE))
                    .body(ApiError.of("session_ended", "No valid session."));
        };
    }

    @GetMapping(path = "/api/v1/me/factor", produces = MediaType.APPLICATION_JSON_VALUE)
    Map<String, Object> state(@AuthenticationPrincipal ConsolePrincipal principal) {
        SecondFactors.State state = step.state(principal);
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("registered", state.registered());
        answer.put("confirmedAt", state.confirmedAt() == null ? null : state.confirmedAt().toString());
        answer.put("recoveryCodesLeft", state.recoveryCodesLeft());
        return answer;
    }

    @PostMapping(path = "/api/v1/me/factor/recovery-codes", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> recoveryCodes(@AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        return step.newRecoveryCodes(principal, RequestNumber.current(), request.getRemoteAddr())
                .<ResponseEntity<?>>map(codes -> ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "no-store")
                        .body(Map.of("recoveryCodes", codes)))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.CONFLICT).body(new ApiError("state_conflict",
                        "No second factor is registered.", null, RequestNumber.current())));
    }

    @PostMapping(path = "/api/v1/users/{id}/factor-reset", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> reset(@PathVariable("id") String id, @RequestBody(required = false) ResetBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID user;
        try {
            user = UUID.fromString(id);
        } catch (IllegalArgumentException e) {
            return notFound();
        }
        return switch (reset.reset(principal, user, body == null ? null : body.reason(), RequestNumber.current(),
                request.getRemoteAddr())) {
            case SecondFactorReset.Result.Reset r -> ResponseEntity.noContent().build();
            case SecondFactorReset.Result.NotFound n -> notFound();
            case SecondFactorReset.Result.OwnAccount o -> ResponseEntity.status(HttpStatus.CONFLICT).body(
                    new ApiError("state_conflict", "The own second factor cannot be reset here.", null,
                            RequestNumber.current()));
            // FR-IAM-009/4: the password was reset within 7 days; the factor reset waits.
            case SecondFactorReset.Result.Delayed d -> ResponseEntity.accepted()
                    .body(Map.of("effectiveAt", d.effectiveAt().toString()));
            case SecondFactorReset.Result.ResetWaiting w -> ResponseEntity.status(HttpStatus.CONFLICT).body(
                    new ApiError("reset_waiting", "Another reset of this account waits; stop it or wait until it"
                            + " takes effect.", null, RequestNumber.current()));
        };
    }

    private static ResponseEntity<ApiError> notFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ApiError("not_found", "Not found.", null, RequestNumber.current()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> malformed() {
        return ResponseEntity.badRequest().body(ApiError.of("malformed", "Malformed request."));
    }
}
