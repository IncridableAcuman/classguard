package uz.classguard.device.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.device.internal.AgentReleases;
import uz.classguard.device.internal.AgentReleases.AgentAnswer;
import uz.classguard.device.internal.AgentReleases.Caller;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.DeviceKeys;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;

/**
 * The agent's side of the self-update (map 6.10, FR-AGENT-008), on the agent name with the device key; the heartbeat
 * answer's {@code update} names the release.
 * <ul>
 * <li>{@code GET /agent/v1/updates/{id}}: {@code {keyId, description, signature}}, the signed description the agent
 * checks with its built-in keys; the first fetch counts the device for the current stage. 404 when the device is not
 * in a stage of a rolling release.</li>
 * <li>{@code GET /agent/v1/updates/{id}/package}: the program file ({@code application/octet-stream}), only after
 * the description; 503 {@code overloaded} with {@code Retry-After} while too many download at once.</li>
 * <li>{@code POST /agent/v1/updates/{id}/result} {@code {result, reason?, version?}}: installing, confirmed,
 * rolled_back, refused; 200 {@code {result}}.</li>
 * </ul>
 * All: 401 {@code credential_refused}, 403 {@code organization_suspended}, 409 {@code suspected_copy}.
 */
@RestController
class AgentUpdateController {

    record ResultBody(String result, String reason, String version) {
    }

    private final AgentReleases releases;

    AgentUpdateController(AgentReleases releases) {
        this.releases = releases;
    }

    @GetMapping(path = "/agent/v1/updates/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> description(@PathVariable("id") String id, HttpServletRequest request) {
        Caller caller = releases.caller(request.getAttribute(DeviceKeys.CERTIFICATE_ATTRIBUTE));
        if (!(caller instanceof Caller.Device device)) {
            return refusal(caller);
        }
        UUID release = DeviceAnswers.uuid(id);
        if (release == null) {
            return DeviceAnswers.notFound();
        }
        return switch (releases.description(device.device(), release)) {
            case AgentAnswer.Description d -> {
                Map<String, Object> body = new LinkedHashMap<>();
                body.put("keyId", d.keyId());
                body.put("description", d.description());
                body.put("signature", d.signature());
                yield ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
            }
            default -> DeviceAnswers.notFound();
        };
    }

    @GetMapping(path = "/agent/v1/updates/{id}/package")
    void download(@PathVariable("id") String id, HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        Caller caller = releases.caller(request.getAttribute(DeviceKeys.CERTIFICATE_ATTRIBUTE));
        if (!(caller instanceof Caller.Device device)) {
            write(response, refusal(caller));
            return;
        }
        UUID release = DeviceAnswers.uuid(id);
        Optional<Long> size = release == null ? Optional.empty() : releases.packageSize(device.device(), release);
        if (size.isEmpty()) {
            write(response, DeviceAnswers.notFound());
            return;
        }
        if (!releases.tryDownload()) {
            response.setHeader("Retry-After", "60");
            write(response, ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(ApiError.of("overloaded", "The server is busy. Try again later.")));
            return;
        }
        try {
            response.setStatus(200);
            response.setContentType(MediaType.APPLICATION_OCTET_STREAM_VALUE);
            response.setContentLengthLong(size.get());
            response.setHeader("Cache-Control", "no-store");
            releases.writePackage(release, size.get(), response.getOutputStream());
        } finally {
            releases.downloadDone();
        }
    }

    @PostMapping(path = "/agent/v1/updates/{id}/result", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> result(@PathVariable("id") String id, @RequestBody ResultBody body,
            HttpServletRequest request) {
        if (body == null) {
            return DeviceAnswers.malformed();
        }
        Caller caller = releases.caller(request.getAttribute(DeviceKeys.CERTIFICATE_ATTRIBUTE));
        if (!(caller instanceof Caller.Device device)) {
            return refusal(caller);
        }
        UUID release = DeviceAnswers.uuid(id);
        if (release == null) {
            return DeviceAnswers.notFound();
        }
        return switch (releases.result(device.organization(), device.device(), release, body.result(),
                body.reason(), body.version())) {
            case AgentAnswer.Saved s -> ResponseEntity.ok().cacheControl(CacheControl.noStore())
                    .body(Map.of("result", body.result()));
            case AgentAnswer.Invalid i -> DeviceAnswers.invalid(i.field());
            default -> DeviceAnswers.notFound();
        };
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> unreadable() {
        return DeviceAnswers.malformed();
    }

    private static ResponseEntity<?> refusal(Caller caller) {
        return switch (caller) {
            case Caller.Suspended s -> ResponseEntity.status(HttpStatus.FORBIDDEN).cacheControl(CacheControl.noStore())
                    .body(ApiError.of("organization_suspended", "The organization is suspended."));
            case Caller.Copy c -> ResponseEntity.status(HttpStatus.CONFLICT).cacheControl(CacheControl.noStore())
                    .body(ApiError.of("suspected_copy", "This device is a suspected copy."));
            default -> ResponseEntity.status(HttpStatus.UNAUTHORIZED).cacheControl(CacheControl.noStore())
                    .body(ApiError.of("credential_refused", "Credential refused."));
        };
    }

    private static void write(HttpServletResponse response, ResponseEntity<?> answer) throws IOException {
        ApiError error = (ApiError) answer.getBody();
        response.setStatus(answer.getStatusCode().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setHeader("Cache-Control", "no-store");
        String json = "{\"code\":\"" + error.code() + "\",\"message\":\"" + error.message() + "\"}";
        response.getOutputStream().write(json.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    /** Route rules: agent routes, proven by the device key (D-160). */
    @Component
    static class Routes implements RouteRules {
        @Override
        public List<RouteRule> rules() {
            return List.of(RouteRule.enrollment("GET", "/agent/v1/updates/{id}"),
                    RouteRule.enrollment("GET", "/agent/v1/updates/{id}/package"),
                    RouteRule.enrollment("POST", "/agent/v1/updates/{id}/result"));
        }
    }
}
