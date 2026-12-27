package uz.classguard.device.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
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
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.device.internal.DeviceTasks;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.DeviceKeys;
import uz.classguard.platform.api.RequestNumber;

/**
 * Typed device task routes (map section 11, D-200, D-201; FR-AGENT-006).
 * <ul>
 * <li>{@code POST /api/v1/devices/{id}/tasks} {@code {kind, command?}}: 201 with the task; 404 unknown or unreached
 * device; 409 {@code device_not_active}; 422 {@code invalid_value} for kind or command.</li>
 * <li>{@code POST /api/v1/rooms/{id}/tasks} {@code {kind}}: 201 with the tasks and the number of skipped devices; 409
 * {@code device_not_active} when no device of the room is active.</li>
 * <li>{@code POST /api/v1/devices/{id}/inventory-request} (FR-INV-001, D-239; {@code device.manage} without a fresh
 * verification, SRS §6.3): a task of kind {@code inventory}; 201 {@code {taskId}}, 404, 409 {@code device_not_active}.
 * The agent reports within a few minutes while online; the inventory card then shows the new collection time.</li>
 * <li>{@code GET /api/v1/devices/{id}/tasks}: the last 50 tasks with results and {@code signingKeyId}, the key that
 * signs tasks or {@code null} while tasks go unsigned (D-256); {@code POST
 * /api/v1/device-tasks/{id}/cancel}: 200, 404, 409 {@code state_conflict} when it is no longer waiting.</li>
 * <li>{@code GET /agent/v1/tasks}, {@code POST /agent/v1/tasks/{id}/result} {@code {result, message?, output?}}: on the
 * agent name with the device key; each task carries {@code signed {document, signature, keyId}} (D-256) or
 * {@code signed: null} without a signing key; 401 {@code credential_refused}, 403 {@code organization_suspended}, 409
 * {@code device_not_active}, 404 for a task the device does not have open.</li>
 * </ul>
 */
@RestController
class DeviceTaskController {

    /** {@code minutes} and {@code message}: only for {@code screen_lock} (D-280). */
    record CreateBody(String kind, String command, Integer minutes, String message) {
    }

    record ResultBody(String result, String message, String output) {
    }

    private final DeviceTasks tasks;

    DeviceTaskController(DeviceTasks tasks) {
        this.tasks = tasks;
    }

