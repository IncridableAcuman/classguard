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

    /** D-270: screen sessions with consent; the pictures stay in this process's memory. */
    @Bean
    ScreenSessions screenSessions(Storage storage, AuditLog audit, AuditStorageState storageState,
            AgentIdentity identity) {
        return new ScreenSessions(storage, audit, storageState, identity, Clock.systemUTC());
    }

    /** D-278: AI IT operations, part 1; computed from stored numbers, fixes as device tasks. */
    @Bean
    DeviceInsights deviceInsights(Storage storage, AuditLog audit, AuditStorageState storageState, DeviceTasks tasks) {
        return new DeviceInsights(storage, audit, storageState, tasks);
    }

    /** D-258: software packages; at most 4 agents download one at the same time. */
    @Bean
    SoftwarePackages softwarePackages(Storage storage, AuditLog audit, AuditStorageState storageState,
            AgentIdentity identity) {
        return new SoftwarePackages(storage, audit, storageState, identity, Clock.systemUTC(), 4);
    }
}
