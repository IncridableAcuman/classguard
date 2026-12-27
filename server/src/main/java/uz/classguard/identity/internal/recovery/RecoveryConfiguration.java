package uz.classguard.identity.internal.recovery;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.identity.internal.password.PasswordGate;
import uz.classguard.identity.internal.password.PasswordHashing;
import uz.classguard.identity.internal.signin.SecondFactors;
import uz.classguard.organization.api.OrganizationDirectory;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.Storage;

/** FR-IAM-006 steps 2 to 6 (D-247): access recovery by the Platform Operator, with its job every minute. */
@Configuration(proxyBeanMethods = false)
class RecoveryConfiguration {

    @Bean(destroyMethod = "close")
    AccessRecoveries accessRecoveries(Storage storage, AuditLog audit, OrganizationDirectory organizations,
            SecondFactors factors, PasswordHashing hashing, PasswordGate gate, AuditStorageState storageState) {
        return AccessRecoveries.started(storage, audit, organizations, factors, hashing, gate, storageState,
                Clock.systemUTC());
    }
}
