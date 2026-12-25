package uz.classguard.device.internal.web;

import jakarta.servlet.http.HttpServletRequest;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.device.internal.DeviceDirectory;
import uz.classguard.device.internal.DeviceGroups;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RequestNumber;

/**
 * Static group routes (SRS §6.3, FR-DEV-007). The members of a group are read with {@code GET /api/v1/devices
 * ?groupId=}. {@code DELETE} needs {@code confirm=true} for a group with an assigned policy: without it 409
 * {@code state_conflict} with field {@code confirm} (SRS §6.3 "409 confirmation missing"); with it the assignments
 * end together with the group.
 */
@RestController
class GroupController {

    record NameBody(String name, Long revision) {
    }

    record MembersBody(List<String> add, List<String> remove, Boolean previewOnly) {
    }

    private final DeviceGroups groups;

    GroupController(DeviceGroups groups) {
        this.groups = groups;
    }

    @GetMapping(path = "/api/v1/groups", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> list(@AuthenticationPrincipal ConsolePrincipal principal,
            @RequestParam(name = "cursor", required = false) String cursor,
            @RequestParam(name = "limit", required = false) String limit) {
        Integer size;
        try {
            size = limit == null ? null : Integer.valueOf(limit);
        } catch (NumberFormatException e) {
            return DeviceAnswers.invalid("limit");
        }
        DeviceDirectory.Page<DeviceGroups.Group> page = groups.list(principal, cursor, size);
        return ResponseEntity.ok(DeviceAnswers.page(page.items().stream().map(DeviceAnswers::group).toList(),
                page.nextCursor()));
    }

    @PostMapping(path = "/api/v1/groups", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> create(@RequestBody NameBody body, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        if (body == null) {
            return DeviceAnswers.malformed();
        }
        DeviceGroups.Result result = groups.create(principal, body.name(), RequestNumber.current(),
                request.getRemoteAddr());
        if (result instanceof DeviceGroups.Result.Done done) {
            return ResponseEntity.status(HttpStatus.CREATED).body(DeviceAnswers.group(done.group()));
        }
        return answer(result);
    }

    @PatchMapping(path = "/api/v1/groups/{id}", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> rename(@PathVariable("id") String id, @RequestBody NameBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID group = DeviceAnswers.uuid(id);
        if (group == null) {
            return DeviceAnswers.notFound();
        }
        if (body == null) {
            return DeviceAnswers.malformed();
        }
        return answer(groups.rename(principal, group, body.name(), body.revision(), RequestNumber.current(),
                request.getRemoteAddr()));
    }

    @DeleteMapping(path = "/api/v1/groups/{id}")
    ResponseEntity<?> delete(@PathVariable("id") String id,
            @RequestParam(name = "confirm", required = false) Boolean confirm,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID group = DeviceAnswers.uuid(id);
        if (group == null) {
            return DeviceAnswers.notFound();
        }
        return answer(groups.delete(principal, group, Boolean.TRUE.equals(confirm), RequestNumber.current(),
                request.getRemoteAddr()));
    }

    @PostMapping(path = "/api/v1/groups/{id}/members", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> members(@PathVariable("id") String id, @RequestBody MembersBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID group = DeviceAnswers.uuid(id);
        if (group == null) {
            return DeviceAnswers.notFound();
        }
        if (body == null) {
            return DeviceAnswers.malformed();
        }
        return answer(groups.members(principal, group, uuids(body.add(), "add"), uuids(body.remove(), "remove"),
                Boolean.TRUE.equals(body.previewOnly()), RequestNumber.current(), request.getRemoteAddr()));
    }

    private static List<UUID> uuids(List<String> values, String field) {
        if (values == null) {
            return null;
        }
        if (values.size() > 500) {
            throw new InvalidInput(field);
        }
        List<UUID> result = new ArrayList<>();
        for (String value : values) {
            UUID id = value == null ? null : DeviceAnswers.uuid(value);
            if (id == null) {
                throw new InvalidInput(field);
            }
            result.add(id);
        }
        return result;
    }

    private static ResponseEntity<?> answer(DeviceGroups.Result result) {
        return switch (result) {
            case DeviceGroups.Result.Done done -> ResponseEntity.ok(DeviceAnswers.group(done.group()));
            case DeviceGroups.Result.Deleted d -> ResponseEntity.noContent().build();
            case DeviceGroups.Result.Members m -> {
                Map<String, Object> answer = new LinkedHashMap<>();
                answer.put("affectedPolicies", m.affectedPolicies());
                answer.put("affectedDevices", m.affectedDevices());
                answer.put("changed", m.changed());
                yield ResponseEntity.ok(answer);
            }
            case DeviceGroups.Result.NotFound n -> DeviceAnswers.notFound();
            case DeviceGroups.Result.NameUsed n -> DeviceAnswers.conflict("already_exists", "Name already used.",
                    "name");
            case DeviceGroups.Result.OldRevision o -> DeviceAnswers.conflict("old_revision",
                    "Changed by someone else.", "revision");
            case DeviceGroups.Result.DeviceEnded e -> DeviceAnswers.conflict("state_conflict",
                    "A revoked or retired device cannot be added.", "add");
            case DeviceGroups.Result.ConfirmationMissing c -> DeviceAnswers.conflict("state_conflict",
                    "Policies are assigned to this group: " + String.join(", ", c.policies())
                            + ". Deleting it ends these assignments; confirm to delete.", "confirm");
        };
    }

    @ExceptionHandler(InvalidInput.class)
    ResponseEntity<ApiError> invalidInput(InvalidInput e) {
        return DeviceAnswers.invalid(e.field());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> unreadable() {
        return DeviceAnswers.malformed();
    }
}
