package uz.classguard.device.internal.web;

import jakarta.servlet.http.HttpServletRequest;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.device.internal.DeviceMetrics;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.DeviceKeys;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;

/**
 * Metrics and monitoring routes (map section 10, D-205 to D-208). {@code PUT /agent/v1/metrics}: only on the agent
 * TLS name with the device key in TLS, like the heartbeat; 200 {@code stored}; 429 with {@code Retry-After} when the
 * last sample is less than 4 minutes old; 409 {@code device_not_active}; 401, 403, 422, 400 as the heartbeat.
 * {@code GET /api/v1/devices/{id}/disk-history?days=30|90|365} gives the daily disk readings (map 23.2).
 * {@code GET /api/v1/devices/{id}/metrics?range=24h|7d|90d} and {@code GET /api/v1/monitoring} need
 * {@code device.read}.
 */
@RestController
class MetricsController {

    /** What the agent sends; any other field is refused by the strict reader. */
    record MetricsBody(Integer periodSeconds, Double cpuAvg, Double cpuMax, Long memoryUsedBytes,
            Long memoryTotalBytes, Long diskUsedBytes, Long diskTotalBytes, Long netSentBytes, Long netReceivedBytes,
            Long uptimeSeconds, Long agentUptimeSeconds, Boolean rulesFailing, DeviceMetrics.Health health,
            DeviceMetrics.Quality quality, List<DeviceMetrics.BusyProgram> programs, DeviceMetrics.Events events) {
    }

    private final DeviceMetrics metrics;

    MetricsController(DeviceMetrics metrics) {
        this.metrics = metrics;
    }

