package uz.classguard.platform.internal.web;

import java.util.List;
import org.springframework.stereotype.Component;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;

/** Permission entry of {@code /health} (SRS §6.4: no session; the only health route, D-91, D-96). */
@Component
class PlatformRoutes implements RouteRules {

    @Override
    public List<RouteRule> rules() {
        return List.of(RouteRule.open("GET", "/health"));
    }
}
