package uz.classguard.device.internal;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.RulesSigningKey;
import uz.classguard.platform.api.Storage;

/** Bean of the agent removal codes (map 6.15, D-267). */
@Configuration(proxyBeanMethods = false)
class DeviceRemovalCodeConfiguration {

    @Bean
    DeviceRemovalCodes deviceRemovalCodes(Storage storage, AuditLog audit, AuditStorageState storageState,
            RulesSigningKey key) {
        return new DeviceRemovalCodes(storage, audit, storageState, key, Clock.systemUTC());
    }
}
