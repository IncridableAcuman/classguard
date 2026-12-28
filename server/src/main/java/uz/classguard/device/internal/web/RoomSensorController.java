package uz.classguard.device.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.device.internal.RoomSensors;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RequestNumber;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;

/**
 * Room-device API routes of the AI Smart Classroom (D-277, D-276).
 * <ul>
 * <li>{@code PUT /room-devices/v1/readings} with {@code Authorization: Bearer cgr_...} and {@code {at?, people?,
 * entries?, exits?, temperature?, humidity?, co2?, light?, event?}}: 204; 401 {@code credential_refused}; 403
 * {@code organization_suspended}; 422 {@code invalid_value} with the field (a value of another kind of device
 * included); 400 for anything else, unknown fields too.</li>
 * <li>{@code GET /api/v1/room-sensors} ({@code device.read}); {@code POST} {@code {roomId, name, kind}}
 * ({@code device.manage}; 201 with the key once; 409 {@code too_many} at 500 active); {@code DELETE
 * /api/v1/room-sensors/{id}} revokes (204).</li>
 * <li>{@code GET /api/v1/room-conditions} ({@code device.read}); {@code PUT /api/v1/room-conditions/{roomId}/capacity}
 * {@code {capacity}} ({@code device.manage}; null clears; 204).</li>
 * <li>{@code GET /api/v1/room-counts?days=7|30|90&roomId=} ({@code device.read}): entries and exits per day and per
 * room reached (map 22.4).</li>
 * <li>Room alerts (map 22.3, 22.5, D-283): {@code GET /api/v1/room-alerts?state=open|closed} ({@code device.read});
 * {@code GET /api/v1/room-alert-limits} ({@code device.read}); {@code PUT} with all six limits and the revision
 * ({@code device.manage}, whole organization; 409 {@code old_revision}, 422 {@code invalid_value}).</li>
 * </ul>
 */
@RestController
class RoomSensorController {

    record NewSensor(String roomId, String name, String kind) {
    }

    record CapacityBody(Integer capacity) {
    }

    record LimitsBody(Integer co2Warning, Integer co2Critical, Integer temperatureMin, Integer temperatureMax,
            Integer humidityMin, Integer humidityMax, Long revision) {
    }

    private static final String BEARER = "Bearer ";

    private final RoomSensors sensors;

    RoomSensorController(RoomSensors sensors) {
        this.sensors = sensors;
    }

