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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RecentVerification;
import uz.classguard.platform.api.RequestNumber;
import uz.classguard.policy.internal.Policies;
import uz.classguard.policy.internal.PolicyInvalid;
import uz.classguard.policy.internal.Settings;

/**
 * Policy routes (SRS §6.3, FR-POL-001, FR-POL-002). Answers: 404 for an unknown or foreign policy or group, 409
 * {@code already_exists} for a used name, 409 {@code old_revision}, 409 {@code state_conflict} with the reason in the
 * message, 422 {@code invalid_value} with the field, 400 {@code malformed} for an unreadable body.
 */
@RestController
class PolicyController {

    record CreateBody(String name, Map<String, Object> settings) {
    }

    record ChangeBody(String name, Map<String, Object> settings, Long revision) {
    }

    record VersionBody(Long revision, Integer restoreVersion) {
    }

    record AssignBody(List<String> groupIds, Boolean previewOnly) {
    }

    private final Policies policies;
    private final RecentVerification verification;

    PolicyController(Policies policies, RecentVerification verification) {
        this.policies = policies;
        this.verification = verification;
    }

    @GetMapping(path = "/api/v1/policies", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> list(@AuthenticationPrincipal ConsolePrincipal principal,
            @RequestParam(name = "cursor", required = false) String cursor,
            @RequestParam(name = "limit", required = false) String limit) {
        Integer size;
        try {
            size = limit == null ? null : Integer.valueOf(limit);
        } catch (NumberFormatException e) {
            return invalid("limit");
        }
        Policies.Page<Policies.Listed> page = policies.list(principal, cursor, size);
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("items", page.items().stream().map(PolicyController::listed).toList());
        answer.put("nextCursor", page.nextCursor());
        answer.put("serverTime", Instant.now().toString());
        return ResponseEntity.ok(answer);
    }

    @GetMapping(path = "/api/v1/policies/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> details(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal) {
        UUID policy = uuid(id);
        if (policy == null) {
            return notFound();
        }
        return policies.details(principal, policy).<ResponseEntity<?>>map(d -> ResponseEntity.ok(details(d)))
                .orElseGet(PolicyController::notFound);
    }

    @PostMapping(path = "/api/v1/policies", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> create(@RequestBody CreateBody body, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        if (body == null) {
            return malformed();
        }
        Policies.Result result = policies.create(principal, body.name(), body.settings(), RequestNumber.current(),
                request.getRemoteAddr());
        if (result instanceof Policies.Result.Done done) {
            return ResponseEntity.status(HttpStatus.CREATED).body(details(done.policy()));
        }
        return answer(result);
    }

    @PatchMapping(path = "/api/v1/policies/{id}", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> change(@PathVariable("id") String id, @RequestBody ChangeBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID policy = uuid(id);
        if (policy == null) {
            return notFound();
        }
        if (body == null) {
            return malformed();
        }
        return answer(policies.change(principal, policy, body.name(), body.settings(), body.revision(),
                RequestNumber.current(), request.getRemoteAddr()));
    }

    @DeleteMapping(path = "/api/v1/policies/{id}")
    ResponseEntity<?> archive(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        UUID policy = uuid(id);
        if (policy == null) {
            return notFound();
        }
        return answer(policies.archive(principal, policy, RequestNumber.current(), request.getRemoteAddr()));
    }

    @PostMapping(path = "/api/v1/policies/{id}/versions", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> publish(@PathVariable("id") String id, @RequestBody VersionBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID policy = uuid(id);
        if (policy == null) {
            return notFound();
        }
        if (body == null || (body.revision() != null && body.restoreVersion() != null)) {
            return body == null ? malformed() : invalid("restoreVersion");
        }
        Policies.Result result = policies.publish(principal, policy, body.revision(), body.restoreVersion(),
                RequestNumber.current(), request.getRemoteAddr());
        if (result instanceof Policies.Result.Published p) {
            return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("version", p.version(), "revision",
                    p.revision()));
        }
        return answer(result);
    }

    @PutMapping(path = "/api/v1/policies/{id}/assignments", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> assign(@PathVariable("id") String id, @RequestBody AssignBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID policy = uuid(id);
        if (policy == null) {
            return notFound();
        }
        if (body == null) {
            return malformed();
        }
        boolean preview = Boolean.TRUE.equals(body.previewOnly());
        // SRS §6.3: "Session, V (not for preview)". The same check and the same answer as RouteAccess.
        if (!preview && !verification.isRecent(principal)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(ApiError.of("verification_required",
                    "Verification required."));
        }
        if (body.groupIds() == null || body.groupIds().size() > Policies.MAX_GROUPS) {
            return invalid("groupIds");
        }
        List<UUID> groups = new ArrayList<>();
        for (String value : body.groupIds()) {
            UUID group = value == null ? null : uuid(value);
            if (group == null) {
                return invalid("groupIds");
            }
            groups.add(group);
        }
        return answer(policies.assign(principal, policy, groups, preview, RequestNumber.current(),
                request.getRemoteAddr()));
    }

    private static ResponseEntity<?> answer(Policies.Result result) {
        return switch (result) {
            case Policies.Result.Done done -> ResponseEntity.ok(details(done.policy()));
            case Policies.Result.Published p -> ResponseEntity.ok(Map.of("version", p.version(), "revision",
                    p.revision()));
            case Policies.Result.Assignment a -> {
                Map<String, Object> answer = new LinkedHashMap<>();
                answer.put("affectedDevices", a.affectedDevices());
                answer.put("totalDevices", a.totalDevices());
                answer.put("groups", a.groups().stream().map(PolicyController::group).toList());
                answer.put("changed", a.changed());
                yield ResponseEntity.ok(answer);
            }
            case Policies.Result.Archived a -> ResponseEntity.noContent().build();
            case Policies.Result.NotFound n -> notFound();
            case Policies.Result.NameUsed n -> conflict("already_exists", "Name already used.", "name");
            case Policies.Result.OldRevision o -> conflict("old_revision", "Changed by someone else.", "revision");
            case Policies.Result.StateConflict c -> conflict("state_conflict", switch (c.reason()) {
                case "archived" -> "The policy is archived.";
                case "still_assigned" -> "The policy is still assigned; remove its assignments first.";
                case "no_published_version" -> "The policy has no published version.";
                case "unchanged" -> "Nothing to publish: the content equals the current version.";
                default -> "State conflict.";
            }, c.reason());
        };
    }

    static Map<String, Object> listed(Policies.Listed p) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", p.id().toString());
        item.put("name", p.name());
        item.put("currentVersion", p.currentVersion());
        item.put("groups", p.groups().stream().map(PolicyController::group).toList());
        return item;
    }

    static Map<String, Object> details(Policies.Details d) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", d.id().toString());
        item.put("name", d.name());
        item.put("state", d.state());
        item.put("currentVersion", d.currentVersion());
        Map<String, Object> draft = new LinkedHashMap<>();
        draft.put("settings", d.draft().toMap());
        draft.put("changedAt", d.draftChangedAt().toString());
        draft.put("changedBy", d.draftChangedByName());
        draft.put("published", d.draftPublished());
        item.put("draft", draft);
        List<Map<String, Object>> versions = new ArrayList<>();
        for (Policies.Version v : d.versions()) {
            Map<String, Object> version = new LinkedHashMap<>();
            version.put("version", v.version());
            version.put("settings", v.settings().toMap());
            version.put("publishedAt", v.publishedAt().toString());
            version.put("publishedBy", Map.of("id", v.publishedBy().toString(), "name", v.publishedByName()));
            version.put("restoredFrom", v.restoredFrom());
            version.put("changes", v.changes().stream().map(PolicyController::change).toList());
            versions.add(version);
        }
        item.put("versions", versions);
        item.put("groups", d.groups().stream().map(PolicyController::group).toList());
        item.put("createdAt", d.createdAt().toString());
        item.put("archivedAt", d.archivedAt() == null ? null : d.archivedAt().toString());
        item.put("revision", d.revision());
        return item;
    }

    private static Map<String, Object> change(Settings.Change c) {
        Map<String, Object> change = new LinkedHashMap<>();
        change.put("setting", c.setting());
        change.put("before", c.before());
        change.put("after", c.after());
        return change;
    }

    private static Map<String, Object> group(Policies.GroupRef g) {
        Map<String, Object> group = new LinkedHashMap<>();
        group.put("id", g.id().toString());
        group.put("name", g.name());
        return group;
    }

    private static UUID uuid(String value) {
        try {
            UUID id = UUID.fromString(value);
            return id.toString().equals(value.toLowerCase(java.util.Locale.ROOT)) ? id : null;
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
