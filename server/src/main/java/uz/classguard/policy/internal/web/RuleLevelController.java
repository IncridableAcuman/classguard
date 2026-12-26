package uz.classguard.policy.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RequestNumber;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;
import uz.classguard.policy.internal.EffectiveRules;
import uz.classguard.policy.internal.PolicyInvalid;
import uz.classguard.policy.internal.RuleLevels;

/**
 * Website rule sets on the organization, branch, group and device levels and the compliance view (map section 7,
 * D-193 to D-196). A change answers 200 with the assignment, or 204 when the target has no set afterwards or nothing
 * changed. 409 {@code state_conflict} (field {@code ruleSetId}) for an archived or unpublished set, 409
 * {@code priority_taken} (field {@code priority}) when another group has the priority.
 */
@RestController
class RuleLevelController {

    record LevelBody(String ruleSetId, Integer priority) {
    }

    private final RuleLevels levels;
    private final EffectiveRules effective;

    RuleLevelController(RuleLevels levels, EffectiveRules effective) {
        this.levels = levels;
        this.effective = effective;
    }

    @GetMapping(path = "/api/v1/site-rule-levels", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> list(@AuthenticationPrincipal ConsolePrincipal principal) {
        RuleLevels.Levels l = levels.list(principal);
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("organization", l.organization() == null ? null : set(l.organization().set()));
        answer.put("branches", l.branches().stream().map(RuleLevelController::assignment).toList());
        answer.put("groups", l.groups().stream().map(RuleLevelController::assignment).toList());
        answer.put("devices", l.devices().stream().map(RuleLevelController::assignment).toList());
        return ResponseEntity.ok(answer);
    }

    @PutMapping(path = "/api/v1/site-rule-levels/organization", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> organization(@RequestBody LevelBody body, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        return change(RuleLevels.Level.ORGANIZATION, null, body, principal, request);
    }

    @PutMapping(path = "/api/v1/branches/{id}/site-rules", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> branch(@PathVariable("id") String id, @RequestBody LevelBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID target = uuid(id);
        return target == null ? notFound() : change(RuleLevels.Level.BRANCH, target, body, principal, request);
    }

    @PutMapping(path = "/api/v1/groups/{id}/site-rules", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> group(@PathVariable("id") String id, @RequestBody LevelBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID target = uuid(id);
        return target == null ? notFound() : change(RuleLevels.Level.GROUP, target, body, principal, request);
    }

    @PutMapping(path = "/api/v1/devices/{id}/site-rules", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> device(@PathVariable("id") String id, @RequestBody LevelBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID target = uuid(id);
        return target == null ? notFound() : change(RuleLevels.Level.DEVICE, target, body, principal, request);
    }

    /** Map 7.19: every computer that can receive rules and whether it applies the current ones. */
    @GetMapping(path = "/api/v1/site-rule-compliance", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> compliance(@RequestParam(name = "branchId", required = false) String branchId,
            @RequestParam(name = "roomId", required = false) String roomId,
            @AuthenticationPrincipal ConsolePrincipal principal) {
        UUID branch = branchId == null ? null : uuid(branchId);
        UUID room = roomId == null ? null : uuid(roomId);
        if ((branchId != null && branch == null) || (roomId != null && room == null)) {
            return invalid(branch == null && branchId != null ? "branchId" : "roomId");
        }
        EffectiveRules.Compliance c = effective.compliance(principal, branch, room);
        Map<String, Long> summary = new LinkedHashMap<>();
        for (EffectiveRules.RulesState state : EffectiveRules.RulesState.values()) {
            summary.put(state.name().toLowerCase(Locale.ROOT), 0L);
        }
        List<Map<String, Object>> items = new ArrayList<>();
        for (EffectiveRules.ComplianceDevice d : c.devices()) {
            String state = d.rules().name().toLowerCase(Locale.ROOT);
            summary.merge(state, 1L, Long::sum);
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", d.device().toString());
            item.put("name", d.name());
            item.put("state", d.state());
            item.put("room", d.room() == null ? null : Map.of("id", d.room().toString(), "name", d.roomName()));
            item.put("branch", d.branch() == null ? null : Map.of("id", d.branch().toString(), "name",
                    d.branchName()));
            item.put("online", d.online());
            item.put("lastSeen", d.lastSeen() == null ? null : d.lastSeen().toString());
            item.put("rules", state);
            item.put("appliedAt", d.appliedAt() == null ? null : d.appliedAt().toString());
            item.put("source", d.source() == null ? null : assignment(d.source()));
            items.add(item);
        }
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("serverTime", c.serverTime().toString());
        answer.put("total", c.devices().size());
        answer.put("summary", summary);
        answer.put("items", items);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(answer);
    }

    private ResponseEntity<?> change(RuleLevels.Level level, UUID target, LevelBody body, ConsolePrincipal principal,
            HttpServletRequest request) {
        if (body == null) {
            return ResponseEntity.badRequest().body(ApiError.of("malformed", "Malformed request."));
        }
        UUID set = null;
        if (body.ruleSetId() != null) {
            set = uuid(body.ruleSetId());
            if (set == null) {
                return invalid("ruleSetId");
            }
        }
        return switch (levels.assign(principal, level, target, set, body.priority(), RequestNumber.current(),
                request.getRemoteAddr())) {
            case RuleLevels.Result.Done d -> ResponseEntity.ok(assignment(d.assignment()));
            case RuleLevels.Result.Removed r -> ResponseEntity.noContent().build();
            case RuleLevels.Result.Unchanged u -> ResponseEntity.noContent().build();
            case RuleLevels.Result.NotFound n -> notFound();
            case RuleLevels.Result.StateConflict c -> conflict("state_conflict", "archived".equals(c.reason())
                    ? "The rule set is archived." : "Publish a version of the rule set first.", "ruleSetId");
            case RuleLevels.Result.PriorityTaken p -> conflict("priority_taken", p.group() == null
                    ? "Another group has this priority." : "Group " + p.group() + " has this priority.", "priority");
        };
    }

    static Map<String, Object> assignment(RuleLevels.Assignment a) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("level", a.level().key());
        item.put("id", a.target() == null ? null : a.target().toString());
        item.put("name", a.targetName());
        item.put("ruleSet", a.set() == null ? null : set(a.set()));
        item.put("priority", a.priority());
        return item;
    }

    private static Map<String, Object> set(RuleLevels.SetRef s) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", s.id().toString());
        item.put("name", s.name());
        item.put("version", s.version());
        return item;
    }

    private static UUID uuid(String value) {
        try {
            UUID id = UUID.fromString(value);
            return id.toString().equals(value.toLowerCase(Locale.ROOT)) ? id : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static ResponseEntity<?> notFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiError.of("not_found", "Not found."));
    }

    private static ResponseEntity<?> conflict(String code, String message, String field) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new ApiError(code, message, field,
                RequestNumber.current()));
    }

    private static ResponseEntity<ApiError> invalid(String field) {
        return ResponseEntity.unprocessableContent().body(new ApiError("invalid_value", "Invalid value.", field,
                RequestNumber.current()));
    }

    @ExceptionHandler(PolicyInvalid.class)
    ResponseEntity<ApiError> invalidInput(PolicyInvalid e) {
        return invalid(e.field());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> unreadable() {
        return ResponseEntity.badRequest().body(ApiError.of("malformed", "Malformed request."));
    }

    /**
     * Route rules: the organization and group levels act on the whole organization (D-186); a branch and a device
     * are checked against the user's scope by {@link RuleLevels}.
     */
    @Component
    static class Routes implements RouteRules {
        @Override
        public List<RouteRule> rules() {
            return List.of(
                    RouteRule.permission("GET", "/api/v1/site-rule-levels", "policy.read"),
                    RouteRule.permission("PUT", "/api/v1/site-rule-levels/organization", "policy.manage")
                            .wholeOrganization(),
                    RouteRule.permission("PUT", "/api/v1/branches/{id}/site-rules", "policy.manage"),
                    RouteRule.permission("PUT", "/api/v1/groups/{id}/site-rules", "policy.manage").wholeOrganization(),
                    RouteRule.permission("PUT", "/api/v1/devices/{id}/site-rules", "policy.manage"),
                    RouteRule.permission("GET", "/api/v1/site-rule-compliance", "policy.read"));
        }
    }
}
