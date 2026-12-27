package uz.classguard.identity.internal.reset;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.identity.internal.password.PasswordGate;
import uz.classguard.identity.internal.password.PasswordHashing;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.Storage;

/** Beans of FR-IAM-009 and of the own password change (FR-IAM-004/3); the factor check of D-181. */
@Configuration(proxyBeanMethods = false)
class ResetConfiguration {

    @Bean
    ResetFactorCheck secondFactorResetCheck(uz.classguard.identity.internal.signin.SecondFactors factors) {
        return new SecondFactorResetCheck(factors, Clock.systemUTC());
    }

    /** FR-IAM-009/4: the second of a password and a factor reset within 7 days waits 24 hours. */
    @Bean(destroyMethod = "close")
    PendingResets pendingResets(Storage storage, AuditLog audit,
            uz.classguard.identity.internal.signin.SecondFactors factors) {
        return PendingResets.started(storage, audit, factors,
                uz.classguard.identity.internal.users.UserReach::manageable, Clock.systemUTC());
    }

    /** Reaches only users the actor may manage (D-187). */
    @Bean
    PasswordResets passwordResets(Storage storage, AuditLog audit, PasswordHashing hashing, PasswordGate gate,
            ResetFactorCheck factor, AuditStorageState storageState, PendingResets pending) {
        return new PasswordResets(storage, audit, hashing, gate, factor, storageState, Clock.systemUTC(),
                uz.classguard.identity.internal.users.UserReach::manageable, pending::delayPassword);
    }

    @Bean
    PasswordChange passwordChange(Storage storage, AuditLog audit, PasswordHashing hashing, PasswordGate gate,
            AuditStorageState storageState) {
        return new PasswordChange(storage, audit, hashing, gate, storageState, Clock.systemUTC());
    }
}
