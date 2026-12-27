package uz.classguard.organization.internal.web;

import jakarta.servlet.http.HttpServletRequest;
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
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.organization.internal.Operations;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.MonitoringToken;
import uz.classguard.platform.api.RequestLimits;
import uz.classguard.platform.api.RequestNumber;
import uz.classguard.platform.api.ServiceState;
import uz.classguard.platform.api.TlsCertificates;

/**
 * Map section 18.
 * <ul>
 * <li>{@code GET /api/v1/operations} (FR-ADM-004): service, database, jobs, backup, log archive, maintenance, totals per
 * organization, warnings, the request limits with their refusals (map 18.7, D-233) and the TLS certificates (map
 * 13.14, D-255).</li>
 * <li>{@code POST /api/v1/operations/jobs/{name}/run|pause|resume} (D-222): 204; 404 unknown job; 409
 * {@code state_conflict} to start a paused job.</li>
 * <li>{@code PUT /api/v1/operations/maintenance} (D-223): {@code active}, {@code message}; 204.</li>
 * <li>{@code GET /api/v1/organizations/{id}/features}, {@code PUT .../features/{feature}} with {@code enabled}
 * (D-224).</li>
 * <li>{@code GET /api/v1/service-state}: maintenance, the features turned off for the own organization, the
 * announcement while shown and the support contact (D-268).</li>
 * </ul>
 */
@RestController
class OperationsController {

    record MaintenanceBody(Boolean active, String message) {
    }

    record FeatureBody(Boolean enabled) {
    }

    private final Operations operations;
    private final ServiceState state;
    private final RequestLimits limits;
    private final MonitoringToken monitoring;
    private final TlsCertificates tls;

    OperationsController(Operations operations, ServiceState state, RequestLimits limits,
            MonitoringToken monitoring, TlsCertificates tls) {
        this.operations = operations;
        this.state = state;
        this.limits = limits;
        this.monitoring = monitoring;
        this.tls = tls;
    }

