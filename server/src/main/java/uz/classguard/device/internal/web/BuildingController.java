package uz.classguard.device.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.device.internal.DeviceBuildings;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RequestNumber;

/** Building, floor and room place routes (map items 3.7 to 3.9, D-189); read through {@code GET /api/v1/branches}. */
@RestController
class BuildingController {

    record NameBody(String name, Long revision) {
    }

    record FloorBody(String name, Integer level, Long revision) {
    }

    record PlaceBody(String buildingId, String floorId, Long revision) {
    }

    private final DeviceBuildings buildings;

    BuildingController(DeviceBuildings buildings) {
        this.buildings = buildings;
    }

    @PostMapping(path = "/api/v1/branches/{id}/buildings", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> createBuilding(@PathVariable("id") String id, @RequestBody NameBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID branch = DeviceAnswers.uuid(id);
        if (branch == null) {
            return DeviceAnswers.notFound();
        }
        if (body == null) {
            return DeviceAnswers.malformed();
        }
        return answer(buildings.createBuilding(principal, branch, body.name(), RequestNumber.current(),
                request.getRemoteAddr()), HttpStatus.CREATED);
    }

    @PatchMapping(path = "/api/v1/buildings/{id}", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> renameBuilding(@PathVariable("id") String id, @RequestBody NameBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID building = DeviceAnswers.uuid(id);
        if (building == null) {
            return DeviceAnswers.notFound();
        }
        if (body == null) {
            return DeviceAnswers.malformed();
        }
        return answer(buildings.renameBuilding(principal, building, body.name(), body.revision(),
                RequestNumber.current(), request.getRemoteAddr()), HttpStatus.OK);
    }

    @DeleteMapping(path = "/api/v1/buildings/{id}")
    ResponseEntity<?> deleteBuilding(@PathVariable("id") String id,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID building = DeviceAnswers.uuid(id);
        if (building == null) {
            return DeviceAnswers.notFound();
        }
        return answer(buildings.deleteBuilding(principal, building, RequestNumber.current(), request.getRemoteAddr()),
                HttpStatus.OK);
    }

    @PostMapping(path = "/api/v1/buildings/{id}/floors", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> createFloor(@PathVariable("id") String id, @RequestBody FloorBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID building = DeviceAnswers.uuid(id);
        if (building == null) {
            return DeviceAnswers.notFound();
        }
        if (body == null) {
            return DeviceAnswers.malformed();
        }
        return answer(buildings.createFloor(principal, building, body.name(), body.level(), RequestNumber.current(),
                request.getRemoteAddr()), HttpStatus.CREATED);
    }

    @PatchMapping(path = "/api/v1/floors/{id}", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> changeFloor(@PathVariable("id") String id, @RequestBody FloorBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID floor = DeviceAnswers.uuid(id);
        if (floor == null) {
            return DeviceAnswers.notFound();
        }
        if (body == null) {
            return DeviceAnswers.malformed();
        }
        return answer(buildings.changeFloor(principal, floor, body.name(), body.level(), body.revision(),
                RequestNumber.current(), request.getRemoteAddr()), HttpStatus.OK);
    }

    @DeleteMapping(path = "/api/v1/floors/{id}")
    ResponseEntity<?> deleteFloor(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        UUID floor = DeviceAnswers.uuid(id);
        if (floor == null) {
            return DeviceAnswers.notFound();
        }
        return answer(buildings.deleteFloor(principal, floor, RequestNumber.current(), request.getRemoteAddr()),
                HttpStatus.OK);
    }

    @PutMapping(path = "/api/v1/rooms/{id}/place", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> place(@PathVariable("id") String id, @RequestBody PlaceBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID room = DeviceAnswers.uuid(id);
        if (room == null) {
            return DeviceAnswers.notFound();
        }
        if (body == null) {
            return DeviceAnswers.malformed();
        }
        return answer(buildings.place(principal, room, optional(body.buildingId(), "buildingId"),
                optional(body.floorId(), "floorId"), body.revision(), RequestNumber.current(),
                request.getRemoteAddr()), HttpStatus.OK);
    }

    private static UUID optional(String value, String field) {
        if (value == null) {
            return null;
        }
        UUID id = DeviceAnswers.uuid(value);
        if (id == null) {
            throw new InvalidInput(field);
        }
        return id;
    }

    private static ResponseEntity<?> answer(DeviceBuildings.Result result, HttpStatus done) {
        return switch (result) {
            case DeviceBuildings.Result.BuildingDone b -> ResponseEntity.status(done)
                    .body(RoomController.building(b.building()));
            case DeviceBuildings.Result.FloorDone f -> ResponseEntity.status(done).body(RoomController.floor(f.floor()));
            case DeviceBuildings.Result.RoomDone r -> ResponseEntity.status(done).body(RoomController.room(r.room()));
            case DeviceBuildings.Result.Deleted d -> ResponseEntity.noContent().build();
            case DeviceBuildings.Result.NotFound n -> DeviceAnswers.notFound();
            case DeviceBuildings.Result.NameUsed n -> DeviceAnswers.conflict("already_exists", "Name already used.",
                    "name");
            case DeviceBuildings.Result.OldRevision o -> DeviceAnswers.conflict("old_revision",
                    "Changed by someone else.", "revision");
            case DeviceBuildings.Result.NotEmpty e -> DeviceAnswers.conflict("state_conflict",
                    "Still has " + e.count() + " " + e.what() + ". Move or delete them first.", e.what());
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
