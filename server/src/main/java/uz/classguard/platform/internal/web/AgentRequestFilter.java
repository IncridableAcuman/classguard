package uz.classguard.platform.internal.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.security.cert.X509Certificate;
import java.util.Locale;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;
import uz.classguard.platform.api.AgentKey;

/**
 * The boundary between console and agent (D-158 A, ADR-009, D-156 conditions 1 and 8). Runs first, for every request.
 * <ul>
 * <li>On the agent name only {@code /agent/} routes exist; everything else (console API, console files,
 * {@code /health}) is 404. On the console name {@code /agent/} routes do not exist (404). Without a configured agent
 * name every agent route is 404. Tomcat's {@code strictSni} already makes the Host match the TLS name; this filter is
 * the route check of the kind of sign-in that ADR-009 requires in addition.</li>
 * <li>An agent request needs a device key in the TLS connection: exactly one EC P-256 certificate, as the trust manager
 * of the agent name accepts it. Without one: 401 {@code credential_refused}. The key is put into the request as
 * {@link AgentKey}; it says nothing about identity, which every route looks up.</li>
 * <li>Only JSON bodies (415) up to {@link #MAX_BODY} (413). A session cookie is never read on the agent name.</li>
 * </ul>
 */
final class AgentRequestFilter extends OncePerRequestFilter {

    static final String PREFIX = "/agent/";
    /** The largest agent request before inventory exists (NFR-SEC-006: console 1 MB; inventory 5 MB later). */
    static final int MAX_BODY = 1024 * 1024;
    private static final String CERTIFICATES = "jakarta.servlet.request.X509Certificate";

    private final String agentName;

    /** {@code agentName} is the agent TLS name, or {@code null} when none is configured. */
    AgentRequestFilter(String agentName) {
        this.agentName = agentName == null ? null : agentName.toLowerCase(Locale.ROOT);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        boolean onAgentName = agentName != null && request.getServerName() != null
                && agentName.equals(request.getServerName().toLowerCase(Locale.ROOT));
        boolean agentRoute = request.getRequestURI().startsWith(PREFIX);
        if (onAgentName != agentRoute) {
            ApiErrorWriter.write(response, 404, "not_found", "Not found.");
            return;
        }
        if (!agentRoute) {
            chain.doFilter(request, response);
            return;
        }
        AgentKey key = key(request.getAttribute(CERTIFICATES));
        if (key == null) {
            ApiErrorWriter.write(response, 401, "credential_refused", "Credential refused.");
            return;
        }
        boolean body = request.getContentLengthLong() > 0 || request.getHeader("Transfer-Encoding") != null;
        if (body && !json(request.getContentType())) {
            ApiErrorWriter.write(response, 415, "unsupported_type", "Only JSON is accepted.");
            return;
        }
        if (request.getContentLengthLong() > MAX_BODY) {
            ApiErrorWriter.write(response, 413, "too_large", "Request too large.");
            return;
        }
        request.setAttribute(AgentKey.ATTRIBUTE, key);
        if (request.getContentLengthLong() < 0 && body) {
            byte[] read = request.getInputStream().readNBytes(MAX_BODY + 1);
            if (read.length > MAX_BODY) {
                ApiErrorWriter.write(response, 413, "too_large", "Request too large.");
                return;
            }
            chain.doFilter(new ConsoleRequestFilter.ReadBody(request, read), response);
            return;
        }
        chain.doFilter(request, response);
    }

    /** The device key of the connection, or {@code null} unless it is exactly one EC P-256 certificate. */
    static AgentKey key(Object attribute) {
        if (!(attribute instanceof X509Certificate[] chain) || chain.length != 1 || chain[0] == null) {
            return null;
        }
        byte[] encoded = chain[0].getPublicKey().getEncoded();
        return AgentKey.isP256(encoded) ? AgentKey.of(encoded) : null;
    }

    private static boolean json(String type) {
        try {
            return type != null && MediaType.APPLICATION_JSON.equalsTypeAndSubtype(MediaType.parseMediaType(type));
        } catch (RuntimeException e) {
            return false;
        }
    }
}
