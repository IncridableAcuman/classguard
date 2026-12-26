package uz.classguard.device.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.device.internal.DeviceCredentialRenewal;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.DeviceKeys;
import uz.classguard.platform.api.RequestNumber;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;

/**
 * FR-AGENT-004 routes (device map 13.14), only on the agent TLS name with the device key in TLS:
 * {@code POST /agent/v1/credential} with the present key: {@code publicKey} (new P-256 key, Base64 SubjectPublicKeyInfo),
 * {@code proof} (Base64 DER ECDSA signature of the new key over {@code classguard-renew-v1\n<device>\n<old
 * fingerprint>\n<new fingerprint>}), optional {@code keyProtection}; 201 {@code fingerprint}, {@code expiresAt}; 409
 * {@code renewal_not_due} with {@code dueAt}; 422 {@code invalid_value} (also a false proof); 401, 403 as the heartbeat.
 * {@code POST /agent/v1/credential/confirm} with the new key: 200 {@code expiresAt}; the older credential ends; 409
 * {@code not_newest} when the key is not the newest credential of the device.
 */
@RestController
class AgentCredentialController {

    record RenewBody(String publicKey, String proof, String keyProtection) {
        @Override
        public String toString() {
            return "RenewBody[publicKey=(hidden), proof=(hidden), keyProtection=" + keyProtection + "]";
        }
    }

    private final DeviceCredentialRenewal renewal;

    AgentCredentialController(DeviceCredentialRenewal renewal) {
        this.renewal = renewal;
    }

    @PostMapping(path = "/agent/v1/credential", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> renew(@RequestBody RenewBody body, HttpServletRequest request) {
        if (body == null) {
            return ResponseEntity.badRequest().body(ApiError.of("malformed", "Malformed request."));
        }
        return answer(renewal.renew(body.publicKey(), body.proof(), body.keyProtection(),
                request.getAttribute(DeviceKeys.CERTIFICATE_ATTRIBUTE), request.getRemoteAddr(),
                RequestNumber.current()));
    }

    @PostMapping(path = "/agent/v1/credential/confirm", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> confirm(HttpServletRequest request) {
        return answer(renewal.confirm(request.getAttribute(DeviceKeys.CERTIFICATE_ATTRIBUTE), request.getRemoteAddr(),
                RequestNumber.current()));
    }

    private static ResponseEntity<?> answer(DeviceCredentialRenewal.Outcome outcome) {
        return switch (outcome) {
            case DeviceCredentialRenewal.Outcome.Renewed r -> {
                Map<String, Object> body = new LinkedHashMap<>();
                body.put("fingerprint", r.fingerprint());
                body.put("expiresAt", r.expiresAt().toString());
                yield ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(body);
            }
            case DeviceCredentialRenewal.Outcome.Confirmed c -> ResponseEntity.ok().cacheControl(CacheControl.noStore())
                    .body(Map.of("expiresAt", c.expiresAt().toString()));
            case DeviceCredentialRenewal.Outcome.NotDue n -> {
                Map<String, Object> body = new LinkedHashMap<>();
                body.put("code", "renewal_not_due");
                body.put("message", "The credential is younger than 30 days.");
                body.put("dueAt", n.dueAt().toString());
                body.put("requestId", RequestNumber.current());
                yield ResponseEntity.status(HttpStatus.CONFLICT).cacheControl(CacheControl.noStore()).body(body);
            }
            case DeviceCredentialRenewal.Outcome.NotNewest n -> ResponseEntity.status(HttpStatus.CONFLICT)
                    .cacheControl(CacheControl.noStore())
                    .body(ApiError.of("not_newest", "This key is not the newest credential of the device."));
            case DeviceCredentialRenewal.Outcome.Refused r -> ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .cacheControl(CacheControl.noStore()).body(ApiError.of("credential_refused", "Credential refused."));
            case DeviceCredentialRenewal.Outcome.Suspended s -> ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .cacheControl(CacheControl.noStore())
                    .body(ApiError.of("organization_suspended", "The organization is suspended."));
            case DeviceCredentialRenewal.Outcome.Invalid i -> ResponseEntity.unprocessableContent()
                    .body(new ApiError("invalid_value", "Invalid value.", i.field(), RequestNumber.current()));
        };
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> unreadable() {
        return ResponseEntity.badRequest().body(ApiError.of("malformed", "Malformed request."));
    }

    /** The two routes, with the same device key checks as the heartbeat. */
    @Component
    static class Routes implements RouteRules {
        @Override
        public List<RouteRule> rules() {
            return List.of(RouteRule.enrollment("POST", "/agent/v1/credential"),
                    RouteRule.enrollment("POST", "/agent/v1/credential/confirm"));
        }
    }
}
