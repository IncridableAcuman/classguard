package uz.classguard.policy.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RequestNumber;
import uz.classguard.policy.internal.PolicyInvalid;
import uz.classguard.policy.internal.SiteRules;

/**
 * Website rule routes (classroom track C-2, D-165). 422 {@code invalid_value} names the field; a refused entry is
 * named as {@code domains[3]}, {@code pages[1]} or {@code apps[2]} (position from 1). Program rules (map 9.2 to 9.4,
 * D-257): {@code appMode} ({@code off}, {@code block}, {@code allow_only}) and {@code apps} in the draft and versions.
 */
@RestController
class SiteRuleController {

    record CreateBody(String name, String mode, String template) {
    }

    record ChangeBody(String name, String mode, List<String> domains, List<String> pages, String appMode,
            List<String> apps, List<String> categories, Long revision) {
    }

    record VersionBody(Long revision) {
    }

    record RoomsBody(List<String> roomIds) {
    }

    private final SiteRules rules;
    private final uz.classguard.policy.internal.RuleLevels levels;

    SiteRuleController(SiteRules rules, uz.classguard.policy.internal.RuleLevels levels) {
        this.rules = rules;
        this.levels = levels;
    }

    @GetMapping(path = "/api/v1/site-rules", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> list(@AuthenticationPrincipal ConsolePrincipal principal) {
        List<Map<String, Object>> items = new ArrayList<>();
        for (SiteRules.Listed l : rules.list(principal)) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", l.id().toString());
            item.put("name", l.name());
            item.put("mode", l.mode());
            item.put("entries", l.entries());
            item.put("currentVersion", l.currentVersion());
            item.put("rooms", rooms(l.rooms()));
            items.add(item);
        }
        return ResponseEntity.ok(Map.of("items", items));
    }

