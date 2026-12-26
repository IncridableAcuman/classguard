package uz.classguard.platform.internal.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Set;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Cross-origin access for the contact form of the landing page, and for nothing else. The landing page lives on its own
 * address; {@code classguard.inquiry.allowed-origins} names those addresses. For {@code /api/v1/inquiries} only:
 * the browser's preflight ({@code OPTIONS}) from an allowed address is answered 204 with the allowed method and
 * header, from any other address 403 {@code origin_refused}; a {@code POST} from an allowed address gets
 * {@code Access-Control-Allow-Origin} so the page can read the answer. No credentials are allowed: the form sends no
 * cookie. {@link ConsoleRequestFilter} still checks the address and JSON of the {@code POST} itself.
 */
final class InquiryCorsFilter extends OncePerRequestFilter {

    private final Set<String> origins;

    InquiryCorsFilter(Set<String> origins) {
        this.origins = Set.copyOf(origins);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !ConsoleRequestFilter.INQUIRIES.equals(request.getRequestURI());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String origin = request.getHeader("Origin");
        boolean allowed = origin != null && origins.contains(origin);
        if ("OPTIONS".equals(request.getMethod())) {
            if (!allowed) {
                ApiErrorWriter.write(response, 403, "origin_refused", "Origin refused.");
                return;
            }
            allow(response, origin);
            response.setHeader("Access-Control-Allow-Methods", "POST");
            response.setHeader("Access-Control-Allow-Headers", "Content-Type");
            response.setHeader("Access-Control-Max-Age", "600");
            response.setStatus(204);
            return;
        }
        if (allowed && "POST".equals(request.getMethod())) {
            allow(response, origin);
        }
        chain.doFilter(request, response);
    }

    private static void allow(HttpServletResponse response, String origin) {
        response.setHeader("Access-Control-Allow-Origin", origin);
        response.addHeader("Vary", "Origin");
    }
}
