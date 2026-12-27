package uz.classguard.policy.internal.web;

import jakarta.servlet.http.HttpServletRequest;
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
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.DeviceKeys;
import uz.classguard.platform.api.RequestNumber;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;
import uz.classguard.policy.internal.PolicyInvalid;
import uz.classguard.policy.internal.WebBlocks;

/**
 * DNS filtering routes (map 8.13 to 8.15, D-261, D-262).
 * <ul>
 * <li>{@code PUT /agent/v1/web-blocks} {@code {counts: [{day, ruleSetId, count}]}}: the device key in TLS, like the
 * metrics; 200 {@code {result: "stored", stored}}; 409 {@code device_not_active}; 401, 403, 422, 400 as the
 * metrics.</li>
 * <li>{@code GET /api/v1/web-filter-settings} ({@code policy.read}) and {@code PUT} {@code {dnsFilter, revision}}
 * ({@code policy.manage}, whole organization; 409 {@code old_revision}).</li>
 * <li>{@code GET /api/v1/web-blocks?days=7|30|90&branchId=&roomId=} ({@code policy.read}): totals per day, rule set and
 * room.</li>
 * </ul>
 */
@RestController
class WebBlockController {

    record CountsBody(List<WebBlocks.Count> counts) {
    }

    record SettingBody(Boolean dnsFilter, Long revision) {
    }

    private final WebBlocks blocks;

    WebBlockController(WebBlocks blocks) {
        this.blocks = blocks;
    }

    @PutMapping(path = "/agent/v1/web-blocks", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> report(@RequestBody CountsBody body, HttpServletRequest request) {
        if (body == null) {
            return malformed();
        }
        return switch (blocks.report(body.counts(), request.getAttribute(DeviceKeys.CERTIFICATE_ATTRIBUTE))) {
            case WebBlocks.Outcome.Stored s -> ResponseEntity.ok().cacheControl(CacheControl.noStore())
                    .body(Map.of("result", "stored", "stored", s.stored()));
            case WebBlocks.Outcome.NotActive n -> ResponseEntity.status(HttpStatus.CONFLICT)
                    .cacheControl(CacheControl.noStore())
                    .body(ApiError.of("device_not_active", "The device is not active."));
            case WebBlocks.Outcome.Refused r -> ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .cacheControl(CacheControl.noStore())
                    .body(ApiError.of("credential_refused", "Credential refused."));
            case WebBlocks.Outcome.Suspended s -> ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .cacheControl(CacheControl.noStore())
                    .body(ApiError.of("organization_suspended", "The organization is suspended."));
            case WebBlocks.Outcome.Invalid i -> invalid(i.field());
        };
    }

    @GetMapping(path = "/api/v1/web-filter-settings", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> setting(@AuthenticationPrincipal ConsolePrincipal principal) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(answer(blocks.setting(principal)));
    }

    @PutMapping(path = "/api/v1/web-filter-settings", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> change(@RequestBody SettingBody body, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        if (body == null) {
            return malformed();
        }
        return switch (blocks.change(principal, body.dnsFilter(), body.revision(), RequestNumber.current(),
                request.getRemoteAddr())) {
            case WebBlocks.Change.Done d -> ResponseEntity.ok().cacheControl(CacheControl.noStore())
                    .body(answer(d.setting()));
            case WebBlocks.Change.OldRevision o -> ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(new ApiError("old_revision", "Changed by someone else.", "revision", RequestNumber.current()));
        };
    }

    @GetMapping(path = "/api/v1/web-blocks", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> statistics(@RequestParam(name = "days", required = false, defaultValue = "7") String days,
            @RequestParam(name = "branchId", required = false) String branchId,
            @RequestParam(name = "roomId", required = false) String roomId,
            @AuthenticationPrincipal ConsolePrincipal principal) {
        int range;
        try {
            range = Integer.parseInt(days);
        } catch (NumberFormatException e) {
            return invalid("days");
        }
        UUID branch = branchId == null ? null : uuid(branchId);
        UUID room = roomId == null ? null : uuid(roomId);
        if (branchId != null && branch == null) {
            return invalid("branchId");
        }
        if (roomId != null && room == null) {
            return invalid("roomId");
        }
        if (branch != null && room != null) {
            return invalid("roomId");
        }
        WebBlocks.Statistics st = blocks.statistics(principal, range, branch, room);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("days", st.days());
        out.put("dnsFilter", st.dnsFilter());
        out.put("total", st.total());
        out.put("devices", st.devices());
        out.put("byDay", st.byDay().stream().map(d -> Map.<String, Object>of("day", d.day(), "count", d.count()))
                .toList());
        out.put("byRuleSet", st.byRuleSet().stream().map(r -> Map.<String, Object>of("id", r.id().toString(),
                "name", r.name(), "count", r.count())).toList());
        out.put("byRoom", st.byRoom().stream().map(r -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.id() == null ? null : r.id().toString());
            m.put("name", r.name());
            m.put("branchId", r.branch() == null ? null : r.branch().toString());
            m.put("count", r.count());
            return m;
        }).toList());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(out);
    }

    private static Map<String, Object> answer(WebBlocks.Setting s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("dnsFilter", s.dnsFilter());
        m.put("revision", s.revision());
        m.put("changedAt", s.changedAt() == null ? null : s.changedAt().toString());
        m.put("changedByName", s.changedByName());
        return m;
    }

    private static UUID uuid(String value) {
        try {
            UUID id = UUID.fromString(value);
            return value.length() == 36 ? id : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static ResponseEntity<ApiError> invalid(String field) {
        return ResponseEntity.unprocessableContent().body(new ApiError("invalid_value", "Invalid value.", field,
                RequestNumber.current()));
    }

    private static ResponseEntity<ApiError> malformed() {
        return ResponseEntity.badRequest().body(ApiError.of("malformed", "Malformed request."));
    }

    @ExceptionHandler(PolicyInvalid.class)
    ResponseEntity<ApiError> invalidInput(PolicyInvalid e) {
        return invalid(e.field());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> unreadable() {
        return malformed();
    }

    /** Route rules of this controller. */
    @Component
    static class Routes implements RouteRules {
        @Override
        public List<RouteRule> rules() {
            return List.of(RouteRule.enrollment("PUT", "/agent/v1/web-blocks"),
                    RouteRule.permission("GET", "/api/v1/web-filter-settings", "policy.read"),
                    RouteRule.permission("PUT", "/api/v1/web-filter-settings", "policy.manage").wholeOrganization(),
                    RouteRule.permission("GET", "/api/v1/web-blocks", "policy.read"));
        }
    }
}
