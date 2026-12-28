package uz.classguard.organization.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import tools.jackson.databind.json.JsonMapper;
import uz.classguard.organization.internal.SubscriptionService;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;

/**
 * D-285 (replaces the read-only console of D-220): once an organization's subscription has ended more than the grace
 * period ago, the console is closed for its users: every request is refused with 403 {@code subscription_expired},
 * reading included, except signing in and out (and their second step), the user's own account ({@code /api/v1/me}
 * and below) and the subscription itself ({@code /api/v1/subscription} and below: the state, ordering and paying
 * computers, entering an activation code). Agent routes and the Platform Operator are not affected: enrolled computers
 * keep their last rules. Runs after the route check, so only signed-in users reach it.
 */
@Configuration(proxyBeanMethods = false)
class BlockedSubscription implements WebMvcConfigurer {

    private final SubscriptionService subscriptions;

    BlockedSubscription(SubscriptionService subscriptions) {
        this.subscriptions = subscriptions;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
                    throws java.io.IOException {
                if (allowed(request.getRequestURI())) {
                    return true;
                }
                Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
                if (authentication == null || !(authentication.getPrincipal() instanceof ConsolePrincipal user)
                        || user.organization() == null || !subscriptions.blocked(user.organization())) {
                    return true;
                }
                response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                response.setContentType("application/json");
                response.setCharacterEncoding(StandardCharsets.UTF_8.name());
                response.getWriter().write(JsonMapper.builder().build().writeValueAsString(ApiError.of(
                        "subscription_expired",
                        "The subscription has ended. The console opens again after it is paid.")));
                return false;
            }
        }).addPathPatterns("/api/v1/**");
    }

    /** Routes a user of a blocked organization still uses (D-285). */
    static boolean allowed(String path) {
        return path.equals("/api/v1/session") || path.startsWith("/api/v1/session/")
                || path.equals("/api/v1/me") || path.startsWith("/api/v1/me/")
                || path.equals("/api/v1/subscription") || path.startsWith("/api/v1/subscription/");
    }
}
