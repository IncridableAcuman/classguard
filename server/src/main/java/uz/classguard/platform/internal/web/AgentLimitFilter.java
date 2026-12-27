package uz.classguard.platform.internal.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.security.cert.X509Certificate;
import java.util.Optional;
import org.springframework.web.filter.OncePerRequestFilter;
import uz.classguard.platform.api.AgentRequestLimit;
import uz.classguard.platform.api.DeviceKeys;

/**
 * The agent limit of NFR-SEC-005 (map 18.7, D-233) before any route work: every {@code /agent/} request with a device
 * key in the TLS connection counts for that key. Above the limit: 429 {@code limit_reached} with {@code Retry-After};
 * when the table of keys is full: 503 {@code overloaded}. Enrollment keeps its own limit per network (D-159), and a
 * request without a key is not counted here: its route refuses it.
 */
final class AgentLimitFilter extends OncePerRequestFilter {

    static final String ENROLL = "/agent/v1/enroll";

    private final AgentRequestLimit limit;

    AgentLimitFilter(AgentRequestLimit limit) {
        this.limit = limit;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return !path.startsWith(AgentNameFilter.AGENT_PREFIX) || path.equals(ENROLL);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (request.getAttribute(DeviceKeys.CERTIFICATE_ATTRIBUTE) instanceof X509Certificate[] chainOfKeys
                && chainOfKeys.length > 0 && chainOfKeys[0] != null) {
            Optional<AgentRequestLimit.Refusal> refusal =
                    limit.admit(DeviceKeys.fingerprint(chainOfKeys[0].getPublicKey()));
            if (refusal.isPresent()) {
                response.setHeader("Retry-After", Long.toString(Math.max(1, refusal.get().waitingTime().toSeconds())));
                if (refusal.get().full()) {
                    ApiErrorWriter.write(response, 503, "overloaded", "The server is busy. Try again later.");
                } else {
                    ApiErrorWriter.write(response, 429, "limit_reached", "Too many requests. Try again later.");
                }
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
