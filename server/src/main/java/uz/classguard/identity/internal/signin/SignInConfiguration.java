package uz.classguard.identity.internal.signin;

import java.time.Clock;
import java.time.Duration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.identity.internal.password.PasswordGate;
import uz.classguard.identity.internal.password.PasswordHashing;
import uz.classguard.platform.api.RefusedRequests;
import uz.classguard.platform.api.ServerKeys;
import uz.classguard.platform.api.Storage;

/**
 * Beans of the password step. Starting values (SECURITY_ARCHITECTURE §2, D-58, D-63): 4 parallel calculations, 2 s
 * longest wait, 16 waiting sign-ins (measured on the developer computer in part 8; confirmed on the real server before
 * the pilot). The normal program has only the completion that needs the second factor.
 */
@Configuration(proxyBeanMethods = false)
class SignInConfiguration {

    @Bean
    PasswordHashing passwordHashing() {
        return new PasswordHashing();
    }

    @Bean
    PasswordGate passwordGate() {
        return new PasswordGate(4, Duration.ofSeconds(2), 16);
    }

    @Bean
    StorageState storageState(Storage storage, AuditLog audit) {
        return new StorageState(storage, audit, Clock.systemUTC());
    }

    @Bean
    SignInCompletion secondFactorRequired() {
        return new SignInCompletion.SecondFactorRequired();
    }

    @Bean
    SignInService signInService(Storage storage, AuditLog audit, PasswordHashing hashing, PasswordGate gate,
            StorageState storageState, ServerKeys keys, SignInCompletion completion, RefusedRequests refused) {
        return new SignInService(storage, audit, hashing, gate, storageState, new FailureKey(keys.signInFailureKey()),
                SignInSettings.defaults(), Clock.systemUTC(), completion, refused);
    }
}
