package uz.classguard.device.internal;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.device.api.AgentIdentity;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.RulesSigningKey;
import uz.classguard.platform.api.Storage;

/** Beans of the typed device tasks (map section 11, D-200). */
@Configuration(proxyBeanMethods = false)
class DeviceTaskConfiguration {

    @Bean
    DeviceTasks deviceTasks(Storage storage, AuditLog audit, AuditStorageState storageState, AgentIdentity identity,
            RulesSigningKey key) {
        return new DeviceTasks(storage, audit, storageState, identity, Clock.systemUTC(), key);
    }
}