    @PostMapping(path = "/api/v1/site-rules", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> create(@RequestBody CreateBody body, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        if (body == null) {
            return malformed();
        }
        SiteRules.Result result = rules.create(principal, body.name(), body.mode(), body.template(),
                RequestNumber.current(), request.getRemoteAddr());
        if (result instanceof SiteRules.Result.Done done) {
            return ResponseEntity.status(HttpStatus.CREATED).body(details(done.rules()));
        }
        return answer(result);
    }

    /** Ready-made starting lists (POL-01): id, name, description and domains of each. */
    @GetMapping(path = "/api/v1/site-rule-templates", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> templates() {
        List<Map<String, Object>> items = new ArrayList<>();
        for (uz.classguard.policy.internal.SiteTemplates.Template t : uz.classguard.policy.internal.SiteTemplates.ALL) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", t.id());
            item.put("name", t.name());
            item.put("description", t.description());
            item.put("domains", t.domains());
            items.add(item);
        }
        return ResponseEntity.ok(Map.of("items", items));
    }

    @GetMapping(path = "/api/v1/site-rules/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> details(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal) {
        UUID set = uuid(id);
        if (set == null) {
            return notFound();
        }
        return rules.details(principal, set).<ResponseEntity<?>>map(d -> {
            Map<String, Object> answer = details(d);
            // Map section 7: where else the set is used (organization, branches, groups, devices).
            answer.put("levels", levels.usages(principal, set).stream().map(RuleLevelController::assignment)
                    .toList());
            return ResponseEntity.ok(answer);
        }).orElseGet(SiteRuleController::notFound);
    }

    @PatchMapping(path = "/api/v1/site-rules/{id}", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> change(@PathVariable("id") String id, @RequestBody ChangeBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID set = uuid(id);
        if (set == null) {
            return notFound();
        }
        if (body == null) {
            return malformed();
        }
        return answer(rules.change(principal, set, body.name(), body.mode(), body.domains(), body.pages(),
                body.appMode(), body.apps(), body.categories(), body.revision(), RequestNumber.current(),
                request.getRemoteAddr()));
    }

    @PostMapping(path = "/api/v1/site-rules/{id}/versions", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> publish(@PathVariable("id") String id, @RequestBody VersionBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID set = uuid(id);
        if (set == null) {
            return notFound();
        }
        if (body == null) {
            return malformed();
        }
        SiteRules.Result result = rules.publish(principal, set, body.revision(), RequestNumber.current(),
                request.getRemoteAddr());
        if (result instanceof SiteRules.Result.Published p) {
            return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("version", p.version(), "revision",
                    p.revision()));
        }
        return answer(result);
    }

    @PutMapping(path = "/api/v1/site-rules/{id}/rooms", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> assign(@PathVariable("id") String id, @RequestBody RoomsBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID set = uuid(id);
        if (set == null) {
            return notFound();
        }
        if (body == null || body.roomIds() == null) {
            return body == null ? malformed() : invalid("roomIds");
        }
        List<UUID> ids = new ArrayList<>();
        for (String value : body.roomIds()) {
            UUID room = value == null ? null : uuid(value);
            if (room == null) {
                return invalid("roomIds");
            }
            ids.add(room);
        }
        return answer(rules.assign(principal, set, ids, RequestNumber.current(), request.getRemoteAddr()));
    }

    @DeleteMapping(path = "/api/v1/site-rules/{id}")
    ResponseEntity<?> archive(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        UUID set = uuid(id);
        if (set == null) {
            return notFound();
        }
        SiteRules.Result result = rules.archive(principal, set, RequestNumber.current(), request.getRemoteAddr());
        return result instanceof SiteRules.Result.Done ? ResponseEntity.noContent().build() : answer(result);
    }

    private static ResponseEntity<?> answer(SiteRules.Result result) {
        return switch (result) {
            case SiteRules.Result.Done d -> ResponseEntity.ok(details(d.rules()));
            case SiteRules.Result.Published p -> ResponseEntity.ok(Map.of("version", p.version()));
            case SiteRules.Result.Rooms r -> {
                Map<String, Object> answer = new LinkedHashMap<>();
                answer.put("rooms", rooms(r.rooms()));
                answer.put("movedFromOtherSets", rooms(r.movedFromOtherSets()));
                yield ResponseEntity.ok(answer);
            }
            case SiteRules.Result.NotFound n -> notFound();
            case SiteRules.Result.Invalid i -> invalid(i.field());
            case SiteRules.Result.NameUsed n -> conflict("already_exists", "Name already used.", "name");
            case SiteRules.Result.OldRevision o -> conflict("old_revision", "Changed by someone else.", "revision");
            case SiteRules.Result.StateConflict c -> switch (c.reason()) {
                case "archived" -> conflict("state_conflict", "The rule set is archived.", null);
                case "unchanged" -> conflict("state_conflict", "The draft equals the current version.", null);
                case "not_published" -> conflict("state_conflict", "Publish a version before assigning rooms.",
                        "roomIds");
                case "in_lessons" -> conflict("state_conflict", "Lessons use this rule set. Change the timetables first.",
                        "lessons");
                default -> conflict("state_conflict", "Rooms use this rule set. Take them off first.", "rooms");
            };
        };
    }

    static Map<String, Object> details(SiteRules.Details d) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", d.id().toString());
        item.put("name", d.name());
        Map<String, Object> draft = content(d.draft());
        draft.put("published", d.draftPublished());
        draft.put("changedAt", time(d.draftChangedAt()));
        draft.put("changedBy", d.draftChangedByName());
        item.put("draft", draft);
        item.put("currentVersion", d.currentVersion());
        List<Map<String, Object>> versions = new ArrayList<>();
        for (SiteRules.Version v : d.versions()) {
            Map<String, Object> version = content(v.content());
            version.put("version", v.version());
            version.put("publishedAt", time(v.publishedAt()));
            version.put("publishedBy", Map.of("id", v.publishedBy().toString(), "name", v.publishedByName()));
            versions.add(version);
        }
        item.put("versions", versions);
        item.put("rooms", rooms(d.rooms()));
        item.put("createdAt", time(d.createdAt()));
        item.put("archivedAt", time(d.archivedAt()));
        item.put("revision", d.revision());
        return item;
    }

    private static Map<String, Object> content(SiteRules.Content c) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("mode", c.mode());
        item.put("domains", c.domains());
        item.put("pages", c.pages());
        item.put("appMode", c.appMode());
        item.put("apps", c.apps());
        // Map 8.6 (D-263): site categories, blocked by the agents' DNS filter.
        item.put("categories", c.categories());
        return item;
    }

    private static List<Map<String, Object>> rooms(List<SiteRules.RoomRef> rooms) {
        List<Map<String, Object>> list = new ArrayList<>();
        for (SiteRules.RoomRef r : rooms) {
            Map<String, Object> room = new LinkedHashMap<>();
            room.put("id", r.id().toString());
            room.put("name", r.name());
            list.add(room);
        }
        return list;
    }

    private static String time(Instant value) {
        return value == null ? null : value.toString();
    }

    private static UUID uuid(String value) {
        try {
            UUID id = UUID.fromString(value);
            return id.toString().equals(value.toLowerCase()) ? id : null;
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
}
