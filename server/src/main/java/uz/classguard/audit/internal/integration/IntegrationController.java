package uz.classguard.audit.internal.integration;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RequestNumber;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;
import uz.classguard.platform.api.ServerKeys;
import uz.classguard.platform.api.Storage;

/**
 * Webhook and SIEM routes (map 19.4, 19.7; D-228, D-229), all {@code user.manage} with the whole organization;
 * changes need a recent verification. The SIEM routes need {@code audit.read} as well (403
 * {@code permission_missing}).
 */
@RestController
class IntegrationController {

    record WebhookBody(String name, String url, List<String> events, Boolean enabled, Long revision) {
    }

    record SiemBody(Boolean enabled, String host, Integer port, String caCertificate, Long revision) {
    }

    private final Webhooks webhooks;
    private final SiemExport siem;

    IntegrationController(Webhooks webhooks, SiemExport siem) {
        this.webhooks = webhooks;
        this.siem = siem;
    }

    // ---------------------------------------------------------------- webhooks

    @GetMapping(path = "/api/v1/webhooks", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> list(@AuthenticationPrincipal ConsolePrincipal principal) {
        return ResponseEntity.ok(Map.of("items", webhooks.list(principal).stream().map(IntegrationController::endpoint)
                .toList(), "events", Webhooks.EVENTS));
    }

    @PostMapping(path = "/api/v1/webhooks", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> create(@RequestBody WebhookBody body, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        if (body == null) {
            return malformed();
        }
        return answer(webhooks.create(principal, new Webhooks.Change(body.name(), body.url(), body.events(),
                body.enabled(), null), RequestNumber.current(), request.getRemoteAddr()));
    }

    @PatchMapping(path = "/api/v1/webhooks/{id}", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> change(@PathVariable("id") String id, @RequestBody WebhookBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        Optional<UUID> endpoint = uuid(id);
        if (endpoint.isEmpty()) {
            return notFound();
        }
        if (body == null) {
            return malformed();
        }
        return answer(webhooks.change(principal, endpoint.get(), new Webhooks.Change(body.name(), body.url(),
                body.events(), body.enabled(), body.revision()), RequestNumber.current(), request.getRemoteAddr()));
    }

    @DeleteMapping(path = "/api/v1/webhooks/{id}")
    ResponseEntity<?> delete(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        Optional<UUID> endpoint = uuid(id);
        return endpoint.isEmpty() ? notFound()
                : answer(webhooks.delete(principal, endpoint.get(), RequestNumber.current(), request.getRemoteAddr()));
    }

    @PostMapping(path = "/api/v1/webhooks/{id}/secret", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> renewSecret(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        Optional<UUID> endpoint = uuid(id);
        return endpoint.isEmpty() ? notFound() : answer(webhooks.renewSecret(principal, endpoint.get(),
                RequestNumber.current(), request.getRemoteAddr()));
    }

    @PostMapping(path = "/api/v1/webhooks/{id}/test", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> test(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal) {
        Optional<UUID> endpoint = uuid(id);
        return endpoint.isEmpty() ? notFound() : answer(webhooks.test(principal, endpoint.get()));
    }

    @GetMapping(path = "/api/v1/webhooks/{id}/deliveries", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> deliveries(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal) {
        Optional<List<Webhooks.Delivery>> found = uuid(id).flatMap(u -> webhooks.deliveries(principal, u));
        if (found.isEmpty()) {
            return notFound();
        }
        return ResponseEntity.ok(Map.of("items", found.get().stream().map(d -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", d.id().toString());
            m.put("eventType", d.eventType());
            m.put("eventKey", d.eventKey());
            m.put("createdAt", time(d.createdAt()));
            m.put("state", d.state());
            m.put("attempts", d.attempts());
            m.put("nextAttemptAt", "queued".equals(d.state()) ? time(d.nextAttemptAt()) : null);
            m.put("finishedAt", time(d.finishedAt()));
            m.put("responseStatus", d.responseStatus());
            m.put("failure", d.failure());
            return m;
        }).toList()));
    }

    private static ResponseEntity<?> answer(Webhooks.Result result) {
        return switch (result) {
            case Webhooks.Result.WithSecret w -> {
                Map<String, Object> m = endpoint(w.endpoint());
                m.put("secret", w.secret());
                yield ResponseEntity.status(HttpStatus.CREATED).body(m);
            }
            case Webhooks.Result.Saved s -> ResponseEntity.ok(endpoint(s.endpoint()));
            case Webhooks.Result.Deleted d -> ResponseEntity.noContent().build();
            case Webhooks.Result.Tested t -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("delivered", t.delivered());
                m.put("responseStatus", t.status());
                m.put("failure", t.failure());
                yield ResponseEntity.ok(m);
            }
            case Webhooks.Result.NotFound n -> notFound();
            case Webhooks.Result.TooMany t -> ResponseEntity.status(HttpStatus.CONFLICT).body(new ApiError("too_many",
                    "At most " + Webhooks.MAX_ENDPOINTS + " webhooks.", null, RequestNumber.current()));
            case Webhooks.Result.OldRevision o -> ResponseEntity.status(HttpStatus.CONFLICT).body(new ApiError(
                    "old_revision", "Changed by someone else; read it again.", "revision", RequestNumber.current()));
            case Webhooks.Result.Invalid i -> invalid(i.field());
        };
    }

    private static Map<String, Object> endpoint(Webhooks.Endpoint e) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", e.id().toString());
        m.put("name", e.name());
        m.put("url", e.url());
        m.put("events", e.events());
        m.put("enabled", e.enabled());
        m.put("createdAt", time(e.createdAt()));
        m.put("createdByName", e.createdByName());
        m.put("changedAt", time(e.changedAt()));
        m.put("revision", e.revision());
        m.put("failuresInRow", e.failuresInRow());
        m.put("lastSuccessAt", time(e.lastSuccessAt()));
        m.put("lastFailureAt", time(e.lastFailureAt()));
        m.put("lastFailure", e.lastFailure());
        return m;
    }

    // ---------------------------------------------------------------- SIEM

    @GetMapping(path = "/api/v1/siem-settings", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> siemSettings(@AuthenticationPrincipal ConsolePrincipal principal) {
        if (!principal.permissions().contains("audit.read")) {
            return permissionMissing();
        }
        return ResponseEntity.ok(siem(siem.settings(principal)));
    }

    @PutMapping(path = "/api/v1/siem-settings", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> saveSiem(@RequestBody SiemBody body, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        if (!principal.permissions().contains("audit.read")) {
            return permissionMissing();
        }
        if (body == null) {
            return malformed();
        }
        return siemAnswer(siem.save(principal, new SiemExport.Change(body.enabled(), body.host(), body.port(),
                body.caCertificate(), body.revision()), RequestNumber.current(), request.getRemoteAddr()));
    }

    @PostMapping(path = "/api/v1/siem-settings/test", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> testSiem(@AuthenticationPrincipal ConsolePrincipal principal) {
        if (!principal.permissions().contains("audit.read")) {
            return permissionMissing();
        }
        return siemAnswer(siem.test(principal));
    }

    private static ResponseEntity<?> siemAnswer(SiemExport.Result result) {
        return switch (result) {
            case SiemExport.Result.Saved s -> ResponseEntity.ok(siem(s.settings()));
            case SiemExport.Result.Tested t -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("delivered", t.delivered());
                m.put("failure", t.failure());
                yield ResponseEntity.ok(m);
            }
            case SiemExport.Result.NotConfigured n -> ResponseEntity.status(HttpStatus.CONFLICT).body(new ApiError(
                    "not_configured", "No SIEM server is set.", null, RequestNumber.current()));
            case SiemExport.Result.OldRevision o -> ResponseEntity.status(HttpStatus.CONFLICT).body(new ApiError(
                    "old_revision", "Changed by someone else; read it again.", "revision", RequestNumber.current()));
            case SiemExport.Result.Invalid i -> invalid(i.field());
        };
    }

    private static Map<String, Object> siem(SiemExport.Settings s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("configured", s.configured());
        m.put("enabled", s.enabled());
        m.put("host", s.host());
        m.put("port", s.port());
        m.put("caCertificate", s.caCertificate());
        m.put("revision", s.revision());
        m.put("sentTotal", s.sentTotal());
        m.put("lastSentAt", time(s.lastSentAt()));
        m.put("lastFailureAt", time(s.lastFailureAt()));
        m.put("lastFailure", s.lastFailure());
        return m;
    }

    // ---------------------------------------------------------------- helpers

    private static Optional<UUID> uuid(String id) {
        try {
            return Optional.of(UUID.fromString(id));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private static String time(Instant value) {
        return value == null ? null : value.toString();
    }

    private static ResponseEntity<ApiError> notFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiError.of("not_found", "Not found."));
    }

    private static ResponseEntity<ApiError> invalid(String field) {
        return ResponseEntity.unprocessableContent().body(new ApiError("invalid_value", "Invalid value.", field,
                RequestNumber.current()));
    }

    private static ResponseEntity<ApiError> permissionMissing() {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(ApiError.of("permission_missing", "Not permitted."));
    }

    private static ResponseEntity<ApiError> malformed() {
        return ResponseEntity.badRequest().body(ApiError.of("malformed", "Malformed request."));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> unreadable() {
        return malformed();
    }

    @Component
    static class Routes implements RouteRules {
        @Override
        public List<RouteRule> rules() {
            return List.of(RouteRule.permission("GET", "/api/v1/webhooks", "user.manage").wholeOrganization(),
                    RouteRule.verified("POST", "/api/v1/webhooks", "user.manage").wholeOrganization(),
                    RouteRule.verified("PATCH", "/api/v1/webhooks/{id}", "user.manage").wholeOrganization(),
                    RouteRule.verified("DELETE", "/api/v1/webhooks/{id}", "user.manage").wholeOrganization(),
                    RouteRule.verified("POST", "/api/v1/webhooks/{id}/secret", "user.manage").wholeOrganization(),
                    RouteRule.permission("POST", "/api/v1/webhooks/{id}/test", "user.manage").wholeOrganization(),
                    RouteRule.permission("GET", "/api/v1/webhooks/{id}/deliveries", "user.manage")
                            .wholeOrganization(),
                    RouteRule.permission("GET", "/api/v1/siem-settings", "user.manage").wholeOrganization(),
                    RouteRule.verified("PUT", "/api/v1/siem-settings", "user.manage").wholeOrganization(),
                    RouteRule.permission("POST", "/api/v1/siem-settings/test", "user.manage").wholeOrganization());
        }
    }

    /**
     * Beans: the signing key of webhooks is derived from the server key file of D-105 (another label than the other
     * keys). {@code classguard.integration.private-addresses=true} lets an installation in a closed network send to
     * private addresses.
     */
    @Configuration(proxyBeanMethods = false)
    static class Beans {

        @Bean
        Outbound integrationOutbound(Environment environment) {
            return Outbound.standard(environment.getProperty("classguard.integration.private-addresses",
                    Boolean.class, false));
        }

        @Bean
        Webhooks webhooks(Storage storage, AuditLog audit, AuditStorageState storageState, ServerKeys keys,
                Outbound integrationOutbound) {
            byte[] key = keys.signInFailureKey();
            try {
                HttpsPoster poster = new HttpsPoster(integrationOutbound);
                return new Webhooks(storage, audit, storageState, key, poster::post,
                        integrationOutbound.privateAllowed(), Clock.systemUTC());
            } finally {
                java.util.Arrays.fill(key, (byte) 0);
            }
        }

        @Bean
        SiemExport siemExport(Storage storage, AuditLog audit, AuditStorageState storageState,
                Outbound integrationOutbound) {
            return new SiemExport(storage, audit, storageState, integrationOutbound, Clock.systemUTC());
        }

        @Bean(destroyMethod = "close")
        IntegrationJob integrationJob(Storage storage, Webhooks webhooks, SiemExport siemExport) {
            return new IntegrationJob(storage, webhooks, siemExport, true);
        }
    }
}
