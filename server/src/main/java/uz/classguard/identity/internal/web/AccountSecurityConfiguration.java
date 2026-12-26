package uz.classguard.identity.internal.web;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.identity.internal.session.OwnSessions;
import uz.classguard.identity.internal.users.UserReach;
import uz.classguard.platform.api.Storage;

/** Own sessions and forced sign-out (D-184); a forced sign-out reaches only users the actor may manage (D-187). */
@Configuration(proxyBeanMethods = false)
class AccountSecurityConfiguration {

    @Bean
    OwnSessions ownSessions(Storage storage, AuditLog audit) {
        return new OwnSessions(storage, audit, Clock.systemUTC(), UserReach::manageable);
    }
}
