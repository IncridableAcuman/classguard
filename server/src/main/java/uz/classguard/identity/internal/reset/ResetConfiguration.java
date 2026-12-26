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

    @Bean
    PasswordResets passwordResets(Storage storage, AuditLog audit, PasswordHashing hashing, PasswordGate gate,
            ResetFactorCheck factor, AuditStorageState storageState) {
        return new PasswordResets(storage, audit, hashing, gate, factor, storageState, Clock.systemUTC());
    }

    @Bean
    PasswordChange passwordChange(Storage storage, AuditLog audit, PasswordHashing hashing, PasswordGate gate,
            AuditStorageState storageState) {
        return new PasswordChange(storage, audit, hashing, gate, storageState, Clock.systemUTC());
    }
}
