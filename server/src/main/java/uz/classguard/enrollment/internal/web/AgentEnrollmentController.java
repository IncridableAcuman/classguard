package uz.classguard.enrollment.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.device.api.DeviceRegistration;
import uz.classguard.enrollment.internal.DeviceEnrollmentService;
import uz.classguard.enrollment.internal.EnrollmentInvalid;
import uz.classguard.platform.api.AgentKey;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.RequestNumber;

/**
 * {@code POST /agent/v1/enroll} (SRS §6.5, FR-DEV-002), reachable only on the agent TLS name with a device key in the
 * connection (D-158 A, D-156). Body: {@code token}, {@code publicKey} (standard Base64 of the DER SubjectPublicKeyInfo
 * of the connection's key), the basic facts {@code name}, {@code os}, {@code osVersion}, {@code keyProtection}, and
 * {@code agentVersion}. Answers: 200 with {@code deviceId}, {@code fingerprint} and {@code expiresAt} (also for a
 * repeat within 24 hours); 401 {@code credential_refused} for every refusal, with the same body; 429
 * {@code limit_reached} with {@code Retry-After}; 422 {@code invalid_value} with the field; 400 {@code malformed};
 * 503 in the storage state. Never {@code Set-Cookie}; {@code Cache-Control: no-store}.
 */
@RestController
class AgentEnrollmentController {

    record EnrollBody(String token, String publicKey, String name, String os, String osVersion, String agentVersion,
            String keyProtection) {
        @Override
        public String toString() {
            return "EnrollBody[token=(hidden)]";
        }
    }

    private final DeviceEnrollmentService enrollment;

    AgentEnrollmentController(DeviceEnrollmentService enrollment) {
        this.enrollment = enrollment;
    }

    @PostMapping(path = "/agent/v1/enroll", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> enroll(@RequestBody EnrollBody body, HttpServletRequest request) {
        if (body == null) {
            return malformed();
        }
        AgentKey key = (AgentKey) request.getAttribute(AgentKey.ATTRIBUTE);
        DeviceEnrollmentService.Result result = enrollment.enroll(key, new DeviceEnrollmentService.Request(
                body.token(), body.publicKey(), new DeviceRegistration.Facts(body.name(), body.os(), body.osVersion(),
                        body.agentVersion(), body.keyProtection())), RequestNumber.current(), request.getRemoteAddr());
        return switch (result) {
            case DeviceEnrollmentService.Result.Enrolled e -> {
                Map<String, Object> answer = new LinkedHashMap<>();
                answer.put("deviceId", e.deviceId().toString());
                answer.put("fingerprint", e.fingerprint());
                answer.put("expiresAt", e.expiresAt().toString());
                yield ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(answer);
            }
            case DeviceEnrollmentService.Result.Refused r -> ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .cacheControl(CacheControl.noStore())
                    .body(ApiError.of("credential_refused", "Credential refused."));
            case DeviceEnrollmentService.Result.Limited l -> ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .header("Retry-After", Long.toString(l.retryAfterSeconds()))
                    .body(ApiError.of("limit_reached", "Limit reached. Try again later."));
        };
    }

    private static ResponseEntity<ApiError> malformed() {
        return ResponseEntity.badRequest().body(ApiError.of("malformed", "Malformed request."));
    }

    @ExceptionHandler(EnrollmentInvalid.class)
    ResponseEntity<ApiError> invalidInput(EnrollmentInvalid e) {
        return ResponseEntity.unprocessableContent().body(new ApiError("invalid_value", "Invalid value.", e.field(),
                RequestNumber.current()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> unreadable() {
        return malformed();
    }
}
