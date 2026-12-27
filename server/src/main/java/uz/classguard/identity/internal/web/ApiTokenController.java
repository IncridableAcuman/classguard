package uz.classguard.identity.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.identity.internal.token.ApiTokens;
import uz.classguard.organization.api.OrganizationDirectory;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RequestNumber;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;
import uz.classguard.platform.api.Storage;

/**
 * API token routes (map 19.1, D-227), {@code user.manage} with the whole organization: {@code GET /api/v1/api-tokens},
 * {@code POST /api/v1/api-tokens} (recent verification; answers the value once, 409 {@code too_many} at 20 active),
 * {@code DELETE /api/v1/api-tokens/{id}} (revokes; recent verification).
 */
@RestController
class ApiTokenController {

    record CreateBody(String name, List<String> permissions, Integer days) {
    }

    private final ApiTokens tokens;

    ApiTokenController(ApiTokens tokens) {
        this.tokens = tokens;
    }

    @GetMapping(path = "/api/v1/api-tokens", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> list(@AuthenticationPrincipal ConsolePrincipal principal) {
        return ResponseEntity.ok(Map.of("items", tokens.list(principal).stream().map(ApiTokenController::token)
                .toList(), "permissions", ApiTokens.PERMISSIONS));
    }

    @PostMapping(path = "/api/v1/api-tokens", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> create(@RequestBody CreateBody body, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        if (body == null) {
            return malformed();
        }
        return answer(tokens.create(principal, body.name(), body.permissions(), body.days(), RequestNumber.current(),
                request.getRemoteAddr()));
    }

    @DeleteMapping(path = "/api/v1/api-tokens/{id}")
    ResponseEntity<?> revoke(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        UUID token;
        try {
            token = UUID.fromString(id);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiError.of("not_found", "Not found."));
        }
        return answer(tokens.revoke(principal, token, RequestNumber.current(), request.getRemoteAddr()));
    }

    private static ResponseEntity<?> answer(ApiTokens.Result result) {
        return switch (result) {
            case ApiTokens.Result.Created c -> {
                Map<String, Object> m = token(c.token());
                m.put("value", c.value());
                yield ResponseEntity.status(HttpStatus.CREATED).body(m);
            }
            case ApiTokens.Result.Revoked r -> ResponseEntity.noContent().build();
            case ApiTokens.Result.NotFound n -> ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ApiError.of("not_found", "Not found."));
            case ApiTokens.Result.TooMany t -> ResponseEntity.status(HttpStatus.CONFLICT).body(new ApiError("too_many",
                    "At most " + ApiTokens.MAX_ACTIVE + " active tokens.", null, RequestNumber.current()));
            case ApiTokens.Result.Invalid i -> ResponseEntity.unprocessableContent().body(new ApiError("invalid_value",
                    "Invalid value.", i.field(), RequestNumber.current()));
        };
    }

    private static Map<String, Object> token(ApiTokens.Token t) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", t.id().toString());
        m.put("name", t.name());
        m.put("prefix", t.prefix());
        m.put("permissions", t.permissions());
        m.put("createdAt", time(t.createdAt()));
        m.put("createdByName", t.createdByName());
        m.put("expiresAt", time(t.expiresAt()));
        m.put("lastUsedAt", time(t.lastUsedAt()));
        m.put("revokedAt", time(t.revokedAt()));
        m.put("revokedByName", t.revokedByName());
        return m;
    }

    private static String time(Instant value) {
        return value == null ? null : value.toString();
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
            return List.of(RouteRule.permission("GET", "/api/v1/api-tokens", "user.manage").wholeOrganization(),
                    RouteRule.verified("POST", "/api/v1/api-tokens", "user.manage").wholeOrganization(),
                    RouteRule.verified("DELETE", "/api/v1/api-tokens/{id}", "user.manage").wholeOrganization());
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class Beans {
        /** Also the token check of platform ({@link uz.classguard.platform.api.TokenAuthentication}). */
        @Bean
        ApiTokens apiTokens(Storage storage, AuditLog audit, AuditStorageState storageState,
                OrganizationDirectory organizations) {
            return new ApiTokens(storage, audit, storageState, organizations, Clock.systemUTC());
        }
    }
}
