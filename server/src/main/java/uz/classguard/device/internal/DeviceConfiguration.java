package uz.classguard.device.internal;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.Storage;

/** Beans of the device module (console side of M3). */
@Configuration(proxyBeanMethods = false)
class DeviceConfiguration {

    @Bean
    DeviceDirectory deviceDirectory(Storage storage) {
        return new DeviceDirectory(storage, Clock.systemUTC());
    }

    @Bean
    DeviceLifecycle deviceLifecycle(Storage storage, AuditLog audit, AuditStorageState storageState) {
        return new DeviceLifecycle(storage, audit, storageState, Clock.systemUTC());
    }

    @Bean
    DeviceGroups deviceGroups(Storage storage, AuditLog audit, AuditStorageState storageState,
            uz.classguard.device.api.GroupPolicies policies) {
        return new DeviceGroups(storage, audit, storageState, policies, Clock.systemUTC());
    }

    /** Buildings, floors and the place of a room (map section 3, D-189). */
    @Bean
    DeviceBuildings deviceBuildings(Storage storage, AuditLog audit, AuditStorageState storageState) {
        return new DeviceBuildings(storage, audit, storageState, Clock.systemUTC());
    }

    /** Departments (map item 3.10, D-190). */
    @Bean
    DeviceDepartments deviceDepartments(Storage storage, AuditLog audit, AuditStorageState storageState) {
        return new DeviceDepartments(storage, audit, storageState, Clock.systemUTC());
    }

    /** Branches and rooms (classroom track C-1, D-165). */
    @Bean
    DeviceRooms deviceRooms(Storage storage, AuditLog audit, AuditStorageState storageState,
            uz.classguard.device.api.RoomRules roomRules) {
        return new DeviceRooms(storage, audit, storageState, roomRules, Clock.systemUTC());
    }

    /** Creation of pending devices by enrollment (approved arrow enrollment → device, D-110 option A). */
    @Bean
    uz.classguard.device.api.DeviceRegistration deviceRegistration(AuditLog audit) {
        return new DeviceEnrollment(audit);
    }

    /** Heartbeat of the agent (classroom track C-5a, D-157). */
    @Bean
    DeviceHeartbeat deviceHeartbeat(Storage storage, AuditLog audit, AuditStorageState storageState,
            uz.classguard.device.api.RulesChecksum rules) {
        return new DeviceHeartbeat(storage, audit, storageState, rules);
    }

    /** Hardware and system inventory (FR-INV-001, device map 5.12 to 5.14). */
    @Bean
    DeviceInventory deviceInventory(Storage storage, uz.classguard.device.api.AgentIdentity identity) {
        return new DeviceInventory(storage, identity);
    }

    /** Reports of the device module (map 15.1, 15.2, 15.6). */
    @Bean
    uz.classguard.platform.api.ReportSource deviceReport(Storage storage) {
        return new DeviceReports.Devices(storage);
    }

    @Bean
    uz.classguard.platform.api.ReportSource organizationReport(Storage storage) {
        return new DeviceReports.Organization(storage);
    }

    @Bean
    uz.classguard.platform.api.ReportSource applicationReport(Storage storage) {
        return new DeviceReports.Applications(storage);
    }

    /** Alerts on devices and their job (map section 12). */
    @Bean(destroyMethod = "close")
    DeviceAlerts deviceAlerts(Storage storage, AuditLog audit, AuditStorageState storageState) {
        return DeviceAlerts.started(storage, audit, storageState, Clock.systemUTC());
    }

    /** Unwanted software: patterns and findings (APP-01, application map 9.6). */
    @Bean
    UnwantedSoftware unwantedSoftware(Storage storage, AuditLog audit, AuditStorageState storageState) {
        return new UnwantedSoftware(storage, audit, storageState, Clock.systemUTC());
    }

    /** Who an agent is, for agent routes of other modules (classroom track C-4). */
    @Bean
    uz.classguard.device.api.AgentIdentity agentIdentity(Storage storage) {
        return new DeviceAgentIdentity(storage);
    }

    /** FR-AGENT-004: renewal of the device credential. */
    @Bean
    DeviceCredentialRenewal deviceCredentialRenewal(Storage storage, uz.classguard.device.api.AgentIdentity identity,
            AuditLog audit, AuditStorageState storageState) {
        return new DeviceCredentialRenewal(storage, identity, audit, storageState);
    }

    /** Read access of policy to rooms (classroom track C-2). */
    @Bean
    uz.classguard.device.api.RoomReach roomReach() {
        return new DeviceRoomReach();
    }

    /** Read access of policy to static groups (approved arrow policy → device, FR-POL-002). */
    @Bean
    uz.classguard.device.api.GroupReach groupReach() {
        return new DeviceGroupReach();
    }
}
