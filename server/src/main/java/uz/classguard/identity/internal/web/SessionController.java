package uz.classguard.identity.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.identity.internal.signin.SignInResult;
import uz.classguard.identity.internal.signin.SignInService;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.RequestNumber;

/**
 * {@code POST /api/v1/session} (SRS §6, FR-IAM-001): the password step. Every refusal is the same 401
 * {@code sign_in_refused}; overload, storage state and storage failures are the same 503 {@code overloaded}, without
 * {@code Retry-After} or any waiting time (FR-IAM-001/5, /6). The normal program answers a correct password with the
 * next step and opens no session until the second factor is built (SECURITY_ARCHITECTURE §2.2).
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

    private final SignInService signIn;

    SessionController(SignInService signIn) {
        this.signIn = signIn;
    }

    @PostMapping(path = "/api/v1/session", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> signIn(@RequestBody SignInBody body, HttpServletRequest request) {
        SignInResult result = signIn.signIn(new SignInService.Attempt(body.signInName(), body.email(),
                body.password(), request.getRemoteAddr(), RequestNumber.current()));
        return switch (result) {
            case SignInResult.FactorNeeded f -> ResponseEntity.ok(Map.of("nextStep", "register_factor"));
            case SignInResult.Refused r -> ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiError.of("sign_in_refused", "Sign-in refused."));
            case SignInResult.Unavailable u -> ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(ApiError.of("overloaded", "Service unavailable."));
            case SignInResult.SignedIn s -> throw new IllegalStateException("sessions need the test build");
        };
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> malformed() {
        return ResponseEntity.badRequest().body(ApiError.of("malformed", "Malformed request."));
    }
}
