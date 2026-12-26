package uz.classguard.platform.internal.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.ServiceState;

/**
 * Map 18.10 and 18.11 for console requests of organization users. It runs after the security filter chain, so the
 * route's permission was checked already.
 * <ul>
 * <li>A route of a feature that the operator turned off for the user's organization answers 403
 * {@code feature_disabled} (D-224).</li>
 * <li>In maintenance mode every change (POST, PUT, PATCH, DELETE under {@code /api/}) answers 503
 * {@code maintenance}, except signing out (D-223). Reading and signing in keep working, and so do the Platform
 * Operator and the agents, which have no organization user principal.</li>
 * </ul>
 */
@Component
class ServiceStateFilter extends OncePerRequestFilter {

    /** The routes of each feature that can be turned off (D-224). */
    static final Map<String, List<Pattern>> ROUTES = Map.of(
            "room_live", List.of(Pattern.compile("/api/v1/rooms/[^/]+/live")),
            "unwanted_software", List.of(Pattern.compile("/api/v1/unwanted-software(/.*)?")),
            "reports", List.of(Pattern.compile("/api/v1/(reports|report-runs|report-schedules)(/.*)?")),
            "remote_actions", List.of(Pattern.compile("/api/v1/(devices|rooms)/[^/]+/tasks"),
                    Pattern.compile("/api/v1/device-tasks/.*")),
            "email_alerts", List.of(Pattern.compile("/api/v1/(email-settings|email-messages)(/.*)?")));

    private static final Set<String> CHANGES = Set.of("POST", "PUT", "PATCH", "DELETE");

    private final ObjectProvider<ServiceState> state;

    ServiceStateFilter(ObjectProvider<ServiceState> state) {
        this.state = state;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof ConsolePrincipal user
                && user.organization() != null) {
            ServiceState service = state.getIfAvailable(() -> ServiceState.NONE);
            String path = request.getRequestURI();
            Optional<String> feature = feature(path);
            if (feature.isPresent() && !service.enabled(user.organization(), feature.get())) {
                ApiErrorWriter.write(response, 403, "feature_disabled",
                        "This part of ClassGuard is turned off for your organization.");
                return;
            }
            if (CHANGES.contains(request.getMethod()) && !isSignOut(request) && service.maintenance().isPresent()) {
                response.setHeader("Retry-After", "300");
                ApiErrorWriter.write(response, 503, "maintenance",
                        "ClassGuard is in maintenance. Changes are not possible right now.");
                return;
            }
        }
        chain.doFilter(request, response);
    }

    static Optional<String> feature(String path) {
        for (Map.Entry<String, List<Pattern>> entry : ROUTES.entrySet()) {
            if (entry.getValue().stream().anyMatch(p -> p.matcher(path).matches())) {
                return Optional.of(entry.getKey());
            }
        }
        return Optional.empty();
    }

    private static boolean isSignOut(HttpServletRequest request) {
        return "DELETE".equals(request.getMethod()) && "/api/v1/session".equals(request.getRequestURI());
    }
}
