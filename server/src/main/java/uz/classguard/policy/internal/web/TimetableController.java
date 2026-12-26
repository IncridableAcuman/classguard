package uz.classguard.policy.internal.web;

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
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RequestNumber;
import uz.classguard.policy.internal.PolicyInvalid;
import uz.classguard.policy.internal.Timetables;

/**
 * Lesson timetable routes (classroom track C-3, D-168). Times are {@code HH:MM} of the organization's time zone;
 * 422 {@code invalid_value} names the field, for example {@code lessons[2].end} or {@code lessons[3]} for an overlap.
 */
@RestController
class TimetableController {

    record LessonBody(Integer weekday, String start, String end, String ruleSetId) {
    }

    record TimetableBody(List<LessonBody> lessons, Long revision) {
    }

    record ZoneBody(String timeZone, Long revision) {
    }

    private final Timetables timetables;

    TimetableController(Timetables timetables) {
        this.timetables = timetables;
    }

    @GetMapping(path = "/api/v1/rooms/{id}/timetable", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> timetable(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal) {
        UUID room = uuid(id);
        if (room == null) {
            return notFound();
        }
        return timetables.timetable(principal, room).<ResponseEntity<?>>map(t -> ResponseEntity.ok(body(t)))
                .orElseGet(TimetableController::notFound);
    }

    @PutMapping(path = "/api/v1/rooms/{id}/timetable", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> replace(@PathVariable("id") String id, @RequestBody TimetableBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID room = uuid(id);
        if (room == null) {
            return notFound();
        }
        if (body == null) {
            return malformed();
        }
        if (body.lessons() == null) {
            return invalid("lessons");
        }
        List<Timetables.NewLesson> lessons = new ArrayList<>();
        for (int i = 0; i < body.lessons().size(); i++) {
            LessonBody l = body.lessons().get(i);
            if (l == null) {
                return invalid("lessons[" + (i + 1) + "]");
            }
            UUID set = l.ruleSetId() == null ? null : uuid(l.ruleSetId());
            if (set == null) {
                return invalid("lessons[" + (i + 1) + "].ruleSetId");
            }
            lessons.add(new Timetables.NewLesson(l.weekday(), l.start(), l.end(), set));
        }
        return answer(timetables.replace(principal, room, lessons, body.revision(), RequestNumber.current(),
                request.getRemoteAddr()));
    }

    @GetMapping(path = "/api/v1/timetable-settings", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> zone(@AuthenticationPrincipal ConsolePrincipal principal) {
        Timetables.Zone zone = timetables.zone(principal);
        return ResponseEntity.ok(Map.of("timeZone", zone.timeZone(), "revision", zone.revision()));
    }

    @PutMapping(path = "/api/v1/timetable-settings", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> changeZone(@RequestBody ZoneBody body, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        if (body == null) {
            return malformed();
        }
        return answer(timetables.changeZone(principal, body.timeZone(), body.revision(), RequestNumber.current(),
                request.getRemoteAddr()));
    }

    private static ResponseEntity<?> answer(Timetables.Result result) {
        return switch (result) {
            case Timetables.Result.Done d -> ResponseEntity.ok(body(d.timetable()));
            case Timetables.Result.ZoneDone z -> ResponseEntity.ok(Map.of("timeZone", z.zone().timeZone(), "revision",
                    z.zone().revision()));
            case Timetables.Result.NotFound n -> notFound();
            case Timetables.Result.OldRevision o -> ResponseEntity.status(HttpStatus.CONFLICT).body(new ApiError(
                    "old_revision", "Changed by someone else.", "revision", RequestNumber.current()));
            case Timetables.Result.Invalid i -> invalid(i.field());
            case Timetables.Result.NotPublished p -> ResponseEntity.status(HttpStatus.CONFLICT).body(new ApiError(
                    "state_conflict", "Publish a version of this rule set first.", p.field(), RequestNumber.current()));
        };
    }

    static Map<String, Object> body(Timetables.Timetable t) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("roomId", t.roomId().toString());
        item.put("roomName", t.roomName());
        item.put("timeZone", t.timeZone());
        item.put("outsideLessons", ref(t.outsideLessons()));
        List<Map<String, Object>> lessons = new ArrayList<>();
        for (Timetables.Lesson l : t.lessons()) {
            Map<String, Object> lesson = new LinkedHashMap<>();
            lesson.put("id", l.id().toString());
            lesson.put("weekday", l.weekday());
            lesson.put("start", l.start().toString());
            lesson.put("end", l.end().toString());
            lesson.put("ruleSet", ref(l.ruleSet()));
            lessons.add(lesson);
        }
        item.put("lessons", lessons);
        item.put("revision", t.revision());
        Map<String, Object> now = new LinkedHashMap<>();
        now.put("ruleSet", ref(t.now().ruleSet()));
        now.put("lesson", t.now().lesson() == null ? null : t.now().lesson().toString());
        now.put("until", t.now().until() == null ? null : t.now().until().toString());
        item.put("now", now);
        return item;
    }

    private static Map<String, Object> ref(Timetables.Ref ref) {
        if (ref == null) {
            return null;
        }
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", ref.id().toString());
        item.put("name", ref.name());
        return item;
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
