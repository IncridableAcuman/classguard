package uz.classguard.platform.internal.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Locale;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * The route check of D-158: agent routes ({@code /agent/...}) answer only on the agent TLS name, and nothing else
 * answers there; console routes, console pages and {@code /health} never answer on the agent name. Every other
 * combination gets 404 {@code not_found}, the same as an unknown route. Tomcat's {@code strictSni} already makes the
 * Host equal to the TLS name, so the Host decides here. Without an agent name, no agent route exists. A session cookie
 * is never read for an agent route ({@link SessionCookieFilter} handles {@code /api/} only).
 */
final class AgentNameFilter extends OncePerRequestFilter {

    static final String AGENT_PREFIX = "/agent/";
    /** NFR-SEC-006: the largest agent request of M4-1 (enrollment); inventory (5 MB) comes with its own route. */
    static final int MAX_AGENT_BODY = 64 * 1024;

    private final String agentName;
    private final Integer agentPort;

    /** @param agentName the agent TLS name, or {@code null} when none is configured */
    AgentNameFilter(String agentName) {
        this(agentName, null);
    }

    /**
     * @param agentPort the own network port of the agent name (D-179), or {@code null}: on that port only agent routes
     *     on the agent name answer, whatever TLS name or Host a client sends
     */
    AgentNameFilter(String agentName, Integer agentPort) {
        this.agentName = agentName == null ? null : agentName.toLowerCase(Locale.ROOT);
        this.agentPort = agentName == null ? null : agentPort;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        // Audit 2026-12-26: the raw URI alone let "/%61gent/..." and "/agent;x/..." pass on the console name while
        // Spring matched the decoded path. Both forms must agree: the raw URI and the path the container decoded and
        // normalized (servlet path plus path info), so encoded, dotted or parameterized forms never cross the boundary.
        String raw = request.getRequestURI() == null ? "" : request.getRequestURI();
        boolean rawAgent = raw.startsWith(AGENT_PREFIX);
        boolean decodedAgent = decodedPath(request).startsWith(AGENT_PREFIX);
        String host = request.getServerName() == null ? "" : request.getServerName().toLowerCase(Locale.ROOT);
        boolean agentHost = agentName != null && agentName.equals(host);
        boolean agentRoute = rawAgent && decodedAgent;
        boolean consoleRoute = !rawAgent && !decodedAgent;
        boolean networkPort = agentPort != null && request.getLocalPort() == agentPort;
        if (networkPort ? !(agentHost && agentRoute) : (agentHost ? !agentRoute : !consoleRoute)) {
            ApiErrorWriter.write(response, 404, "not_found", "Not found.");
            return;
        }
        if (agentRoute) {
            long length = request.getContentLengthLong();
            boolean chunked = length < 0 && request.getHeader("Transfer-Encoding") != null;
            if (length > MAX_AGENT_BODY || chunked) {
                // An agent always sends its length; an unknown or too large body is never read.
                ApiErrorWriter.write(response, 413, "too_large", "Request too large.");
                return;
            }
        }
        chain.doFilter(request, response);
    }

    /** The path as the container decoded and normalized it; the raw URI where no servlet path is set (tests). */
    private static String decodedPath(HttpServletRequest request) {
        String servletPath = request.getServletPath() == null ? "" : request.getServletPath();
        String pathInfo = request.getPathInfo() == null ? "" : request.getPathInfo();
        String path = servletPath + pathInfo;
        return path.isEmpty() ? (request.getRequestURI() == null ? "" : request.getRequestURI()) : path;
    }
}
