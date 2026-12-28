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

    /** Export of the device list (FR-ADM-003). */
    @Bean
    DeviceExport deviceExport(Storage storage, AuditLog audit) {
        return new DeviceExport(storage, audit, Clock.systemUTC());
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
    /** Room-device API of the AI Smart Classroom (D-277). */
    @Bean
    RoomSensors roomSensors(Storage storage, AuditLog audit, AuditStorageState storageState) {
        return new RoomSensors(storage, audit, storageState, Clock.systemUTC());
    }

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
    uz.classguard.device.api.DeviceRegistration deviceRegistration(AuditLog audit,
            uz.classguard.organization.api.Licensing licensing) {
        return new DeviceEnrollment(audit, licensing);
    }

    /** Computers that count against the device limit (map section 17, D-218): waiting or active. */
    @Bean
    uz.classguard.platform.api.ActiveDevices activeDevices() {
        return s -> s.queryOne("SELECT count(*) AS n FROM app.device WHERE state IN ('pending', 'active')")
                .map(r -> r.getLong("n")).orElse(0L);
    }

    /** Heartbeat of the agent (classroom track C-5a, D-157). */
    @Bean
    DeviceHeartbeat deviceHeartbeat(Storage storage, AuditLog audit, AuditStorageState storageState,
            uz.classguard.device.api.RulesChecksum rules) {
        return new DeviceHeartbeat(storage, audit, storageState, rules);
    }

    /** Agent releases: self-update and version management (map 6.10, 6.11); at most 8 downloads at once. */
    @Bean
    AgentReleases agentReleases(Storage storage, uz.classguard.device.api.AgentIdentity identity, AuditLog audit,
            AuditStorageState storageState) {
        return new AgentReleases(storage, identity, audit, storageState, Clock.systemUTC(), 8);
    }

    /** The Windows installer of this server (map 6.4, D-177); at most 4 downloads at once. */
    @Bean
    AgentInstallers agentInstallers(Storage storage, AuditLog audit, AuditStorageState storageState) {
        return new AgentInstallers(storage, audit, storageState, Clock.systemUTC(), 4);
    }

    /** Results of the managed device settings (FR-POL-004, FR-POL-005, D-240). */
    @Bean
    DeviceSettingResults deviceSettingResults(Storage storage, uz.classguard.device.api.AgentIdentity identity) {
        return new DeviceSettingResults(storage, identity);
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

    /** Entries and exits of rooms (map 22.4). */
    @Bean
    uz.classguard.platform.api.ReportSource roomEntriesReport(RoomSensors sensors) {
        return new RoomCountsReport(sensors);
    }

    /** Alerts on devices and their job (map section 12). */
    @Bean(destroyMethod = "close")
    DeviceAlerts deviceAlerts(Storage storage, AuditLog audit, AuditStorageState storageState,
            uz.classguard.platform.api.UserNotices notices, AlertMail mail,
            uz.classguard.platform.api.ServiceState services) {
        return DeviceAlerts.started(storage, audit, storageState, notices, mail, services, Clock.systemUTC());
    }

    /** E-mail of alerts (map 12.7, D-225): the password key is derived from the server key file of D-105. */
    @Bean
    AlertMail alertMail(Storage storage, AuditLog audit, AuditStorageState storageState,
            uz.classguard.platform.api.ServerKeys keys) {
        byte[] key = keys.signInFailureKey();
        try {
            return new AlertMail(storage, audit, storageState, MailPasswordCipher.derivedFrom(key), new SmtpClient(),
                    Clock.systemUTC());
        } finally {
            java.util.Arrays.fill(key, (byte) 0);
        }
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
