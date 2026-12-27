package uz.classguard.identity.internal.web;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.identity.internal.signin.SecondFactorReset;
import uz.classguard.identity.internal.signin.SecondFactors;
import uz.classguard.identity.internal.users.UserReach;
import uz.classguard.platform.api.Storage;

/**
 * The owner reset of a second factor reaches only users the actor may manage (D-181 Q7, D-187); within 7 days of a
 * password reset it waits 24 hours (FR-IAM-009/4).
 */
@Configuration(proxyBeanMethods = false)
class FactorConfiguration {

    @Bean
    SecondFactorReset secondFactorReset(Storage storage, AuditLog audit, SecondFactors factors,
            uz.classguard.identity.internal.reset.PendingResets pending) {
        return new SecondFactorReset(storage, audit, factors, Clock.systemUTC(), UserReach::manageable,
                pending::delayFactor);
    }
}
