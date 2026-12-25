package uz.classguard.policy.internal;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.device.api.GroupReach;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.Storage;

@Configuration(proxyBeanMethods = false)
class PolicyConfiguration {

    @Bean
    Policies policies(Storage storage, AuditLog audit, AuditStorageState storageState, GroupReach groups) {
        return new Policies(storage, audit, storageState, groups, Clock.systemUTC());
    }

    /** The policy side of the group routes (FR-DEV-007): device defines the interface, policy implements it. */
    @Bean
    uz.classguard.device.api.GroupPolicies groupPolicies(AuditLog audit) {
        return new PolicyGroupLinks(audit);
    }
}