    @PutMapping(path = "/room-devices/v1/readings", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> reading(@RequestBody RoomSensors.Reading body, HttpServletRequest request) {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        String key = header != null && header.regionMatches(true, 0, BEARER, 0, BEARER.length())
                ? header.substring(BEARER.length()).strip() : null;
        return switch (sensors.read(key, body)) {
            case RoomSensors.Outcome.Stored s -> ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
            case RoomSensors.Outcome.Refused r -> ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .header(HttpHeaders.WWW_AUTHENTICATE, "Bearer realm=\"classguard\"")
                    .body(ApiError.of("credential_refused", "Credential refused."));
            case RoomSensors.Outcome.Suspended s -> ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(ApiError.of("organization_suspended", "The organization is suspended."));
            case RoomSensors.Outcome.Invalid i -> invalid(i.field());
        };
    }

    @GetMapping(path = "/api/v1/room-sensors", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> list(@AuthenticationPrincipal ConsolePrincipal principal) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(Map.of("items", sensors.sensors(principal).stream().map(RoomSensorController::sensor).toList()));
    }

    @PostMapping(path = "/api/v1/room-sensors", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> create(@RequestBody NewSensor body, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        if (body == null) {
            return malformed();
        }
        UUID room = body.roomId() == null ? null : uuid(body.roomId());
        if (room == null) {
            return invalid("roomId");
        }
        return switch (sensors.create(principal, room, body.name(), body.kind(), RequestNumber.current(),
                request.getRemoteAddr())) {
            case RoomSensors.Result.Created c -> {
                Map<String, Object> out = sensor(c.sensor());
                out.put("key", c.value());
                yield ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(out);
            }
            case RoomSensors.Result.NotFound n -> ResponseEntity.unprocessableContent()
                    .body(new ApiError("invalid_value", "Invalid value.", "roomId", RequestNumber.current()));
            case RoomSensors.Result.TooMany t -> ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(ApiError.of("too_many", "Too many active sensors."));
            case RoomSensors.Result.Invalid i -> invalid(i.field());
            case RoomSensors.Result.Done d -> ResponseEntity.internalServerError().build();
        };
    }

    @DeleteMapping(path = "/api/v1/room-sensors/{id}")
    ResponseEntity<?> revoke(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        UUID sensor = uuid(id);
        if (sensor == null) {
            return notFound();
        }
        return switch (sensors.revoke(principal, sensor, RequestNumber.current(), request.getRemoteAddr())) {
            case RoomSensors.Result.Done d -> ResponseEntity.noContent().build();
            default -> notFound();
        };
    }

    @GetMapping(path = "/api/v1/room-conditions", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> conditions(@AuthenticationPrincipal ConsolePrincipal principal) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("items", sensors.conditions(principal).stream().map(RoomSensorController::condition).toList());
        out.put("limits", limits(sensors.limits(principal)));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(out);
    }

    @GetMapping(path = "/api/v1/room-alert-limits", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> alertLimits(@AuthenticationPrincipal ConsolePrincipal principal) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(limits(sensors.limits(principal)));
    }

    @PutMapping(path = "/api/v1/room-alert-limits", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> changeAlertLimits(@RequestBody LimitsBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        if (body == null) {
            return malformed();
        }
        return switch (sensors.changeLimits(principal, body.co2Warning(), body.co2Critical(), body.temperatureMin(),
                body.temperatureMax(), body.humidityMin(), body.humidityMax(), body.revision(),
                RequestNumber.current(), request.getRemoteAddr())) {
            case RoomSensors.LimitsChange.Done d -> ResponseEntity.ok().cacheControl(CacheControl.noStore())
                    .body(limits(d.limits()));
            case RoomSensors.LimitsChange.OldRevision o -> ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(new ApiError("old_revision", "Changed by someone else.", "revision", RequestNumber.current()));
            case RoomSensors.LimitsChange.Invalid i -> invalid(i.field());
        };
    }

    @GetMapping(path = "/api/v1/room-counts", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> counts(@org.springframework.web.bind.annotation.RequestParam(name = "days",
            defaultValue = "30") String days, @org.springframework.web.bind.annotation.RequestParam(name = "roomId",
            required = false) String roomId, @AuthenticationPrincipal ConsolePrincipal principal) {
        int range;
        try {
            range = Integer.parseInt(days);
        } catch (NumberFormatException e) {
            return invalid("days");
        }
        if (!RoomSensors.COUNT_RANGES.contains(range)) {
            return invalid("days");
        }
        UUID room = null;
        if (roomId != null) {
            room = uuid(roomId);
            if (room == null) {
                return invalid("roomId");
            }
        }
        RoomSensors.Counts c = sensors.counts(principal, range, room);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("from", c.from());
        out.put("to", c.to());
        out.put("byDay", c.byDay().stream().map(d -> Map.of("day", d.day(), "entries", d.entries(), "exits",
                d.exits())).toList());
        out.put("byRoom", c.byRoom().stream().map(r -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("roomId", r.roomId().toString());
            m.put("roomName", r.roomName());
            m.put("branchName", r.branchName());
            m.put("entries", r.entries());
            m.put("exits", r.exits());
            return m;
        }).toList());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(out);
    }

    @GetMapping(path = "/api/v1/room-alerts", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> alerts(@org.springframework.web.bind.annotation.RequestParam(name = "state",
            defaultValue = "open") String state, @AuthenticationPrincipal ConsolePrincipal principal) {
        if (!"open".equals(state) && !"closed".equals(state)) {
            return invalid("state");
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("items",
                sensors.alerts(principal, "open".equals(state)).stream().map(RoomSensorController::alert).toList()));
    }

    private static Map<String, Object> limits(uz.classguard.device.internal.RoomAlerts.Limits l) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("co2Warning", l.co2Warning());
        m.put("co2Critical", l.co2Critical());
        m.put("temperatureMin", l.temperatureMin());
        m.put("temperatureMax", l.temperatureMax());
        m.put("humidityMin", l.humidityMin());
        m.put("humidityMax", l.humidityMax());
        m.put("revision", l.revision());
        m.put("changedAt", l.changedAt() == null ? null : l.changedAt().toString());
        m.put("changedByName", l.changedByName());
        return m;
    }

    private static Map<String, Object> alert(RoomSensors.RoomAlert a) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", a.id().toString());
        m.put("roomId", a.roomId().toString());
        m.put("roomName", a.roomName());
        m.put("branchName", a.branchName());
        m.put("kind", a.kind());
        m.put("level", a.level());
        m.put("openedAt", a.openedAt().toString());
        m.put("seenAt", a.seenAt().toString());
        m.put("closedAt", a.closedAt() == null ? null : a.closedAt().toString());
        return m;
    }

    @PutMapping(path = "/api/v1/room-conditions/{roomId}/capacity", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> capacity(@PathVariable("roomId") String roomId, @RequestBody CapacityBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID room = uuid(roomId);
        if (room == null) {
            return notFound();
        }
        if (body == null) {
            return malformed();
        }
        return switch (sensors.capacity(principal, room, body.capacity(), RequestNumber.current(),
                request.getRemoteAddr())) {
            case RoomSensors.Result.Done d -> ResponseEntity.noContent().build();
            case RoomSensors.Result.Invalid i -> invalid(i.field());
            default -> notFound();
        };
    }

    private static Map<String, Object> sensor(RoomSensors.Sensor s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", s.id().toString());
        m.put("roomId", s.roomId().toString());
        m.put("roomName", s.roomName());
        m.put("name", s.name());
        m.put("kind", s.kind());
        m.put("prefix", s.prefix());
        m.put("createdAt", s.createdAt().toString());
        m.put("createdByName", s.createdByName());
        m.put("lastSeenAt", s.lastSeenAt() == null ? null : s.lastSeenAt().toString());
        m.put("revokedAt", s.revokedAt() == null ? null : s.revokedAt().toString());
        return m;
    }

    private static Map<String, Object> condition(RoomSensors.Condition c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("roomId", c.roomId().toString());
        m.put("roomName", c.roomName());
        m.put("branchId", c.branchId().toString());
        m.put("branchName", c.branchName());
        m.put("capacity", c.capacity());
        m.put("people", c.people());
        m.put("occupancy", c.occupancy());
        m.put("peopleAt", c.peopleAt() == null ? null : c.peopleAt().toString());
        m.put("entriesToday", c.entriesToday());
        m.put("exitsToday", c.exitsToday());
        m.put("temperature", c.temperature());
        m.put("humidity", c.humidity());
        m.put("co2", c.co2());
        m.put("light", c.light());
        m.put("environmentAt", c.environmentAt() == null ? null : c.environmentAt().toString());
        m.put("warnings", c.warnings().stream().map(w -> Map.of("kind", w.kind(), "level", w.level())).toList());
        m.put("events", c.events().stream().map(e -> Map.of("kind", e.kind(), "at", e.at().toString())).toList());
        m.put("sensors", c.sensors());
        m.put("lastSeenAt", c.lastSeenAt() == null ? null : c.lastSeenAt().toString());
        return m;
    }

    private static UUID uuid(String value) {
        if (value == null || value.length() != 36) {
            return null;
        }
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static ResponseEntity<ApiError> invalid(String field) {
        return ResponseEntity.unprocessableContent().body(new ApiError("invalid_value", "Invalid value.", field,
                RequestNumber.current()));
    }

    private static ResponseEntity<ApiError> notFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiError.of("not_found", "Not found."));
    }

    private static ResponseEntity<ApiError> malformed() {
        return ResponseEntity.badRequest().body(ApiError.of("malformed", "Malformed request."));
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
            return List.of(RouteRule.open("PUT", "/room-devices/v1/readings"),
                    RouteRule.permission("GET", "/api/v1/room-sensors", "device.read"),
                    RouteRule.permission("POST", "/api/v1/room-sensors", "device.manage"),
                    RouteRule.permission("DELETE", "/api/v1/room-sensors/{id}", "device.manage"),
                    RouteRule.permission("GET", "/api/v1/room-conditions", "device.read"),
                    RouteRule.permission("PUT", "/api/v1/room-conditions/{roomId}/capacity", "device.manage"),
                    RouteRule.permission("GET", "/api/v1/room-alerts", "device.read"),
                    RouteRule.permission("GET", "/api/v1/room-counts", "device.read"),
                    RouteRule.permission("GET", "/api/v1/room-alert-limits", "device.read"),
                    RouteRule.permission("PUT", "/api/v1/room-alert-limits", "device.manage").wholeOrganization());
        }
    }
}
