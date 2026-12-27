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
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.device.internal.AgentReleases;
import uz.classguard.device.internal.DeviceHeartbeat;
import uz.classguard.device.internal.DeviceRemovalCodes;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.DeviceKeys;
import uz.classguard.platform.api.RequestNumber;

/**
 * {@code POST /agent/v1/heartbeat} (SRS §6.3, FR-MON-001; C-5a). The device is known only from the key of the TLS
 * connection. Answers: 200 {@code serverTime}, {@code intervalSeconds}, {@code tasks} (empty until FR-AGENT-006),
 * {@code policyChanged} (false until C-4), {@code removalPermit} while a removal code is open (map 6.15, D-267);
 * 401 {@code credential_refused}, always the same body; 403 {@code organization_suspended}; 422
 * {@code invalid_value} with the field; 400 {@code malformed}.
 */
@RestController
class AgentHeartbeatController {

    /**
     * What the agent sends. {@code keyProtection} of SRS §6.3 is accepted and not used yet; {@code policyChecksum}
     * and {@code events} since C-6; {@code counter} and {@code startId} for copy detection (FR-DEV-003);
     * {@code platform} (system and processor, for example {@code windows-amd64}) for the agent update (map 6.10).
     */
    record HeartbeatBody(Long counter, String startId, String agentVersion, String osVersion, String policyChecksum,
            String keyProtection, String sessionAccount, Boolean sessionAccountAdmin,
            List<DeviceHeartbeat.Event> events, String platform) {
    }

    private static final java.util.regex.Pattern PLATFORM =
            java.util.regex.Pattern.compile("[a-z0-9]{1,16}-[a-z0-9]{1,16}");

    private final DeviceHeartbeat heartbeat;
    private final AgentReleases releases;
    private final DeviceRemovalCodes removalCodes;

    AgentHeartbeatController(DeviceHeartbeat heartbeat, AgentReleases releases, DeviceRemovalCodes removalCodes) {
        this.heartbeat = heartbeat;
        this.releases = releases;
        this.removalCodes = removalCodes;
    }

    @PostMapping(path = "/agent/v1/heartbeat", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> beat(@RequestBody HeartbeatBody body, HttpServletRequest request) {
        if (body == null) {
            return malformed();
        }
        if (body.platform() != null && !PLATFORM.matcher(body.platform()).matches()) {
            return ResponseEntity.unprocessableContent()
                    .body(new ApiError("invalid_value", "Invalid value.", "platform", RequestNumber.current()));
        }
        DeviceHeartbeat.Outcome outcome = heartbeat.beat(new DeviceHeartbeat.Beat(body.agentVersion(),
                body.osVersion(), body.sessionAccount(), body.sessionAccountAdmin(), body.policyChecksum(),
                body.events(), body.counter(), body.startId()),
                request.getAttribute(DeviceKeys.CERTIFICATE_ATTRIBUTE), request.getRemoteAddr(),
                RequestNumber.current());
        return switch (outcome) {
            case DeviceHeartbeat.Outcome.Accepted a -> {
                Map<String, Object> answer = new LinkedHashMap<>();
                answer.put("serverTime", a.serverTime().toString());
                answer.put("intervalSeconds", a.interval().toSeconds());
                answer.put("tasks", List.of());
                answer.put("policyChanged", a.policyChanged());
                if (!a.suspectedCopy()) {
                    releases.offer(a.deviceId(), body.platform(), body.agentVersion()).ifPresent(offer -> answer.put(
                            "update", Map.of("releaseId", offer.releaseId().toString(), "version", offer.version())));
                }
                if (a.removal() != null) {
                    removalCodes.permit(a.deviceId(), a.removal()).ifPresent(p -> answer.put("removalPermit", p));
                }
                yield ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(answer);
            }
            case DeviceHeartbeat.Outcome.Refused r -> ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .cacheControl(CacheControl.noStore())
                    .body(ApiError.of("credential_refused", "Credential refused."));
            case DeviceHeartbeat.Outcome.Suspended s -> ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .cacheControl(CacheControl.noStore())
                    .body(ApiError.of("organization_suspended", "The organization is suspended."));
            case DeviceHeartbeat.Outcome.Invalid i -> ResponseEntity.unprocessableContent()
                    .body(new ApiError("invalid_value", "Invalid value.", i.field(), RequestNumber.current()));
        };
    }

    private static ResponseEntity<ApiError> malformed() {
        return ResponseEntity.badRequest().body(ApiError.of("malformed", "Malformed request."));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> unreadable() {
        return malformed();
    }
}
