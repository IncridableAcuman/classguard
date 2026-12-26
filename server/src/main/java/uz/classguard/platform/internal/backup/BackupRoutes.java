package uz.classguard.platform.internal.backup;

import java.util.List;
import org.springframework.stereotype.Component;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;

/** Permission entry of the backup route (D-216). */
@Component
class BackupRoutes implements RouteRules {

    @Override
    public List<RouteRule> rules() {
        return List.of(RouteRule.permission("GET", "/api/v1/platform/backup", "service.view"));
    }
}
