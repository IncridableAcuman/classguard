package uz.classguard.device.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.device.internal.AgentReleases;
import uz.classguard.device.internal.AgentReleases.Change;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RequestNumber;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;

/**
 * Agent releases of the Platform Operator ({@code release.manage}; map 6.10, 6.11, FR-AGENT-009).
 * <ul>
 * <li>{@code GET /api/v1/agent-releases}: releases with stage counts, the two update keys and the agent versions in
 * use (counts only). {@code GET /api/v1/agent-releases/{id}}: one release.</li>
 * <li>{@code PUT /api/v1/agent-update-keys/{keyId}} {@code {publicKey}} (verified): primary or reserve, 32 bytes
 * base64.</li>
 * <li>{@code POST /api/v1/agent-releases} {@code {keyId, description, signature, notes?}}: 201; 409
 * {@code key_missing}, {@code version_exists}; 422 for a description that is not acceptable or a signature that does
 * not verify. {@code PUT .../parts/{part}} {@code {data}} (base64, 512 KiB parts), {@code POST .../completion} (409
 * {@code parts_missing} with the count, {@code package_mismatch}), {@code DELETE} before any stage.</li>
 * <li>{@code POST .../stage} {@code {stage, confirmedNoAnswer?, revision}} (verified): 409 {@code too_early},
 * {@code no_answer_unconfirmed} with the count, {@code state_conflict}, {@code revision_conflict};
 * {@code POST .../stop} {@code {reason, revision}}; {@code POST .../repeat} {@code {reason, revision}} (verified; 409
 * {@code repeat_used}).</li>
 * </ul>
 */
@RestController
class AgentReleaseController {

    record KeyBody(String publicKey) {
    }

    record ReleaseBody(String keyId, String description, String signature, String notes) {
    }

    record PartBody(String data) {
    }

    record StageBody(Integer stage, Long confirmedNoAnswer, Long revision) {
    }

    record ReasonBody(String reason, Long revision) {
    }

    private final AgentReleases releases;

    AgentReleaseController(AgentReleases releases) {
        this.releases = releases;
    }

    @GetMapping(path = "/api/v1/agent-releases", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> list() {
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("items", releases.list().stream().map(AgentReleaseController::release).toList());
        answer.put("keys", releases.keys().stream().map(k -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("keyId", k.keyId());
            m.put("publicKey", k.publicKey());
            m.put("changedAt", text(k.changedAt()));
            m.put("changedByName", k.changedByName());
            return m;
        }).toList());
        answer.put("versionsInUse", releases.versionsInUse().stream()
                .map(v -> Map.of("version", v.version(), "devices", v.devices())).toList());
        answer.put("partSize", AgentReleases.PART_SIZE);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(answer);
    }

    @GetMapping(path = "/api/v1/agent-releases/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> get(@PathVariable("id") String id) {
        UUID release = DeviceAnswers.uuid(id);
        if (release == null) {
            return DeviceAnswers.notFound();
        }
        return releases.get(release).<ResponseEntity<?>>map(r -> ResponseEntity.ok(release(r)))
                .orElseGet(DeviceAnswers::notFound);
    }

