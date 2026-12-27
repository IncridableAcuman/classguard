package uz.classguard.device.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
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
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.device.internal.ScreenSessions;
import uz.classguard.device.internal.ScreenSessions.AgentAnswer;
import uz.classguard.device.internal.ScreenSessions.Look;
import uz.classguard.device.internal.ScreenSessions.Request;
import uz.classguard.device.internal.ScreenSessions.Session;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.DeviceKeys;
import uz.classguard.platform.api.RequestNumber;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;

/**
 * Screen viewing only with consent (map 11.7 and 11.8, D-270).
 * <ul>
 * <li>{@code POST /api/v1/devices/{id}/screen-sessions} ({@code device.manage}, fresh verification): asks for a
 * session, 201; 409 {@code device_not_active}, {@code session_open}.</li>
 * <li>{@code GET /api/v1/screen-sessions/{id}} and {@code POST .../{id}/end} ({@code device.manage}): the session of
 * the viewer who asked; {@code GET .../{id}/frame}: the latest picture ({@code image/jpeg}), 204 while there is none,
 * 409 {@code session_ended}. Only the viewer who asked sees them; others get 404.</li>
 * <li>{@code GET /api/v1/devices/{id}/screen-sessions} ({@code device.read}): the latest 20 sessions.</li>
 * <li>Agent of the device key: {@code POST /agent/v1/screen-sessions/{id}/start} ({@code {viewer, limitSeconds}},
 * 410 {@code session_ended}), {@code .../answer} {@code {accepted, reason?}}, {@code PUT .../frame} (a JPEG of at
 * most 2 MiB; 410 tells the agent to stop), {@code .../end} {@code {reason}} ({@code user} or {@code failed}).</li>
 * <li>D-272 control: {@code POST .../devices/{id}/screen-sessions} takes {@code {control: true}} to ask for mouse
 * and keyboard too. {@code POST /api/v1/screen-sessions/{id}/input} ({@code device.manage}, the viewer who asked)
 * {@code {events: [...]}}: clicks and scrolls at a place given as a share of the picture, typed text, and keys of a
 * fixed list; 409 {@code no_control}, {@code session_ended}. {@code GET /agent/v1/screen-sessions/{id}/input}: the
 * waiting inputs, after up to {@value #INPUT_WAIT_SECONDS} seconds; 410 when the session ended.</li>
 * </ul>
 */
@RestController
class ScreenSessionController {

    record AnswerBody(Boolean accepted, String reason) {
    }

    record EndBody(String reason) {
    }

    record AskBody(Boolean control) {
    }

    record InputBody(List<Map<String, Object>> events) {
    }

    static final int INPUT_WAIT_SECONDS = 10;

    private final ScreenSessions sessions;

    ScreenSessionController(ScreenSessions sessions) {
        this.sessions = sessions;
    }

