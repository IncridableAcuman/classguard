package uz.classguard.platform.internal.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.Optional;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.ConsoleRequestLimit;

/**
 * The general console limit of NFR-SEC-005 (D-159, plan §6, Q5): every request under {@code /api/} with an open
 * session counts for its actor (user or operator); above 300 in a sliding minute it gets 429 {@code limit_reached} with
 * {@code Retry-After} before any route work. Requests without a session (sign-in, link routes) are not counted here:
 * sign-in keeps its own rules (FR-IAM-003, 401 and no 429). Runs after {@link SessionCookieFilter}, which sets the
 * principal.
 */
final class ConsoleLimitFilter extends OncePerRequestFilter {

    private final ConsoleRequestLimit limit;

    ConsoleLimitFilter(ConsoleRequestLimit limit) {
        this.limit = limit;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof ConsolePrincipal principal) {
            Optional<Duration> wait = limit.admit(principal.actor());
            if (wait.isPresent()) {
                response.setHeader("Retry-After", Long.toString(Math.max(1, wait.get().toSeconds())));
                ApiErrorWriter.write(response, 429, "limit_reached", "Too many requests. Try again later.");
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
