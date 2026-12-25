package uz.classguard.identity.internal.reset;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.identity.internal.password.PasswordGate;
import uz.classguard.identity.internal.password.PasswordHashing;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.Storage;

/** Beans of FR-IAM-009. The normal program has only {@link ResetFactorCheck.FactorNotAvailable} (B-8). */
@Configuration(proxyBeanMethods = false)
class ResetConfiguration {

    @Bean
    ResetFactorCheck factorNotAvailable() {
        return new ResetFactorCheck.FactorNotAvailable();
    }

    @Bean
    PasswordResets passwordResets(Storage storage, AuditLog audit, PasswordHashing hashing, PasswordGate gate,
            ResetFactorCheck factor, AuditStorageState storageState) {
        return new PasswordResets(storage, audit, hashing, gate, factor, storageState, Clock.systemUTC());
    }
}
