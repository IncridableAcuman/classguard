package uz.classguard.device.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.device.internal.DeviceDirectory;
import uz.classguard.device.internal.DeviceLifecycle;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RequestNumber;

/**
 * Device routes (SRS §6.3). Session, permission and "V" are checked before a handler runs ({@link DeviceRoutes}); the
 * organization always comes from the session. A malformed or foreign identity gives 404.
 */
@RestController
class DeviceController {

    record ReasonBody(String reason) {
    }

    /** Either {@code ownership} or {@code tags} (map 5.16, D-248), with the device's revision. */
    record ChangeBody(String ownership, java.util.List<String> tags, Long revision) {
    }

    private final DeviceDirectory directory;
    private final DeviceLifecycle lifecycle;

    DeviceController(DeviceDirectory directory, DeviceLifecycle lifecycle) {
        this.directory = directory;
        this.lifecycle = lifecycle;
    }

    @GetMapping(path = "/api/v1/devices", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> list(@AuthenticationPrincipal ConsolePrincipal principal,
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "state", required = false) String state,
            @RequestParam(name = "connection", required = false) String connection,
            @RequestParam(name = "os", required = false) String os,
            @RequestParam(name = "groupId", required = false) String groupId,
            @RequestParam(name = "roomId", required = false) String roomId,
            @RequestParam(name = "branchId", required = false) String branchId,
            @RequestParam(name = "tag", required = false) String tag,
            @RequestParam(name = "sort", required = false) String sort,
            @RequestParam(name = "cursor", required = false) String cursor,
            @RequestParam(name = "limit", required = false) String limit) {
        UUID group = null;
        if (groupId != null && (group = DeviceAnswers.uuid(groupId)) == null) {
            return DeviceAnswers.invalid("groupId");
        }
        UUID room = null;
        if (roomId != null && (room = DeviceAnswers.uuid(roomId)) == null) {
            return DeviceAnswers.invalid("roomId");
        }
        UUID branch = null;
        if (branchId != null && (branch = DeviceAnswers.uuid(branchId)) == null) {
            return DeviceAnswers.invalid("branchId");
        }
        DeviceDirectory.Page<DeviceDirectory.Listed> page = directory.list(principal, new DeviceDirectory.Filter(
                search, state, connection, os, group, room, tag, sort, cursor, number(limit), branch));
        return ResponseEntity.ok(DeviceAnswers.page(page.items().stream().map(DeviceAnswers::listed).toList(),
                page.nextCursor()));
    }

    /** Map 5.16 (D-248): the tags of the reached devices, for the tag filter. */
    @GetMapping(path = "/api/v1/device-tags", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> tags(@AuthenticationPrincipal ConsolePrincipal principal) {
        return ResponseEntity.ok(Map.of("items", directory.tags(principal).stream().map(t -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("tag", t.tag());
            item.put("devices", t.devices());
            return item;
        }).toList()));
    }

    @GetMapping(path = "/api/v1/devices/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> details(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal) {
        UUID device = DeviceAnswers.uuid(id);
        if (device == null) {
            return DeviceAnswers.notFound();
        }
        return directory.details(principal, device).<ResponseEntity<?>>map(d -> ResponseEntity.ok(
                DeviceAnswers.details(d))).orElseGet(DeviceAnswers::notFound);
    }

    @GetMapping(path = "/api/v1/devices/{id}/events", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> events(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal,
            @RequestParam(name = "type", required = false) String type,
            @RequestParam(name = "from", required = false) String from,
            @RequestParam(name = "to", required = false) String to,
            @RequestParam(name = "cursor", required = false) String cursor,
            @RequestParam(name = "limit", required = false) String limit) {
        UUID device = DeviceAnswers.uuid(id);
        if (device == null) {
            return DeviceAnswers.notFound();
        }
        return directory.events(principal, device, new DeviceDirectory.EventFilter(type, time(from, "from"),
                time(to, "to"), cursor, number(limit))).<ResponseEntity<?>>map(page -> ResponseEntity.ok(
                        DeviceAnswers.page(page.items().stream().map(e -> {
                            Map<String, Object> item = new LinkedHashMap<>();
                            item.put("id", e.id().toString());
                            item.put("time", e.time().toString());
                            item.put("type", e.type());
                            item.put("summary", e.summary());
                            return item;
                        }).toList(), page.nextCursor()))).orElseGet(DeviceAnswers::notFound);
    }

    @PatchMapping(path = "/api/v1/devices/{id}", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> change(@PathVariable("id") String id, @RequestBody ChangeBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID device = DeviceAnswers.uuid(id);
        if (device == null) {
            return DeviceAnswers.notFound();
        }
        if (body == null) {
            return DeviceAnswers.malformed();
        }
        if (body.tags() != null && body.ownership() != null) {
            return DeviceAnswers.invalid("tags");
        }
        DeviceLifecycle.Change result = body.tags() != null
                ? lifecycle.changeTags(principal, device, body.tags(), body.revision(), RequestNumber.current(),
                        request.getRemoteAddr())
                : lifecycle.changeOwnership(principal, device, body.ownership(), body.revision(),
                        RequestNumber.current(), request.getRemoteAddr());
        if (result instanceof DeviceLifecycle.Change.Done) {
            return details(id, principal);
        }
        return answer(result);
    }

    @PostMapping(path = "/api/v1/devices/{id}/revoke", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> revoke(@PathVariable("id") String id, @RequestBody ReasonBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID device = DeviceAnswers.uuid(id);
        if (device == null) {
            return DeviceAnswers.notFound();
        }
        if (body == null) {
            return DeviceAnswers.malformed();
        }
        return answer(lifecycle.revoke(principal, device, body.reason(), RequestNumber.current(),
                request.getRemoteAddr()));
    }

    @PostMapping(path = "/api/v1/devices/{id}/retire", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> retire(@PathVariable("id") String id, @RequestBody ReasonBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID device = DeviceAnswers.uuid(id);
        if (device == null) {
            return DeviceAnswers.notFound();
        }
        if (body == null) {
            return DeviceAnswers.malformed();
        }
        return answer(lifecycle.retire(principal, device, body.reason(), RequestNumber.current(),
                request.getRemoteAddr()));
    }

    private static ResponseEntity<?> answer(DeviceLifecycle.Change result) {
        return switch (result) {
            case DeviceLifecycle.Change.Done done -> {
                Map<String, Object> answer = new LinkedHashMap<>();
                answer.put("state", done.state());
                answer.put("retirementRequestedAt", DeviceAnswers.time(done.retirementRequestedAt()));
                answer.put("revision", done.revision());
                yield ResponseEntity.ok(answer);
            }
            case DeviceLifecycle.Change.NotFound n -> DeviceAnswers.notFound();
            case DeviceLifecycle.Change.StateConflict c -> DeviceAnswers.conflict("state_conflict",
                    "Not possible in the state " + c.state() + ".", null);
            case DeviceLifecycle.Change.OldRevision o -> DeviceAnswers.conflict("old_revision",
                    "Changed by someone else.", "revision");
        };
    }

    private static Integer number(String value) {
        if (value == null) {
            return null;
        }
        try {
            return Integer.valueOf(value);
        } catch (NumberFormatException e) {
            throw new InvalidInput("limit");
        }
    }

    private static Instant time(String value, String field) {
        if (value == null) {
            return null;
        }
        try {
            return Instant.parse(value);
        } catch (DateTimeParseException e) {
            throw new InvalidInput(field);
        }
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
