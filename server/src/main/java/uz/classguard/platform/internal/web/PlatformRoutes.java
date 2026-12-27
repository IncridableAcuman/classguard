package uz.classguard.platform.internal.web;

import java.util.List;
import org.springframework.stereotype.Component;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;

/**
 * Permission entries of {@code /health} (SRS §6.4: no session; the only health route, D-91, D-96) and of the console
 * files ({@link ConsoleFiles}, ADR-003): static pages without data, open like the sign-in page they lead to. Every
 * datum the console shows comes from an API route with its own entry.
 */
@Component
class PlatformRoutes implements RouteRules {

    @Override
    public List<RouteRule> rules() {
        return List.of(RouteRule.open("GET", "/health"),
                RouteRule.open("GET", "/"),
                RouteRule.open("GET", "/sign-in"),
                RouteRule.open("GET", "/devices"),
                RouteRule.open("GET", "/devices/{id}"),
                RouteRule.open("GET", "/groups"),
                RouteRule.open("GET", "/groups/{id}"),
                RouteRule.open("GET", "/rooms"),
                RouteRule.open("GET", "/rooms/{id}"),
                RouteRule.open("GET", "/structure"),
                RouteRule.open("GET", "/departments"),
                RouteRule.open("GET", "/departments/{id}"),
                RouteRule.open("GET", "/site-rules"),
                RouteRule.open("GET", "/site-rules/{id}"),
                RouteRule.open("GET", "/site-rule-levels"),
                RouteRule.open("GET", "/monitoring"),
                RouteRule.open("GET", "/dashboard"),
                RouteRule.open("GET", "/site-rule-compliance"),
                RouteRule.open("GET", "/policies"),
                RouteRule.open("GET", "/policies/{id}"),
                RouteRule.open("GET", "/enrollment-tokens"),
                RouteRule.open("GET", "/organization"),
                RouteRule.open("GET", "/organizations"),
                RouteRule.open("GET", "/backup"),
                RouteRule.open("GET", "/inquiries"),
                RouteRule.open("GET", "/subscription"),
                RouteRule.open("GET", "/subscriptions"),
                RouteRule.open("GET", "/subscriptions/{id}"),
                RouteRule.open("GET", "/integrations"),
                RouteRule.open("GET", "/audit"),
                RouteRule.open("GET", "/roles"),
                RouteRule.open("GET", "/users"),
                RouteRule.open("GET", "/directory"),
                RouteRule.open("GET", "/profile"),
                RouteRule.open("GET", "/assets/{name}"),
                // The public landing page (LandingFiles): static files, no data.
                RouteRule.open("GET", "/welcome"),
                RouteRule.open("GET", "/welcome/"),
                RouteRule.open("GET", "/welcome/{name}"),
                RouteRule.open("GET", "/welcome/assets/{name}"));
    }
}
