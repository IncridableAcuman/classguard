package uz.classguard.platform.internal.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerMapping;
import uz.classguard.platform.internal.logging.RequestContext;

/**
 * Gives every request a new request number (never one from the client), puts it into the mapped context of all its
 * log lines and into the response header {@value RequestContext#HEADER}, and writes one request line at the end:
 * method, route, status, duration (OBSERVABILITY_AND_OPERATIONS §2). The route is the <b>pattern</b> of the matched
 * handler, never the requested path, so no value of a path or a query string reaches the log; an unmatched request
 * has the route {@code -}. No header and no body is logged.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class RequestLogFilter extends OncePerRequestFilter {

    private static final Logger LOG = LoggerFactory.getLogger(RequestLogFilter.class);
    private static final Set<String> METHODS = Set.of("GET", "HEAD", "POST", "PUT", "PATCH", "DELETE", "OPTIONS");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String number = UUID.randomUUID().toString();
        long start = System.nanoTime();
        MDC.put(RequestContext.REQUEST, number);
        response.setHeader(RequestContext.HEADER, number);
        int status = 0;
        try {
            chain.doFilter(request, response);
            status = response.getStatus();
        } catch (IOException | ServletException | RuntimeException e) {
            status = HttpServletResponse.SC_INTERNAL_SERVER_ERROR;
            throw e;
        } finally {
            Object pattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
            LOG.atInfo()
                    .addKeyValue("method", METHODS.contains(request.getMethod()) ? request.getMethod() : "OTHER")
                    .addKeyValue("route", pattern instanceof String route ? route : "-")
                    .addKeyValue("status", status)
                    .addKeyValue("duration_ms", (System.nanoTime() - start) / 1_000_000)
                    .log("request");
            MDC.remove(RequestContext.REQUEST);
        }
    }
}
