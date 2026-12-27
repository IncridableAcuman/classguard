package uz.classguard.platform.internal.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.InputStream;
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
 */
@RestController
class ApiDescriptionController {

    static final String RESOURCE = "/api/openapi.yaml";

    private volatile Object description;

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
                loaded = new Yaml(new SafeConstructor(options)).load(in);
                description = loaded;
            } catch (IOException | RuntimeException e) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiError.of("not_found", "Not found."));
            }
        }
        return ResponseEntity.ok(loaded instanceof Map<?, ?> m ? m : Map.of());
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
