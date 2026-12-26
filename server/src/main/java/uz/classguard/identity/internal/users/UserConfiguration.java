package uz.classguard.identity.internal.users;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.identity.internal.password.PasswordGate;
import uz.classguard.identity.internal.password.PasswordHashing;
import uz.classguard.organization.api.Invitations;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.Storage;

/** Beans of the user administration (FR-ORG-002, FR-ORG-003); the password gate is shared with sign-in. */
@Configuration(proxyBeanMethods = false)
class UserConfiguration {

    @Bean
    UserAdministration userAdministration(Storage storage, AuditLog audit, Invitations invitations,
            PasswordHashing hashing, PasswordGate gate, AuditStorageState storageState) {
        return new UserAdministration(storage, audit, invitations, hashing, gate, Clock.systemUTC(), storageState);
    }

    @Bean
    WorkDetails workDetails(Storage storage, AuditLog audit, AuditStorageState storageState) {
        return new WorkDetails(storage, audit, storageState);
    }

    @Bean
    EmployeeDirectory employeeDirectory(Storage storage) {
        return new EmployeeDirectory(storage);
    }

    @Bean
    CustomRoles customRoles(Storage storage, AuditLog audit, AuditStorageState storageState) {
        return new CustomRoles(storage, audit, Clock.systemUTC(), storageState);
    }
}
