package uz.classguard.organization.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.organization.internal.Operations;
import uz.classguard.platform.api.MonitoringToken;
import uz.classguard.platform.api.RequestLimits;

/**
 * Map 19.8 (D-230): {@code GET /metrics} for the monitoring system of the Platform Operator, in Prometheus text format,
 * with the token of {@code classguard.monitoring.token-file} as {@code Authorization: Bearer}. Without that setting
 * the route answers 404 like an unknown route; a missing or wrong token gets 401. Health stays {@code GET /health}.
 */
@RestController
class ServerMetricsController {

    private static final String BEARER = "Bearer ";

    private final Operations operations;
    private final RequestLimits limits;
    private final MonitoringToken token;

    ServerMetricsController(Operations operations, RequestLimits limits, MonitoringToken token) {
        this.operations = operations;
        this.limits = limits;
        this.token = token;
    }

    @GetMapping(path = "/metrics")
    ResponseEntity<String> metrics(HttpServletRequest request) {
        if (!token.configured()) {
            return error(404, "not_found", "Not found.");
        }
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.startsWith(BEARER) || !token.matches(header.substring(BEARER.length()))) {
            return ResponseEntity.status(401).header(HttpHeaders.WWW_AUTHENTICATE, "Bearer realm=\"classguard\"")
                    .header(HttpHeaders.CONTENT_TYPE, "application/json")
                    .body("{\"code\":\"credential_refused\","
                            + "\"message\":\"The monitoring token is missing or wrong.\"}");
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_TYPE, PrometheusText.CONTENT_TYPE)
                .body(PrometheusText.render(operations.view(), limits.status()));
    }

    private static ResponseEntity<String> error(int status, String code, String message) {
        return ResponseEntity.status(status).header(HttpHeaders.CONTENT_TYPE, "application/json")
                .body("{\"code\":\"" + code + "\",\"message\":\"" + message + "\"}");
    }
}
