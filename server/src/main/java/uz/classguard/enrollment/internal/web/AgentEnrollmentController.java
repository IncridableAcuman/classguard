package uz.classguard.enrollment.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.enrollment.internal.EnrollmentRedemption;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.DeviceKeys;
import uz.classguard.platform.api.RequestLimits;
import uz.classguard.platform.api.RequestNumber;

/**
 * {@code POST /agent/v1/enroll} (SRS §6.3, FR-DEV-002). Reached only on the agent TLS name (D-158). The proof is the
 * enrollment token, or a room enrollment code (D-176, field {@code roomCode}; the device then lands in its room), in
 * the body together with the device key of the TLS connection; no session cookie is read.
 * Answers: 201 {@code deviceId}, {@code fingerprint}, {@code expiresAt} for a new device; 200 with the same fields for
 * a repeat with the same token and key (FR-DEV-002/4); 401 {@code credential_refused} for every bad token, key or
 * state, always the same body; 429 {@code limit_reached} with {@code Retry-After} (D-159); 422 {@code invalid_value}
 * with the field; 400 {@code malformed}; 403 {@code subscription_expired} or {@code device_limit_reached} when
 * the token or code is right but the organization's subscription allows no new computer (D-220). The token and the key
 * never appear in an answer or a log line.
 */
@RestController
class AgentEnrollmentController {

    /** The enrollment request; {@link #toString()} hides the token and the key. */
    record EnrollBody(String token, String roomCode, String publicKey, String name, String os, String osVersion,
            String agentVersion, String keyProtection) {
        @Override
        public String toString() {
            return "EnrollBody[token=(hidden), roomCode=(hidden), publicKey=(hidden)]";
        }
    }

    private final EnrollmentRedemption redemption;
    private final RequestLimits limits;

    AgentEnrollmentController(EnrollmentRedemption redemption) {
        this(redemption, RequestLimits.NONE);
    }

    @org.springframework.beans.factory.annotation.Autowired
    AgentEnrollmentController(EnrollmentRedemption redemption, RequestLimits limits) {
        this.redemption = redemption;
        this.limits = limits;
    }

    @PostMapping(path = "/agent/v1/enroll", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> enroll(@RequestBody EnrollBody body, HttpServletRequest request) {
        if (body == null) {
            return malformed();
        }
        EnrollmentRedemption.Outcome outcome = redemption.redeem(new EnrollmentRedemption.Request(body.token(),
                body.roomCode(), body.publicKey(), body.name(), body.os(), body.osVersion(), body.agentVersion(),
                body.keyProtection()),
                request.getAttribute(DeviceKeys.CERTIFICATE_ATTRIBUTE), request.getRemoteAddr(),
                RequestNumber.current());
        return switch (outcome) {
            case EnrollmentRedemption.Outcome.Enrolled e -> {
                Map<String, Object> answer = new LinkedHashMap<>();
                answer.put("deviceId", e.deviceId().toString());
                answer.put("fingerprint", e.fingerprint());
                answer.put("expiresAt", e.expiresAt().toString());
                yield ResponseEntity.status(e.repeated() ? HttpStatus.OK : HttpStatus.CREATED)
                        .cacheControl(CacheControl.noStore()).body(answer);
            }
            case EnrollmentRedemption.Outcome.Refused r -> ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .cacheControl(CacheControl.noStore())
                    .body(ApiError.of("credential_refused", "Enrollment refused."));
            case EnrollmentRedemption.Outcome.Limited l -> limited()
                    .header(HttpHeaders.RETRY_AFTER, Long.toString(Math.max(1, l.waitingTime().toSeconds())))
                    .body(ApiError.of("limit_reached", "Too many attempts. Try again later."));
            case EnrollmentRedemption.Outcome.Overloaded o -> ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .header(HttpHeaders.RETRY_AFTER, Long.toString(Math.max(1, o.waitingTime().toSeconds())))
                    .body(ApiError.of("overloaded", "The server is busy. Try again later."));
            case EnrollmentRedemption.Outcome.Invalid i -> ResponseEntity.unprocessableContent()
                    .body(new ApiError("invalid_value", "Invalid value.", i.field(), RequestNumber.current()));
            case EnrollmentRedemption.Outcome.NotLicensed n -> ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(ApiError.of(n.reason(), "device_limit_reached".equals(n.reason())
                            ? "The organization's subscription allows no more computers."
                            : "The organization's subscription has ended."));
        };
    }

    /** 429 of D-159; counted for the operations view (map 18.7). */
    private ResponseEntity.BodyBuilder limited() {
        limits.refused(RequestLimits.Limit.ENROLLMENT);
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS);
    }

    private static ResponseEntity<ApiError> malformed() {
        return ResponseEntity.badRequest().body(ApiError.of("malformed", "Malformed request."));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> unreadable() {
        return malformed();
    }
}
