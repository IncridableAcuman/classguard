package uz.classguard.policy.internal;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.device.api.FleetStatistics;
import uz.classguard.platform.api.Storage;

/** The dashboard and its daily history job (map section 14, D-209 to D-212). */
@Configuration(proxyBeanMethods = false)
class DashboardConfiguration {

    @Bean(destroyMethod = "close")
    Dashboard dashboard(Storage storage, AuditLog audit, FleetStatistics fleet, EffectiveRules effective) {
        return Dashboard.started(storage, audit, fleet, effective);
    }
}
