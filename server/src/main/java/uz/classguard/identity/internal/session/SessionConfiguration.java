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

    /** Own sessions and forced sign-out (D-184). TODO(D-187): pass UserReach once scoped administration exists. */
    @Bean
    OwnSessions ownSessions(Storage storage, AuditLog audit) {
        return new OwnSessions(storage, audit, Clock.systemUTC(), OwnSessions.Reach.ORGANIZATION);
    }

    /** FR-IAM-005 in the normal program; the separate test build registers its own primary bean. */
    @Bean
    uz.classguard.platform.api.RecentVerification recentVerification() {
        return new StoredVerification(Clock.systemUTC());
    }
}
