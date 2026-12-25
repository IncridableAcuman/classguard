package uz.classguard.platform.internal.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Set;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Forged requests (SECURITY_ARCHITECTURE §2): every changing console request, also sign-in, needs an {@code Origin}
 * that is exactly the console address, else 403 {@code origin_refused}; only JSON is accepted, else 415
 * {@code unsupported_type}. In M1 there is no console yet; its address is this server's own HTTPS address with the host
 * {@code localhost} and the port the request came in on. M2 makes it a setting.
 */
final class ConsoleRequestFilter extends OncePerRequestFilter {

    private static final Set<String> READING = Set.of("GET", "HEAD", "OPTIONS");

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/") || READING.contains(request.getMethod());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String console = "https://localhost:" + request.getLocalPort();
        if (!console.equals(request.getHeader("Origin"))) {
            ApiErrorWriter.write(response, 403, "origin_refused", "Origin refused.");
            return;
        }
        String type = request.getContentType();
        boolean json;
        try {
            json = type != null && MediaType.APPLICATION_JSON.equalsTypeAndSubtype(MediaType.parseMediaType(type));
        } catch (RuntimeException e) {
            json = false;
        }
        boolean body = request.getContentLengthLong() > 0 || request.getHeader("Transfer-Encoding") != null;
        if (!json && body) {
            ApiErrorWriter.write(response, 415, "unsupported_type", "Only JSON is accepted.");
            return;
        }
        chain.doFilter(request, response);
    }
}
