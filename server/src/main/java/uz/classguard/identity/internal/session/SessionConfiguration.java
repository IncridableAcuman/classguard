package uz.classguard.identity.internal.session;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.organization.api.OrganizationDirectory;
import uz.classguard.platform.api.Storage;

/** The session check of console requests (FR-IAM-004). */
@Configuration(proxyBeanMethods = false)
class SessionConfiguration {

    @Bean
    ConsoleSessions consoleSessions(Storage storage, AuditLog audit, OrganizationDirectory organizations) {
        return new ConsoleSessions(storage, audit, organizations, Clock.systemUTC());
    }
}
