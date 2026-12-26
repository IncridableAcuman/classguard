package uz.classguard.identity.internal.web;

import java.util.List;
import org.springframework.stereotype.Component;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;

/** The employee directory (map 4.12, register §1.35): every open console session, no permission. */
@Component
class DirectoryRoutes implements RouteRules {

    @Override
    public List<RouteRule> rules() {
        return List.of(RouteRule.session("GET", "/api/v1/directory"));
    }
}
