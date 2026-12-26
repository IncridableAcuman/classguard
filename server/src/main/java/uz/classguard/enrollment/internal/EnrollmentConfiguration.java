package uz.classguard.enrollment.internal;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.device.api.DeviceRegistration;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.Storage;

@Configuration(proxyBeanMethods = false)
class EnrollmentConfiguration {

    @Bean
    EnrollmentTokens enrollmentTokens(Storage storage, AuditLog audit, AuditStorageState storageState) {
        return new EnrollmentTokens(storage, audit, storageState, Clock.systemUTC());
    }

    /** Enrollment by the agent (FR-DEV-002, D-110 A); the failure limit of D-159 lives in memory inside it. */
    @Bean
    DeviceEnrollmentService deviceEnrollmentService(Storage storage, AuditLog audit, AuditStorageState storageState,
            DeviceRegistration devices) {
        return new DeviceEnrollmentService(storage, audit, storageState, devices, Clock.systemUTC());
    }

    /** D-159: the token routes fall under the general console limit of 300 requests per user per minute. */
    @Bean
    UserMinuteLimit enrollmentTokenRouteLimit() {
        return new UserMinuteLimit(Clock.systemUTC());
    }
}
