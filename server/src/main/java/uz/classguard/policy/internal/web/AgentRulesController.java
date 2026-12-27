package uz.classguard.policy.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.DeviceKeys;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;
import uz.classguard.policy.internal.EffectiveRules;

/**
 * The signed effective rules of a device (classroom track C-4). {@code GET /agent/v1/rules}: only on the agent TLS
 * name with the device key in TLS (ADR-009, D-157), like the heartbeat; the agent polls it with
 * {@code If-None-Match: "<checksum>"} and gets 304 while nothing changed. 200 carries the canonical JSON document as
 * base64 and its Ed25519 signature; 503 {@code rules_unavailable} while no signing key is configured.
 * {@code GET /api/v1/devices/{id}/effective-rules} shows the same content in the console ({@code policy.read}).
 */
@RestController
class AgentRulesController {

    private final EffectiveRules rules;

    AgentRulesController(EffectiveRules rules) {
        this.rules = rules;
    }

    @GetMapping(path = "/agent/v1/rules", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> rules(@RequestHeader(name = "If-None-Match", required = false) String known,
            @RequestHeader(name = "ClassGuard-Rules-Keys", required = false) String trustedKeys,
            HttpServletRequest request) {
        String checksum = known == null ? null : known.strip().replace("W/", "").replace("\"", "");
        return switch (rules.deliver(request.getAttribute(DeviceKeys.CERTIFICATE_ATTRIBUTE), checksum, trustedKeys)) {
            case EffectiveRules.Delivery.Signed s -> {
                Map<String, Object> answer = new LinkedHashMap<>();
                answer.put("format", EffectiveRules.FORMAT);
                answer.put("keyId", s.keyId());
                answer.put("checksum", s.checksum());
                answer.put("document", Base64.getEncoder().encodeToString(s.document()));
                answer.put("signature", Base64.getEncoder().encodeToString(s.signature()));
                yield ResponseEntity.ok().cacheControl(CacheControl.noStore()).eTag("\"" + s.checksum() + "\"")
                        .body(answer);
            }
            case EffectiveRules.Delivery.NotModified n -> ResponseEntity.status(HttpStatus.NOT_MODIFIED)
                    .cacheControl(CacheControl.noStore()).eTag("\"" + n.checksum() + "\"").build();
            case EffectiveRules.Delivery.Refused r -> ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .cacheControl(CacheControl.noStore()).body(ApiError.of("credential_refused", "Credential refused."));
            case EffectiveRules.Delivery.Suspended s -> ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .cacheControl(CacheControl.noStore())
                    .body(ApiError.of("organization_suspended", "The organization is suspended."));
            case EffectiveRules.Delivery.Withheld w -> ResponseEntity.status(HttpStatus.CONFLICT)
                    .cacheControl(CacheControl.noStore())
                    .body(ApiError.of("suspected_copy", "The device is a suspected copy; no new rules are sent."));
            case EffectiveRules.Delivery.Unavailable u -> ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .cacheControl(CacheControl.noStore())
                    .body(ApiError.of("rules_unavailable", "Rules are not signed on this server yet."));
        };
    }

    @GetMapping(path = "/api/v1/devices/{id}/effective-rules", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> preview(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal) {
        UUID device;
        try {
            device = UUID.fromString(id);
            if (!device.toString().equals(id.toLowerCase())) {
                device = null;
            }
        } catch (IllegalArgumentException e) {
            device = null;
        }
        if (device == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiError.of("not_found", "Not found."));
        }
        return rules.preview(principal, device).<ResponseEntity<?>>map(p -> {
            Map<String, Object> answer = new LinkedHashMap<>();
            answer.put("checksum", p.checksum());
            answer.put("keyId", p.keyId());
            answer.put("signed", p.keyId() != null);
            answer.put("content", p.content());
            // C-6: what the agent last reported as applied, and whether it is this content.
            answer.put("applied", p.appliedChecksum() == null ? null
                    : Map.of("checksum", p.appliedChecksum(), "at", p.appliedAt().toString(),
                            "current", p.appliedChecksum().equals(p.checksum())));
            // Map 7.10 to 7.12: every level that reaches the device, nearest first, and why the winner wins.
            answer.put("resolution", p.resolution().steps().stream().map(step -> {
                Map<String, Object> item = RuleLevelController.assignment(step.assignment());
                item.put("wins", step.wins());
                item.put("reason", step.reason());
                return item;
            }).toList());
            answer.put("lessonsApply", p.resolution().lessonsApply());
            return ResponseEntity.ok(answer);
        }).orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiError.of("not_found", "Not found.")));
    }

    /** The computers of a room now (C-6): online, account signed in, rules applied; the console polls it. */
    @GetMapping(path = "/api/v1/rooms/{id}/live", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> live(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal) {
        UUID room = uuid(id);
        if (room == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiError.of("not_found", "Not found."));
        }
        return rules.live(principal, room).<ResponseEntity<?>>map(live -> {
            List<Map<String, Object>> items = live.devices().stream().map(d -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", d.device().toString());
                item.put("name", d.name());
                item.put("state", d.state());
                item.put("online", d.online());
                item.put("lastSeen", d.lastSeen() == null ? null : d.lastSeen().toString());
                item.put("session", d.sessionAccount() == null ? null
                        : Map.of("account", d.sessionAccount(), "administrator", Boolean.TRUE.equals(
                                d.sessionAccountAdmin())));
                item.put("rules", d.rules().name().toLowerCase(java.util.Locale.ROOT));
                item.put("appliedAt", d.appliedAt() == null ? null : d.appliedAt().toString());
                return item;
            }).toList();
            Map<String, Object> answer = new LinkedHashMap<>();
            answer.put("serverTime", live.serverTime().toString());
            answer.put("items", items);
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(answer);
        }).orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiError.of("not_found", "Not found.")));
    }

    private static UUID uuid(String id) {
        try {
            UUID value = UUID.fromString(id);
            return value.toString().equals(id.toLowerCase(java.util.Locale.ROOT)) ? value : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Route rules of this controller. */
    @Component
    static class Routes implements RouteRules {
        @Override
        public List<RouteRule> rules() {
            return List.of(RouteRule.enrollment("GET", "/agent/v1/rules"),
                    RouteRule.permission("GET", "/api/v1/devices/{id}/effective-rules", "policy.read"),
                    RouteRule.permission("GET", "/api/v1/rooms/{id}/live", "device.read"));
        }
    }
}
