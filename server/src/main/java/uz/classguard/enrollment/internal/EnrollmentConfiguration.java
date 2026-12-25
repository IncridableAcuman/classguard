package uz.classguard.enrollment.internal;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.Storage;

@Configuration(proxyBeanMethods = false)
class EnrollmentConfiguration {

    @Bean
    EnrollmentTokens enrollmentTokens(Storage storage, AuditLog audit, AuditStorageState storageState) {
        return new EnrollmentTokens(storage, audit, storageState, Clock.systemUTC());
    }
}