    @PostMapping(path = "/api/v1/devices/{id}/screen-sessions", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> request(@PathVariable("id") String id,
            @RequestBody(required = false) AskBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID device = DeviceAnswers.uuid(id);
        if (device == null) {
            return DeviceAnswers.notFound();
        }
        boolean control = body != null && Boolean.TRUE.equals(body.control());
        return switch (sessions.request(principal, device, control, RequestNumber.current(),
                request.getRemoteAddr())) {
            case Request.Created c -> ResponseEntity.status(HttpStatus.CREATED).body(session(c.session()));
            case Request.NotFound n -> DeviceAnswers.notFound();
            case Request.NotActive n -> ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(ApiError.of("device_not_active", "The computer is not active."));
            case Request.Open o -> ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(ApiError.of("session_open", "A screen session of this computer is open."));
        };
    }

    @GetMapping(path = "/api/v1/devices/{id}/screen-sessions", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> history(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal) {
        UUID device = DeviceAnswers.uuid(id);
        if (device == null) {
            return DeviceAnswers.notFound();
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("items",
                sessions.history(principal, device).stream().map(ScreenSessionController::session).toList()));
    }

    @GetMapping(path = "/api/v1/screen-sessions/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> get(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal) {
        UUID session = DeviceAnswers.uuid(id);
        if (session == null) {
            return DeviceAnswers.notFound();
        }
        return sessions.get(principal, session).<ResponseEntity<?>>map(x -> ResponseEntity.ok()
                .cacheControl(CacheControl.noStore()).body(session(x))).orElseGet(DeviceAnswers::notFound);
    }

    @GetMapping(path = "/api/v1/screen-sessions/{id}/frame")
    ResponseEntity<?> frame(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal) {
        UUID session = DeviceAnswers.uuid(id);
        if (session == null) {
            return DeviceAnswers.notFound();
        }
        return switch (sessions.look(principal, session)) {
            case Look.Frame f -> ResponseEntity.ok().cacheControl(CacheControl.noStore())
                    .header("X-Frame-Time", f.picture().at().toString()).contentType(MediaType.IMAGE_JPEG)
                    .body(f.picture().jpeg());
            case Look.Waiting w -> ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
            case Look.Ended e -> ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(ApiError.of("session_ended", "The screen session has ended."));
            case Look.NotFound n -> DeviceAnswers.notFound();
        };
    }

    @PostMapping(path = "/api/v1/screen-sessions/{id}/end", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> end(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        UUID session = DeviceAnswers.uuid(id);
        if (session == null) {
            return DeviceAnswers.notFound();
        }
        return sessions.end(principal, session, RequestNumber.current(), request.getRemoteAddr())
                .<ResponseEntity<?>>map(x -> ResponseEntity.ok(session(x))).orElseGet(DeviceAnswers::notFound);
    }

    @PostMapping(path = "/api/v1/screen-sessions/{id}/input", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> input(@PathVariable("id") String id,
            @RequestBody InputBody body,
            @AuthenticationPrincipal ConsolePrincipal principal) {
        UUID session = DeviceAnswers.uuid(id);
        if (session == null) {
            return DeviceAnswers.notFound();
        }
        if (body == null) {
            return DeviceAnswers.malformed();
        }
        return switch (sessions.input(principal, session, body.events())) {
            case ScreenSessions.Input.Sent sent -> ResponseEntity.ok(Map.of("sent", sent.count()));
            case ScreenSessions.Input.NotFound n -> DeviceAnswers.notFound();
            case ScreenSessions.Input.Ended e -> ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(ApiError.of("session_ended", "The screen session has ended."));
            case ScreenSessions.Input.NoControl n -> ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(ApiError.of("no_control", "Control was not asked for in this session."));
            case ScreenSessions.Input.Invalid i -> DeviceAnswers.invalid(i.field());
        };
    }

    @GetMapping(path = "/agent/v1/screen-sessions/{id}/input", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> agentInput(@PathVariable("id") String id, HttpServletRequest request) {
        UUID session = DeviceAnswers.uuid(id);
        if (session == null) {
            return DeviceAnswers.notFound();
        }
        return agent(sessions.agentInput(request.getAttribute(DeviceKeys.CERTIFICATE_ATTRIBUTE), session,
                java.time.Duration.ofSeconds(INPUT_WAIT_SECONDS)));
    }

    @PostMapping(path = "/agent/v1/screen-sessions/{id}/start", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> agentStart(@PathVariable("id") String id, HttpServletRequest request) {
        UUID session = DeviceAnswers.uuid(id);
        if (session == null) {
            return DeviceAnswers.notFound();
        }
        return agent(sessions.agentStart(request.getAttribute(DeviceKeys.CERTIFICATE_ATTRIBUTE), session));
    }

    @PostMapping(path = "/agent/v1/screen-sessions/{id}/answer", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> agentAnswer(@PathVariable("id") String id, @RequestBody AnswerBody body,
            HttpServletRequest request) {
        UUID session = DeviceAnswers.uuid(id);
        if (session == null) {
            return DeviceAnswers.notFound();
        }
        if (body == null) {
            return DeviceAnswers.malformed();
        }
        return agent(sessions.agentAnswer(request.getAttribute(DeviceKeys.CERTIFICATE_ATTRIBUTE), session,
                body.accepted(), body.reason()));
    }

    @PutMapping(path = "/agent/v1/screen-sessions/{id}/frame", consumes = MediaType.IMAGE_JPEG_VALUE)
    ResponseEntity<?> agentFrame(@PathVariable("id") String id, HttpServletRequest request) throws IOException {
        UUID session = DeviceAnswers.uuid(id);
        if (session == null) {
            return DeviceAnswers.notFound();
        }
        if (request.getContentLengthLong() > ScreenSessions.MAX_FRAME) {
            return DeviceAnswers.invalid("frame");
        }
        byte[] jpeg;
        try (InputStream in = request.getInputStream()) {
            jpeg = in.readNBytes(ScreenSessions.MAX_FRAME + 1);
        }
        return agent(sessions.agentFrame(request.getAttribute(DeviceKeys.CERTIFICATE_ATTRIBUTE), session, jpeg));
    }

    @PostMapping(path = "/agent/v1/screen-sessions/{id}/end", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> agentEnd(@PathVariable("id") String id, @RequestBody EndBody body, HttpServletRequest request) {
        UUID session = DeviceAnswers.uuid(id);
        if (session == null) {
            return DeviceAnswers.notFound();
        }
        if (body == null) {
            return DeviceAnswers.malformed();
        }
        return agent(sessions.agentEnd(request.getAttribute(DeviceKeys.CERTIFICATE_ATTRIBUTE), session, body.reason()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> unreadable() {
        return DeviceAnswers.malformed();
    }

    private static ResponseEntity<?> agent(AgentAnswer answer) {
        return switch (answer) {
            case AgentAnswer.Go g -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("viewer", g.viewer());
                m.put("limitSeconds", g.limitSeconds());
                m.put("control", g.control());
                yield ResponseEntity.ok(m);
            }
            case AgentAnswer.Inputs in -> ResponseEntity.ok().cacheControl(CacheControl.noStore())
                    .body(Map.of("events", in.events()));
            case AgentAnswer.Ok o -> ResponseEntity.noContent().build();
            case AgentAnswer.Gone g -> ResponseEntity.status(HttpStatus.GONE)
                    .body(ApiError.of("session_ended", "The screen session has ended."));
            case AgentAnswer.NotFound n -> DeviceAnswers.notFound();
            case AgentAnswer.Refused r -> ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiError.of("credential_refused", "Credential refused."));
            case AgentAnswer.Invalid i -> DeviceAnswers.invalid(i.field());
        };
    }

    static Map<String, Object> session(Session x) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", x.id().toString());
        m.put("deviceId", x.device().toString());
        m.put("deviceName", x.deviceName());
        m.put("requestedByName", x.requestedByName());
        m.put("state", x.state());
        m.put("createdAt", text(x.createdAt()));
        m.put("answeredAt", text(x.answeredAt()));
        m.put("endedAt", text(x.endedAt()));
        m.put("endReason", x.endReason());
        m.put("control", x.control());
        m.put("inputs", x.inputs());
        return m;
    }

    private static String text(Instant t) {
        return t == null ? null : t.toString();
    }

    /** Route rules (D-270): asking needs device.manage and a fresh verification. */
    @Component
    static class Routes implements RouteRules {
        @Override
        public List<RouteRule> rules() {
            return List.of(
                    RouteRule.verified("POST", "/api/v1/devices/{id}/screen-sessions", "device.manage"),
                    RouteRule.permission("GET", "/api/v1/devices/{id}/screen-sessions", "device.read"),
                    RouteRule.permission("GET", "/api/v1/screen-sessions/{id}", "device.manage"),
                    RouteRule.permission("GET", "/api/v1/screen-sessions/{id}/frame", "device.manage"),
                    RouteRule.permission("POST", "/api/v1/screen-sessions/{id}/end", "device.manage"),
                    RouteRule.permission("POST", "/api/v1/screen-sessions/{id}/input", "device.manage"),
                    RouteRule.enrollment("GET", "/agent/v1/screen-sessions/{id}/input"),
                    RouteRule.enrollment("POST", "/agent/v1/screen-sessions/{id}/start"),
                    RouteRule.enrollment("POST", "/agent/v1/screen-sessions/{id}/answer"),
                    RouteRule.enrollment("PUT", "/agent/v1/screen-sessions/{id}/frame"),
                    RouteRule.enrollment("POST", "/agent/v1/screen-sessions/{id}/end"));
        }
    }
}