    @GetMapping(path = "/api/v1/operations", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> view() {
        Operations.View v = operations.view();
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("serverTime", v.serverTime().toString());
        answer.put("service", v.service());
        answer.put("database", v.database());
        answer.put("structureVersion", v.structureVersion());
        answer.put("jobs", v.jobs().stream().map(j -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", j.name());
            m.put("state", j.state());
            m.put("nextStartAt", time(j.nextStartAt()));
            m.put("lastStartedAt", time(j.lastStartedAt()));
            m.put("lastFinishedAt", time(j.lastFinishedAt()));
            m.put("lastResult", j.lastResult());
            m.put("pausedAt", time(j.pausedAt()));
            m.put("pausedByName", j.pausedByName());
            return m;
        }).toList());
        answer.put("backup", v.backup());
        answer.put("logArchive", v.logArchive());
        answer.put("maintenance", maintenance(v.maintenance().orElse(null)));
        answer.put("organizations", v.organizations().stream().map(o -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", o.id().toString());
            m.put("name", o.name());
            m.put("state", o.state());
            m.put("devices", o.devices());
            m.put("users", o.users());
            return m;
        }).toList());
        answer.put("organizationsComplete", v.organizationsComplete());
        answer.put("warnings", v.warnings());
        answer.put("requestLimits", limits.status().stream().map(l -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", l.limit().key());
            m.put("max", l.limit().max());
            m.put("windowSeconds", l.limit().window().toSeconds());
            m.put("per", l.limit().per());
            m.put("refusedThisHour", l.refusedThisHour());
            m.put("refusedLastDay", l.refusedLastDay());
            return m;
        }).toList());
        // Map 19.8 (D-230): whether the Prometheus route is set up.
        answer.put("monitoring", Map.of("prometheus", monitoring.configured()));
        // Map 13.14 (D-255): the server's TLS certificates, loaded again while running when their files change.
        answer.put("tlsCertificates", tls.status().stream().map(c -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", c.name());
            m.put("validUntil", time(c.validUntil()));
            m.put("loadedAt", time(c.loadedAt()));
            m.put("refused", c.refused());
            m.put("refusedAt", time(c.refusedAt()));
            return m;
        }).toList());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(answer);
    }

    @PostMapping(path = "/api/v1/operations/jobs/{name}/run")
    ResponseEntity<?> runJob(@PathVariable("name") String name, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        return answer(operations.runJob(name, actor(principal, request)));
    }

    @PostMapping(path = "/api/v1/operations/jobs/{name}/pause")
    ResponseEntity<?> pauseJob(@PathVariable("name") String name,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        return answer(operations.pauseJob(name, actor(principal, request)));
    }

    @PostMapping(path = "/api/v1/operations/jobs/{name}/resume")
    ResponseEntity<?> resumeJob(@PathVariable("name") String name,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        return answer(operations.resumeJob(name, actor(principal, request)));
    }

    @PutMapping(path = "/api/v1/operations/maintenance", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> maintenance(@RequestBody MaintenanceBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        if (body == null || body.active() == null) {
            return invalid("active");
        }
        return answer(operations.setMaintenance(body.active(), body.message(), actor(principal, request)));
    }

    @GetMapping(path = "/api/v1/organizations/{id}/features", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> features(@PathVariable("id") String id) {
        UUID organization = uuid(id);
        if (organization == null) {
            return notFound();
        }
        return operations.features(organization).<ResponseEntity<?>>map(off -> ResponseEntity.ok(Map.of(
                "features", ServiceState.FEATURES.stream().map(f -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("feature", f);
                    m.put("enabled", !off.contains(f));
                    return m;
                }).toList()))).orElseGet(OperationsController::notFound);
    }

    @PutMapping(path = "/api/v1/organizations/{id}/features/{feature}", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> feature(@PathVariable("id") String id, @PathVariable("feature") String feature,
            @RequestBody FeatureBody body, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        UUID organization = uuid(id);
        if (organization == null || !ServiceState.FEATURES.contains(feature)) {
            return notFound();
        }
        if (body == null || body.enabled() == null) {
            return invalid("enabled");
        }
        return answer(operations.setFeature(organization, feature, body.enabled(), actor(principal, request)));
    }

    @GetMapping(path = "/api/v1/service-state", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> serviceState(@AuthenticationPrincipal ConsolePrincipal principal) {
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("maintenance", maintenance(state.maintenance().orElse(null)));
        List<String> off = principal.organization() == null ? List.of()
                : ServiceState.FEATURES.stream().filter(f -> !state.enabled(principal.organization(), f)).toList();
        answer.put("disabledFeatures", off);
        // Map 18.1 (D-268): the announcement while it is shown, and the support contact.
        ServiceState.Settings settings = state.settings();
        answer.put("announcement", settings.announcement().filter(a -> a.shownAt(Instant.now())).map(a -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("message", a.message());
            m.put("level", a.level());
            m.put("until", time(a.until()));
            return m;
        }).orElse(null));
        answer.put("support", ServiceSettingsController.support(settings.support()));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(answer);
    }

    private static Map<String, Object> maintenance(ServiceState.Maintenance m) {
        if (m == null) {
            return null;
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("message", m.message());
        out.put("since", time(m.since()));
        return out;
    }

    private static OperatorActor actor(ConsolePrincipal principal, HttpServletRequest request) {
        if (principal == null || principal.organization() != null) {
            throw new IllegalStateException("operations routes: not a Platform Operator");
        }
        return new OperatorActor(principal.actor(), principal.actorName(), request.getRemoteAddr(),
                RequestNumber.current());
    }

    private static ResponseEntity<?> answer(Operations.Result result) {
        return switch (result) {
            case Operations.Result.Done d -> ResponseEntity.noContent().build();
            case Operations.Result.NotFound n -> notFound();
            case Operations.Result.Conflict c -> ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(new ApiError("state_conflict", "The job is paused. Resume it first.", c.reason(),
                            RequestNumber.current()));
            case Operations.Result.Invalid i -> invalid(i.field());
        };
    }

    private static String time(Instant t) {
        return t == null ? null : t.toString();
    }

    private static UUID uuid(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> unreadable() {
        return ResponseEntity.badRequest().body(ApiError.of("malformed", "Malformed request."));
    }

    private static ResponseEntity<ApiError> invalid(String field) {
        return ResponseEntity.unprocessableContent().body(new ApiError("invalid_value", "Invalid value.", field,
                RequestNumber.current()));
    }

    private static ResponseEntity<ApiError> notFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiError.of("not_found", "Not found."));
    }
}
