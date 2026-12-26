package uz.classguard.organization.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.util.Set;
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
 * D-220: once an organization's subscription has ended more than the grace period ago, every change a user of it asks
 * for in the console is refused with 403 {@code subscription_expired}. Reading stays possible, as do signing in and
 * out (and their second step), the user's own account ({@code /api/v1/me/...}) and entering an activation code. Agent
 * routes and the Platform Operator are not affected: enrolled computers keep their rules. Runs after the route check,
 * so only signed-in users reach it.
 */
@Configuration(proxyBeanMethods = false)
class ReadOnlySubscription implements WebMvcConfigurer {

    private static final Set<String> READING = Set.of("GET", "HEAD", "OPTIONS");

    private final SubscriptionService subscriptions;

    ReadOnlySubscription(SubscriptionService subscriptions) {
        this.subscriptions = subscriptions;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
                    throws java.io.IOException {
                if (READING.contains(request.getMethod()) || allowed(request.getRequestURI())) {
                    return true;
                }
                Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
                if (authentication == null || !(authentication.getPrincipal() instanceof ConsolePrincipal user)
                        || user.organization() == null || !subscriptions.readOnly(user.organization())) {
                    return true;
                }
                response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                response.setContentType("application/json");
                response.setCharacterEncoding(StandardCharsets.UTF_8.name());
                response.getWriter().write(JsonMapper.builder().build().writeValueAsString(ApiError.of(
                        "subscription_expired",
                        "The subscription has ended. Changes are possible again after it is renewed.")));
                return false;
            }
        }).addPathPatterns("/api/v1/**");
    }

    /** Routes a user of a read-only organization still uses (D-220). */
    static boolean allowed(String path) {
        return path.equals("/api/v1/session") || path.startsWith("/api/v1/session/")
                || path.startsWith("/api/v1/me/") || path.equals("/api/v1/subscription/activation");
    }
}