    @PutMapping(path = "/agent/v1/metrics", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> report(@RequestBody MetricsBody body, HttpServletRequest request) {
        if (body == null) {
            return malformed();
        }
        DeviceMetrics.Sample sample = new DeviceMetrics.Sample(body.periodSeconds(), body.cpuAvg(), body.cpuMax(),
                body.memoryUsedBytes(), body.memoryTotalBytes(), body.diskUsedBytes(), body.diskTotalBytes(),
                body.netSentBytes(), body.netReceivedBytes(), body.uptimeSeconds(), body.agentUptimeSeconds(),
                body.rulesFailing(), body.health(), body.quality() == null && body.programs() == null
                        && body.events() == null ? null
                        : new DeviceMetrics.Insight(body.quality(), body.programs(), body.events()));
        return switch (metrics.report(sample, request.getAttribute(DeviceKeys.CERTIFICATE_ATTRIBUTE))) {
            case DeviceMetrics.Outcome.Stored s -> ResponseEntity.ok().cacheControl(CacheControl.noStore())
                    .body(Map.of("result", "stored"));
            case DeviceMetrics.Outcome.TooSoon t -> ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .cacheControl(CacheControl.noStore())
                    .header("Retry-After", Long.toString(Math.max(1, t.retryAfter().toSeconds())))
                    .body(ApiError.of("too_soon", "The last sample is too recent."));
            case DeviceMetrics.Outcome.NotActive n -> ResponseEntity.status(HttpStatus.CONFLICT)
                    .cacheControl(CacheControl.noStore())
                    .body(ApiError.of("device_not_active", "The device is not active."));
            case DeviceMetrics.Outcome.Refused r -> ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .cacheControl(CacheControl.noStore())
                    .body(ApiError.of("credential_refused", "Credential refused."));
            case DeviceMetrics.Outcome.Suspended s -> ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .cacheControl(CacheControl.noStore())
                    .body(ApiError.of("organization_suspended", "The organization is suspended."));
            case DeviceMetrics.Outcome.Invalid i -> DeviceAnswers.invalid(i.field());
        };
    }

    @GetMapping(path = "/api/v1/devices/{id}/disk-history", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> diskHistory(@PathVariable("id") String id,
            @RequestParam(name = "days", required = false, defaultValue = "90") String days,
            @AuthenticationPrincipal ConsolePrincipal principal) {
        UUID device = DeviceAnswers.uuid(id);
        if (device == null) {
            return DeviceAnswers.notFound();
        }
        if (!List.of("30", "90", "365").contains(days)) {
            return DeviceAnswers.invalid("days");
        }
        return metrics.diskHistory(principal, device, Integer.parseInt(days)).<ResponseEntity<?>>map(list ->
                ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("disks", list.stream().map(d ->
                        Map.of("name", d.name(), "days", d.days().stream().map(x -> {
                            Map<String, Object> m = new LinkedHashMap<>();
                            m.put("day", x.day());
                            m.put("status", x.status());
                            m.put("temperatureC", x.temperatureC());
                            m.put("wearPercent", x.wearPercent());
                            m.put("powerOnHours", x.powerOnHours());
                            return m;
                        }).toList())).toList()))).orElseGet(DeviceAnswers::notFound);
    }

    @GetMapping(path = "/api/v1/devices/{id}/metrics", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> series(@PathVariable("id") String id,
            @RequestParam(name = "range", required = false, defaultValue = "24h") String range,
            @AuthenticationPrincipal ConsolePrincipal principal) {
        UUID device = DeviceAnswers.uuid(id);
        if (device == null) {
            return DeviceAnswers.notFound();
        }
        if (!DeviceMetrics.RANGES.contains(range)) {
            return DeviceAnswers.invalid("range");
        }
        return metrics.series(principal, device, range).<ResponseEntity<?>>map(s -> {
            Map<String, Object> answer = new LinkedHashMap<>();
            answer.put("range", s.range());
            answer.put("latest", latest(s.latest()));
            answer.put("issues", issues(s.issues()));
            answer.put("health", health(s.health()));
            answer.put("points", s.points().stream().map(p -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("at", p.at().toString());
                m.put("cpuAvg", p.cpuAvg());
                m.put("cpuMax", p.cpuMax());
                m.put("memoryUsedBytes", p.memoryUsedBytes());
                m.put("memoryTotalBytes", p.memoryTotalBytes());
                m.put("diskUsedBytes", p.diskUsedBytes());
                m.put("diskTotalBytes", p.diskTotalBytes());
                m.put("netSentBytes", p.netSentBytes());
                m.put("netReceivedBytes", p.netReceivedBytes());
                return m;
            }).toList());
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(answer);
        }).orElseGet(DeviceAnswers::notFound);
    }

    @GetMapping(path = "/api/v1/monitoring", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> overview(@RequestParam(name = "branchId", required = false) String branchId,
            @RequestParam(name = "roomId", required = false) String roomId,
            @AuthenticationPrincipal ConsolePrincipal principal) {
        UUID branch = branchId == null ? null : DeviceAnswers.uuid(branchId);
        UUID room = roomId == null ? null : DeviceAnswers.uuid(roomId);
        if (branchId != null && branch == null) {
            return DeviceAnswers.invalid("branchId");
        }
        if (roomId != null && room == null) {
            return DeviceAnswers.invalid("roomId");
        }
        DeviceMetrics.Overview o = metrics.overview(principal, branch, room);
        Map<String, Long> connections = new LinkedHashMap<>();
        for (String c : List.of("online", "offline", "never_connected")) {
            connections.put(c, 0L);
        }
        Map<String, Long> kinds = new LinkedHashMap<>();
        long withIssues = 0;
        long critical = 0;
        List<Map<String, Object>> items = new java.util.ArrayList<>();
        for (DeviceMetrics.Watched w : o.devices()) {
            connections.merge(w.connection(), 1L, Long::sum);
            if (!w.issues().isEmpty()) {
                withIssues++;
            }
            if (w.issues().stream().anyMatch(i -> "critical".equals(i.level()))) {
                critical++;
            }
            w.issues().forEach(i -> kinds.merge(i.kind(), 1L, Long::sum));
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", w.device().toString());
            m.put("name", w.name());
            m.put("os", w.os());
            m.put("state", w.state());
            m.put("connection", w.connection());
            m.put("lastSeen", w.lastSeen() == null ? null : w.lastSeen().toString());
            m.put("agentVersion", w.agentVersion());
            m.put("room", w.room() == null ? null : Map.of("id", w.room().toString(), "name", w.roomName()));
            m.put("branch", w.branch() == null ? null : Map.of("id", w.branch().toString(), "name", w.branchName()));
            m.put("latest", latest(w.latest()));
            m.put("issues", issues(w.issues()));
            items.add(m);
        }
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("total", o.devices().size());
        summary.put("connections", connections);
        summary.put("withIssues", withIssues);
        summary.put("critical", critical);
        summary.put("issues", kinds);
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("serverTime", o.serverTime().toString());
        answer.put("summary", summary);
        answer.put("items", items);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(answer);
    }

    private static Map<String, Object> latest(DeviceMetrics.Latest l) {
        if (l == null) {
            return null;
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("receivedAt", l.receivedAt().toString());
        m.put("uptimeSeconds", l.uptimeSeconds());
        m.put("agentUptimeSeconds", l.agentUptimeSeconds());
        m.put("rulesFailing", l.rulesFailing());
        m.put("cpuAvg", l.cpuAvg());
        m.put("memoryUsedBytes", l.memoryUsedBytes());
        m.put("memoryTotalBytes", l.memoryTotalBytes());
        m.put("diskUsedBytes", l.diskUsedBytes());
        m.put("diskTotalBytes", l.diskTotalBytes());
        return m;
    }

    /** Map 10.9 (D-271): the latest disk and battery reading, or null before the first. */
    private static Map<String, Object> health(DeviceMetrics.HealthState h) {
        if (h == null) {
            return null;
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("readAt", h.readAt().toString());
        Map<String, Object> battery = null;
        if (h.battery() != null) {
            battery = new LinkedHashMap<>();
            battery.put("chargePercent", h.battery().chargePercent());
            battery.put("healthPercent", h.battery().healthPercent());
            battery.put("cycles", h.battery().cycles());
            battery.put("onPower", h.battery().onPower());
        }
        m.put("battery", battery);
        m.put("disks", h.disks().stream().map(d -> {
            Map<String, Object> disk = new LinkedHashMap<>();
            disk.put("name", d.name());
            disk.put("model", d.model());
            disk.put("status", d.status());
            disk.put("temperatureC", d.temperatureC());
            disk.put("wearPercent", d.wearPercent());
            disk.put("powerOnHours", d.powerOnHours());
            return disk;
        }).toList());
        return m;
    }

    private static List<Map<String, Object>> issues(List<DeviceMetrics.Issue> issues) {
        return issues.stream().map(i -> Map.<String, Object>of("kind", i.kind(), "level", i.level())).toList();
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
            return List.of(RouteRule.enrollment("PUT", "/agent/v1/metrics"),
                    RouteRule.permission("GET", "/api/v1/devices/{id}/metrics", "device.read"),
                    RouteRule.permission("GET", "/api/v1/devices/{id}/disk-history", "device.read"),
                    RouteRule.permission("GET", "/api/v1/monitoring", "device.read"));
        }
    }
}
