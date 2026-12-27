package uz.classguard.platform.internal.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.filter.OncePerRequestFilter;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;

/**
 * Map 19.2 and 19.3 (D-227). {@code GET /api/v1/api-description}: the OpenAPI description of this build as JSON, for
 * every signed-in user and API token (the console's API page lists it). Versioning: every route is under
 * {@code /api/v1}; every answer carries {@code API-Version: 1}; a change that breaks callers gets {@code /api/v2}
 * while {@code /api/v1} stays at least 12 months, announced by the {@code Deprecation} and {@code Sunset} headers.
 * <p>
 * Map 18.8 (D-234): every operation of the served description gets {@code x-classguard-access} from the route rules
 * the server enforces, so callers see what a route needs without reading the server: {@code access} ({@code open},
 * {@code session}, {@code permission}, {@code device_key}), {@code permission}, {@code verification},
 * {@code wholeOrganization} and {@code apiToken} (whether an API token may call it).
 */
@RestController
class ApiDescriptionController {

    static final String RESOURCE = "/api/openapi.yaml";

    static final String ACCESS = "x-classguard-access";

    private final List<RouteRules> modules;
    private volatile Object description;

    ApiDescriptionController(List<RouteRules> modules) {
        this.modules = modules;
    }

    @GetMapping(path = "/api/v1/api-description", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> description() {
        Object loaded = description;
        if (loaded == null) {
            try (InputStream in = ApiDescriptionController.class.getResourceAsStream(RESOURCE)) {
                if (in == null) {
                    return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiError.of("not_found", "Not found."));
                }
                LoaderOptions options = new LoaderOptions();
                options.setAllowDuplicateKeys(false);
                options.setCodePointLimit(10 * 1024 * 1024);
                loaded = withAccess(new Yaml(new SafeConstructor(options)).load(in), RouteAccess.collect(modules));
                description = loaded;
            } catch (IOException | RuntimeException e) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiError.of("not_found", "Not found."));
            }
        }
        return ResponseEntity.ok(loaded instanceof Map<?, ?> m ? m : Map.of());
    }

    /** Adds {@link #ACCESS} to every operation that has a route rule; the file itself stays as it is. */
    @SuppressWarnings("unchecked")
    static Object withAccess(Object loaded, List<RouteRule> rules) {
        if (!(loaded instanceof Map<?, ?> root) || !(root.get("paths") instanceof Map<?, ?> paths)) {
            return loaded;
        }
        Map<String, RouteRule> byRoute = new LinkedHashMap<>();
        for (RouteRule rule : rules) {
            byRoute.put(rule.method() + " " + rule.pattern(), rule);
        }
        for (Map.Entry<?, ?> path : paths.entrySet()) {
            if (!(path.getValue() instanceof Map<?, ?> item)) {
                continue;
            }
            for (Map.Entry<?, ?> op : item.entrySet()) {
                RouteRule rule = byRoute.get(String.valueOf(op.getKey()).toUpperCase(java.util.Locale.ROOT) + " "
                        + path.getKey());
                if (rule != null && op.getValue() instanceof Map<?, ?> operation) {
                    ((Map<Object, Object>) operation).put(ACCESS, access(rule));
                }
            }
        }
        return loaded;
    }

    static Map<String, Object> access(RouteRule rule) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("access", switch (rule.access()) {
            case OPEN -> "open";
            case SESSION -> "session";
            case PERMISSION -> "permission";
            case ENROLLMENT -> "device_key";
        });
        out.put("permission", rule.permission());
        out.put("verification", rule.verification());
        out.put("wholeOrganization", rule.organizationWide());
        out.put("apiToken", (rule.access() == RouteRule.Access.SESSION || rule.access() == RouteRule.Access.PERMISSION)
                && !rule.verification() && SessionCookieFilter.tokenAllowed(rule.method(), rule.pattern()));
        return out;
    }

    @Component
    static class Routes implements RouteRules {
        @Override
        public List<RouteRule> rules() {
            return List.of(RouteRule.session("GET", "/api/v1/api-description"));
        }
    }

    /** {@code API-Version: 1} on every answer of {@code /api/} (19.3). */
    @Component
    static class VersionHeader extends OncePerRequestFilter {
        @Override
        protected boolean shouldNotFilter(HttpServletRequest request) {
            return !request.getRequestURI().startsWith("/api/");
        }

        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws ServletException, IOException {
            response.setHeader("API-Version", "1");
            chain.doFilter(request, response);
        }
    }
}
