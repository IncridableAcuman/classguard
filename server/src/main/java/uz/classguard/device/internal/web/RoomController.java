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
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.device.internal.DeviceRooms;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RequestNumber;

/**
 * Branch and room routes (classroom track C-1, D-165). The devices of a room are read with
 * {@code GET /api/v1/devices?roomId=}.
 */
@RestController
class RoomController {

    record NameBody(String name, Long revision) {
    }

    record DevicesBody(List<String> add, List<String> remove) {
    }

    private final DeviceRooms rooms;

    RoomController(DeviceRooms rooms) {
        this.rooms = rooms;
    }

    @GetMapping(path = "/api/v1/branches", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> list(@AuthenticationPrincipal ConsolePrincipal principal) {
        return ResponseEntity.ok(Map.of("items", rooms.list(principal).stream().map(RoomController::branch).toList()));
    }

    @PostMapping(path = "/api/v1/branches", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> createBranch(@RequestBody NameBody body, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        if (body == null) {
            return DeviceAnswers.malformed();
        }
        return answer(rooms.createBranch(principal, body.name(), RequestNumber.current(), request.getRemoteAddr()),
                HttpStatus.CREATED);
    }

    @PatchMapping(path = "/api/v1/branches/{id}", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> renameBranch(@PathVariable("id") String id, @RequestBody NameBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID branch = DeviceAnswers.uuid(id);
        if (branch == null) {
            return DeviceAnswers.notFound();
        }
        if (body == null) {
            return DeviceAnswers.malformed();
        }
        return answer(rooms.renameBranch(principal, branch, body.name(), body.revision(), RequestNumber.current(),
                request.getRemoteAddr()), HttpStatus.OK);
    }

    @DeleteMapping(path = "/api/v1/branches/{id}")
    ResponseEntity<?> deleteBranch(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        UUID branch = DeviceAnswers.uuid(id);
        if (branch == null) {
            return DeviceAnswers.notFound();
        }
        return answer(rooms.deleteBranch(principal, branch, RequestNumber.current(), request.getRemoteAddr()),
                HttpStatus.OK);
    }

    @PostMapping(path = "/api/v1/branches/{id}/rooms", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> createRoom(@PathVariable("id") String id, @RequestBody NameBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID branch = DeviceAnswers.uuid(id);
        if (branch == null) {
            return DeviceAnswers.notFound();
        }
        if (body == null) {
            return DeviceAnswers.malformed();
        }
        return answer(rooms.createRoom(principal, branch, body.name(), RequestNumber.current(),
                request.getRemoteAddr()), HttpStatus.CREATED);
    }

    @GetMapping(path = "/api/v1/rooms/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> room(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal) {
        UUID room = DeviceAnswers.uuid(id);
        if (room == null) {
            return DeviceAnswers.notFound();
        }
        return rooms.room(principal, room).<ResponseEntity<?>>map(r -> ResponseEntity.ok(room(r)))
                .orElseGet(DeviceAnswers::notFound);
    }

    @PatchMapping(path = "/api/v1/rooms/{id}", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> renameRoom(@PathVariable("id") String id, @RequestBody NameBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID room = DeviceAnswers.uuid(id);
        if (room == null) {
            return DeviceAnswers.notFound();
        }
        if (body == null) {
            return DeviceAnswers.malformed();
        }
        return answer(rooms.renameRoom(principal, room, body.name(), body.revision(), RequestNumber.current(),
                request.getRemoteAddr()), HttpStatus.OK);
    }

    @DeleteMapping(path = "/api/v1/rooms/{id}")
    ResponseEntity<?> deleteRoom(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        UUID room = DeviceAnswers.uuid(id);
        if (room == null) {
            return DeviceAnswers.notFound();
        }
        return answer(rooms.deleteRoom(principal, room, RequestNumber.current(), request.getRemoteAddr()),
                HttpStatus.OK);
    }

    @PostMapping(path = "/api/v1/rooms/{id}/devices", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> devices(@PathVariable("id") String id, @RequestBody DevicesBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID room = DeviceAnswers.uuid(id);
        if (room == null) {
            return DeviceAnswers.notFound();
        }
        if (body == null) {
            return DeviceAnswers.malformed();
        }
        return answer(rooms.devices(principal, room, uuids(body.add(), "add"), uuids(body.remove(), "remove"),
                RequestNumber.current(), request.getRemoteAddr()), HttpStatus.OK);
    }

    static Map<String, Object> branch(DeviceRooms.Branch b) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", b.id().toString());
        item.put("name", b.name());
        item.put("rooms", b.rooms().stream().map(RoomController::room).toList());
        item.put("buildings", b.buildings().stream().map(RoomController::building).toList());
        item.put("revision", b.revision());
        return item;
    }

    static Map<String, Object> room(DeviceRooms.Room r) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", r.id().toString());
        item.put("branchId", r.branchId().toString());
        item.put("name", r.name());
        item.put("buildingId", r.buildingId() == null ? null : r.buildingId().toString());
        item.put("floorId", r.floorId() == null ? null : r.floorId().toString());
        item.put("departmentId", r.departmentId() == null ? null : r.departmentId().toString());
        item.put("deviceCount", r.deviceCount());
        item.put("revision", r.revision());
        return item;
    }

    static Map<String, Object> building(DeviceRooms.Building b) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", b.id().toString());
        item.put("branchId", b.branchId().toString());
        item.put("name", b.name());
        item.put("floors", b.floors().stream().map(RoomController::floor).toList());
        item.put("revision", b.revision());
        return item;
    }

    static Map<String, Object> floor(DeviceRooms.Floor f) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", f.id().toString());
        item.put("buildingId", f.buildingId().toString());
        item.put("name", f.name());
        item.put("level", f.level());
        item.put("revision", f.revision());
        return item;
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

    private static ResponseEntity<?> answer(DeviceRooms.Result result, HttpStatus done) {
        return switch (result) {
            case DeviceRooms.Result.BranchDone b -> ResponseEntity.status(done).body(branch(b.branch()));
            case DeviceRooms.Result.RoomDone r -> ResponseEntity.status(done).body(room(r.room()));
            case DeviceRooms.Result.Deleted d -> ResponseEntity.noContent().build();
            case DeviceRooms.Result.Devices d -> {
                Map<String, Object> answer = new LinkedHashMap<>();
                answer.put("affectedDevices", d.affectedDevices());
                answer.put("changed", d.changed());
                yield ResponseEntity.ok(answer);
            }
            case DeviceRooms.Result.NotFound n -> DeviceAnswers.notFound();
            case DeviceRooms.Result.NameUsed n -> DeviceAnswers.conflict("already_exists", "Name already used.",
                    "name");
            case DeviceRooms.Result.OldRevision o -> DeviceAnswers.conflict("old_revision",
                    "Changed by someone else.", "revision");
            case DeviceRooms.Result.DeviceEnded e -> DeviceAnswers.conflict("state_conflict",
                    "A revoked or retired device cannot be added.", "add");
            case DeviceRooms.Result.HasRooms h -> DeviceAnswers.conflict("state_conflict",
                    "The branch still has " + h.rooms() + " room(s). Delete them first.", "rooms");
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
