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
import uz.classguard.device.internal.DeviceDepartments;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RequestNumber;

/** Department routes (map item 3.10, D-190). */
@RestController
class DepartmentController {

    record DepartmentBody(String name, String description, Long revision) {
    }

    record ChangeBody(List<String> add, List<String> remove) {
    }

    private final DeviceDepartments departments;

    DepartmentController(DeviceDepartments departments) {
        this.departments = departments;
    }

    @GetMapping(path = "/api/v1/departments", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> list(@AuthenticationPrincipal ConsolePrincipal principal) {
        return ResponseEntity.ok(Map.of("items",
                departments.list(principal).stream().map(DepartmentController::department).toList()));
    }

    @PostMapping(path = "/api/v1/departments", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> create(@RequestBody DepartmentBody body, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        if (body == null) {
            return DeviceAnswers.malformed();
        }
        return answer(departments.create(principal, body.name(), body.description(), RequestNumber.current(),
                request.getRemoteAddr()), HttpStatus.CREATED);
    }

    @GetMapping(path = "/api/v1/departments/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> details(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal) {
        UUID department = DeviceAnswers.uuid(id);
        if (department == null) {
            return DeviceAnswers.notFound();
        }
        return departments.details(principal, department).<ResponseEntity<?>>map(d -> {
            Map<String, Object> item = department(d.department());
            item.put("rooms", d.rooms().stream().map(r -> {
                Map<String, Object> room = new LinkedHashMap<>();
                room.put("id", r.id().toString());
                room.put("name", r.name());
                room.put("branchId", r.branchId().toString());
                room.put("branchName", r.branchName());
                return room;
            }).toList());
            item.put("members", d.members() == null ? null : d.members().stream().map(m -> {
                Map<String, Object> member = new LinkedHashMap<>();
                member.put("id", m.id().toString());
                member.put("name", m.name());
                member.put("email", m.email());
                return member;
            }).toList());
            return ResponseEntity.ok(item);
        }).orElseGet(DeviceAnswers::notFound);
    }

    @PatchMapping(path = "/api/v1/departments/{id}", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> change(@PathVariable("id") String id, @RequestBody DepartmentBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID department = DeviceAnswers.uuid(id);
        if (department == null) {
            return DeviceAnswers.notFound();
        }
        if (body == null) {
            return DeviceAnswers.malformed();
        }
        return answer(departments.change(principal, department, body.name(), body.description(), body.revision(),
                RequestNumber.current(), request.getRemoteAddr()), HttpStatus.OK);
    }

    @DeleteMapping(path = "/api/v1/departments/{id}")
    ResponseEntity<?> delete(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        UUID department = DeviceAnswers.uuid(id);
        if (department == null) {
            return DeviceAnswers.notFound();
        }
        return answer(departments.delete(principal, department, RequestNumber.current(), request.getRemoteAddr()),
                HttpStatus.OK);
    }

    @PostMapping(path = "/api/v1/departments/{id}/rooms", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> rooms(@PathVariable("id") String id, @RequestBody ChangeBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID department = DeviceAnswers.uuid(id);
        if (department == null) {
            return DeviceAnswers.notFound();
        }
        if (body == null) {
            return DeviceAnswers.malformed();
        }
        return answer(departments.rooms(principal, department, uuids(body.add(), "add"), uuids(body.remove(), "remove"),
                RequestNumber.current(), request.getRemoteAddr()), HttpStatus.OK);
    }

    @PostMapping(path = "/api/v1/departments/{id}/members", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> members(@PathVariable("id") String id, @RequestBody ChangeBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID department = DeviceAnswers.uuid(id);
        if (department == null) {
            return DeviceAnswers.notFound();
        }
        if (body == null) {
            return DeviceAnswers.malformed();
        }
        return answer(departments.members(principal, department, uuids(body.add(), "add"),
                uuids(body.remove(), "remove"), RequestNumber.current(), request.getRemoteAddr()), HttpStatus.OK);
    }

    static Map<String, Object> department(DeviceDepartments.Department d) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", d.id().toString());
        item.put("name", d.name());
        item.put("description", d.description());
        item.put("roomCount", d.roomCount());
        item.put("memberCount", d.memberCount());
        item.put("revision", d.revision());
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

    private static ResponseEntity<?> answer(DeviceDepartments.Result result, HttpStatus done) {
        return switch (result) {
            case DeviceDepartments.Result.Done d -> ResponseEntity.status(done).body(department(d.department()));
            case DeviceDepartments.Result.Deleted d -> ResponseEntity.noContent().build();
            case DeviceDepartments.Result.Changed c -> {
                Map<String, Object> answer = new LinkedHashMap<>();
                answer.put("affected", c.affected());
                answer.put("changed", c.changed());
                yield ResponseEntity.ok(answer);
            }
            case DeviceDepartments.Result.NotFound n -> DeviceAnswers.notFound();
            case DeviceDepartments.Result.NameUsed n -> DeviceAnswers.conflict("already_exists", "Name already used.",
                    "name");
            case DeviceDepartments.Result.OldRevision o -> DeviceAnswers.conflict("old_revision",
                    "Changed by someone else.", "revision");
            case DeviceDepartments.Result.UserNotActive u -> DeviceAnswers.conflict("state_conflict",
                    "A disabled user cannot be added.", "add");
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