    @PutMapping(path = "/api/v1/agent-update-keys/{keyId}", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> setKey(@PathVariable("keyId") String keyId, @RequestBody KeyBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        if (body == null) {
            return DeviceAnswers.malformed();
        }
        return answer(releases.setKey(keyId, body.publicKey(), actor(principal, request)), HttpStatus.NO_CONTENT);
    }

    @PostMapping(path = "/api/v1/agent-releases", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> register(@RequestBody ReleaseBody body, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        if (body == null) {
            return DeviceAnswers.malformed();
        }
        return answer(releases.register(body.keyId(), body.description(), body.signature(), body.notes(),
                actor(principal, request)), HttpStatus.CREATED);
    }

    @PutMapping(path = "/api/v1/agent-releases/{id}/parts/{part}", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> part(@PathVariable("id") String id, @PathVariable("part") String part,
            @RequestBody PartBody body) {
        UUID release = DeviceAnswers.uuid(id);
        if (release == null) {
            return DeviceAnswers.notFound();
        }
        if (body == null) {
            return DeviceAnswers.malformed();
        }
        int index;
        try {
            index = Integer.parseInt(part);
        } catch (NumberFormatException e) {
            return DeviceAnswers.invalid("part");
        }
        return answer(releases.storePart(release, index, body.data()), HttpStatus.NO_CONTENT);
    }

    @PostMapping(path = "/api/v1/agent-releases/{id}/completion", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> complete(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        UUID release = DeviceAnswers.uuid(id);
        if (release == null) {
            return DeviceAnswers.notFound();
        }
        return answer(releases.complete(release, actor(principal, request)), HttpStatus.OK);
    }

    @DeleteMapping(path = "/api/v1/agent-releases/{id}")
    ResponseEntity<?> delete(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        UUID release = DeviceAnswers.uuid(id);
        if (release == null) {
            return DeviceAnswers.notFound();
        }
        return answer(releases.delete(release, actor(principal, request)), HttpStatus.NO_CONTENT);
    }

    @PostMapping(path = "/api/v1/agent-releases/{id}/stage", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> stage(@PathVariable("id") String id, @RequestBody StageBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID release = DeviceAnswers.uuid(id);
        if (release == null) {
            return DeviceAnswers.notFound();
        }
        if (body == null) {
            return DeviceAnswers.malformed();
        }
        if (body.stage() == null) {
            return DeviceAnswers.invalid("stage");
        }
        if (body.revision() == null) {
            return DeviceAnswers.invalid("revision");
        }
        return answer(releases.startStage(release, body.stage(), body.confirmedNoAnswer(), body.revision(),
                actor(principal, request)), HttpStatus.OK);
    }

    @PostMapping(path = "/api/v1/agent-releases/{id}/stop", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> stop(@PathVariable("id") String id, @RequestBody ReasonBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID release = DeviceAnswers.uuid(id);
        if (release == null) {
            return DeviceAnswers.notFound();
        }
        if (body == null) {
            return DeviceAnswers.malformed();
        }
        if (body.revision() == null) {
            return DeviceAnswers.invalid("revision");
        }
        return answer(releases.stop(release, body.reason(), body.revision(), actor(principal, request)),
                HttpStatus.OK);
    }

    @PostMapping(path = "/api/v1/agent-releases/{id}/repeat", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> repeat(@PathVariable("id") String id, @RequestBody ReasonBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID release = DeviceAnswers.uuid(id);
        if (release == null) {
            return DeviceAnswers.notFound();
        }
        if (body == null) {
            return DeviceAnswers.malformed();
        }
        if (body.revision() == null) {
            return DeviceAnswers.invalid("revision");
        }
        return answer(releases.repeat(release, body.reason(), body.revision(), actor(principal, request)),
                HttpStatus.OK);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> unreadable() {
        return DeviceAnswers.malformed();
    }

    private static ResponseEntity<?> answer(Change change, HttpStatus done) {
        return switch (change) {
            case Change.Done d -> d.release() == null || done == HttpStatus.NO_CONTENT
                    ? ResponseEntity.status(done).build()
                    : ResponseEntity.status(done).body(release(d.release()));
            case Change.NotFound n -> DeviceAnswers.notFound();
            case Change.Stale s -> ResponseEntity.status(HttpStatus.CONFLICT).body(new ApiError("revision_conflict",
                    "Changed by someone else; current revision " + s.revision() + ".", "revision",
                    RequestNumber.current()));
            case Change.Conflict c -> ResponseEntity.status(HttpStatus.CONFLICT).body(conflict(c));
            case Change.Invalid i -> DeviceAnswers.invalid(i.field());
        };
    }

    private static Map<String, Object> conflict(Change.Conflict c) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", c.code());
        body.put("message", switch (c.code()) {
            case "key_missing" -> "Enter the public key named by the release first.";
            case "version_exists" -> "This version is registered for this system already.";
            case "parts_missing" -> "Parts of the program file are missing.";
            case "package_mismatch" -> "The program file does not match the signed size and checksum.";
            case "too_early" -> "The next stage starts at least 24 hours after the first.";
            case "no_answer_unconfirmed" -> "Confirm the number of devices without an answer.";
            case "repeat_used" -> "The stopped stage was repeated once already.";
            default -> "The release is not in a state that allows this.";
        });
        if (c.count() != null) {
            body.put("count", c.count());
        }
        body.put("requestId", RequestNumber.current());
        return body;
    }

    static Map<String, Object> release(AgentReleases.Release r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.id().toString());
        m.put("version", r.version());
        m.put("os", r.os());
        m.put("arch", r.arch());
        m.put("keyId", r.keyId());
        m.put("size", r.size());
        m.put("sha256", r.sha256());
        m.put("downgradeAllowed", r.downgradeAllowed());
        m.put("notes", r.notes());
        m.put("state", r.state());
        m.put("stage", r.stage());
        m.put("stageStartedAt", text(r.stageStartedAt()));
        m.put("nextStageFrom", text(r.nextStageFrom()));
        m.put("repeated", r.repeated());
        m.put("stopReason", r.stopReason());
        m.put("stoppedAt", text(r.stoppedAt()));
        m.put("createdAt", text(r.createdAt()));
        m.put("createdByName", r.createdByName());
        m.put("revision", r.revision());
        m.put("partsExpected", r.partsExpected());
        m.put("partsStored", r.partsStored());
        m.put("stageCounts", counts(r.stageCounts()));
        m.put("totalCounts", counts(r.totalCounts()));
        return m;
    }

    private static Map<String, Object> counts(AgentReleases.Counts c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("fetched", c.fetched());
        m.put("installing", c.installing());
        m.put("confirmed", c.confirmed());
        m.put("rolledBack", c.rolledBack());
        m.put("refused", c.refused());
        m.put("noAnswer", c.noAnswer());
        return m;
    }

    private static String text(Instant t) {
        return t == null ? null : t.toString();
    }

    private static OperatorActor actor(ConsolePrincipal principal, HttpServletRequest request) {
        if (principal == null || principal.organization() != null) {
            throw new IllegalStateException("agent release routes: not a Platform Operator");
        }
        return new OperatorActor(principal.actor(), principal.actorName(), request.getRemoteAddr(),
                RequestNumber.current());
    }

    /** Route rules: release.manage belongs to the Platform Operator only. */
    @Component
    static class Routes implements RouteRules {
        @Override
        public List<RouteRule> rules() {
            return List.of(
                    RouteRule.permission("GET", "/api/v1/agent-releases", "release.manage"),
                    RouteRule.permission("GET", "/api/v1/agent-releases/{id}", "release.manage"),
                    RouteRule.verified("PUT", "/api/v1/agent-update-keys/{keyId}", "release.manage"),
                    RouteRule.permission("POST", "/api/v1/agent-releases", "release.manage"),
                    RouteRule.permission("PUT", "/api/v1/agent-releases/{id}/parts/{part}", "release.manage"),
                    RouteRule.permission("POST", "/api/v1/agent-releases/{id}/completion", "release.manage"),
                    RouteRule.permission("DELETE", "/api/v1/agent-releases/{id}", "release.manage"),
                    RouteRule.verified("POST", "/api/v1/agent-releases/{id}/stage", "release.manage"),
                    RouteRule.permission("POST", "/api/v1/agent-releases/{id}/stop", "release.manage"),
                    RouteRule.verified("POST", "/api/v1/agent-releases/{id}/repeat", "release.manage"));
        }
    }
}