    @PostMapping(path = "/api/v1/devices/{id}/tasks", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> forDevice(@PathVariable("id") String id, @RequestBody CreateBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID device = DeviceAnswers.uuid(id);
        if (device == null) {
            return DeviceAnswers.notFound();
        }
        if (body == null) {
            return DeviceAnswers.malformed();
        }
        return created(tasks.forDevice(principal, device, body.kind(), body.command(),
                new DeviceTasks.LockOptions(body.minutes(), body.message()), RequestNumber.current(),
                request.getRemoteAddr()), false);
    }

    @PostMapping(path = "/api/v1/devices/{id}/inventory-request", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> inventoryRequest(@PathVariable("id") String id,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID device = DeviceAnswers.uuid(id);
        if (device == null) {
            return DeviceAnswers.notFound();
        }
        DeviceTasks.Creation creation = tasks.forDevice(principal, device, "inventory", null,
                RequestNumber.current(), request.getRemoteAddr());
        if (creation instanceof DeviceTasks.Creation.Created c) {
            return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("taskId", c.tasks().get(0).id().toString()));
        }
        return created(creation, false);
    }

    @PostMapping(path = "/api/v1/rooms/{id}/tasks", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> forRoom(@PathVariable("id") String id, @RequestBody CreateBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID room = DeviceAnswers.uuid(id);
        if (room == null) {
            return DeviceAnswers.notFound();
        }
        if (body == null) {
            return DeviceAnswers.malformed();
        }
        if (body.command() != null) {
            return DeviceAnswers.invalid("command");
        }
        return created(tasks.forRoom(principal, room, body.kind(),
                new DeviceTasks.LockOptions(body.minutes(), body.message()), RequestNumber.current(),
                request.getRemoteAddr()), true);
    }

    @GetMapping(path = "/api/v1/devices/{id}/tasks", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> list(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal) {
        UUID device = DeviceAnswers.uuid(id);
        if (device == null) {
            return DeviceAnswers.notFound();
        }
        return tasks.list(principal, device).<ResponseEntity<?>>map(list -> {
            Map<String, Object> body = new HashMap<>();
            body.put("items", list.stream().map(DeviceTaskController::task).toList());
            body.put("catalog", DeviceTasks.CATALOG);
            body.put("signingKeyId", tasks.signingKeyId());
            return ResponseEntity.ok(body);
        }).orElseGet(DeviceAnswers::notFound);
    }

    @PostMapping(path = "/api/v1/device-tasks/{id}/cancel", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> cancel(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        UUID task = DeviceAnswers.uuid(id);
        if (task == null) {
            return DeviceAnswers.notFound();
        }
        return switch (tasks.cancel(principal, task, RequestNumber.current(), request.getRemoteAddr())) {
            case DeviceTasks.Cancellation.Cancelled c -> ResponseEntity.ok(task(c.task()));
            case DeviceTasks.Cancellation.NotFound n -> DeviceAnswers.notFound();
            case DeviceTasks.Cancellation.NotWaiting w -> DeviceAnswers.conflict("state_conflict",
                    "The task is no longer waiting.", null);
        };
    }

    @GetMapping(path = "/agent/v1/tasks", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> fetch(HttpServletRequest request) {
        return agent(tasks.fetch(request.getAttribute(DeviceKeys.CERTIFICATE_ATTRIBUTE)));
    }

    @PostMapping(path = "/agent/v1/tasks/{id}/result", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> result(@PathVariable("id") String id, @RequestBody ResultBody body,
            HttpServletRequest request) {
        UUID task = DeviceAnswers.uuid(id);
        if (task == null) {
            return DeviceAnswers.notFound();
        }
        if (body == null) {
            return DeviceAnswers.malformed();
        }
        return agent(tasks.report(request.getAttribute(DeviceKeys.CERTIFICATE_ATTRIBUTE), task, body.result(),
                body.message(), body.output()));
    }

    private static ResponseEntity<?> created(DeviceTasks.Creation creation, boolean room) {
        return switch (creation) {
            case DeviceTasks.Creation.Created c -> {
                Object answer;
                if (room) {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("items", c.tasks().stream().map(DeviceTaskController::task).toList());
                    m.put("skipped", c.skipped());
                    answer = m;
                } else {
                    answer = task(c.tasks().get(0));
                }
                yield ResponseEntity.status(HttpStatus.CREATED).body(answer);
            }
            case DeviceTasks.Creation.NotFound n -> DeviceAnswers.notFound();
            case DeviceTasks.Creation.NoActiveDevice n -> DeviceAnswers.conflict("device_not_active",
                    room ? "No active computer in this room." : "The device is not active.", null);
            case DeviceTasks.Creation.Invalid i -> DeviceAnswers.invalid(i.field());
            case DeviceTasks.Creation.Unavailable u -> DeviceAnswers.conflict(u.code(), unavailable(u.code()), null);
        };
    }

    /** D-280: the English text of a wake that cannot be sent. */
    static String unavailable(String code) {
        return switch (code) {
            case "already_online" -> "The computer is already on.";
            case "no_hardware_address" -> "The computer has not reported a network adapter yet.";
            case "no_relay" -> "No computer is online on its network or in its room to send the wake signal.";
            default -> "No computer of the room needs waking.";
        };
    }

    private static ResponseEntity<?> agent(DeviceTasks.AgentAnswer answer) {
        return switch (answer) {
            case DeviceTasks.AgentAnswer.Tasks t -> {
                List<Map<String, Object>> items = t.tasks().stream().map(d -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", d.id().toString());
                    m.put("kind", d.kind());
                    m.put("command", d.command());
                    m.put("expiresInSeconds", d.expiresInSeconds());
                    if (d.document() == null) {
                        m.put("signed", null);
                    } else {
                        Map<String, Object> signed = new LinkedHashMap<>();
                        signed.put("document", Base64.getEncoder().encodeToString(d.document()));
                        signed.put("signature", Base64.getEncoder().encodeToString(d.signature()));
                        signed.put("keyId", d.keyId());
                        m.put("signed", signed);
                    }
                    return m;
                }).toList();
                Map<String, Object> body = new LinkedHashMap<>();
                body.put("tasks", items);
                body.put("serverTime", Instant.now().toString());
                yield ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
            }
            case DeviceTasks.AgentAnswer.Stored s -> ResponseEntity.ok().cacheControl(CacheControl.noStore())
                    .body(Map.of("result", "stored"));
            case DeviceTasks.AgentAnswer.NotFound n -> DeviceAnswers.notFound();
            case DeviceTasks.AgentAnswer.NotActive n -> ResponseEntity.status(HttpStatus.CONFLICT)
                    .cacheControl(CacheControl.noStore())
                    .body(ApiError.of("device_not_active", "The device is not active."));
            case DeviceTasks.AgentAnswer.Refused r -> ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .cacheControl(CacheControl.noStore()).body(ApiError.of("credential_refused", "Credential refused."));
            case DeviceTasks.AgentAnswer.Suspended s -> ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .cacheControl(CacheControl.noStore())
                    .body(ApiError.of("organization_suspended", "The organization is suspended."));
            case DeviceTasks.AgentAnswer.Invalid i -> DeviceAnswers.invalid(i.field());
        };
    }

    static Map<String, Object> task(DeviceTasks.Task t) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", t.id().toString());
        m.put("deviceId", t.device().toString());
        m.put("batchId", t.batch() == null ? null : t.batch().toString());
        m.put("kind", t.kind());
        m.put("command", t.command());
        m.put("state", t.state());
        m.put("createdAt", DeviceAnswers.time(t.createdAt()));
        m.put("createdBy", t.createdBy());
        m.put("expiresAt", DeviceAnswers.time(t.expiresAt()));
        m.put("deliveredAt", DeviceAnswers.time(t.deliveredAt()));
        m.put("finishedAt", DeviceAnswers.time(t.finishedAt()));
        m.put("message", t.message());
        m.put("output", t.output());
        m.put("packageId", t.packageId() == null ? null : t.packageId().toString());
        m.put("programName", t.programName());
        m.put("wakeDeviceId", t.wakeDevice() == null ? null : t.wakeDevice().toString());
        m.put("lockMinutes", t.lockMinutes());
        return m;
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> unreadable() {
        return DeviceAnswers.malformed();
    }
}
