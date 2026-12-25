package uz.classguard.identity.internal.signin;

import java.time.Clock;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.support.GenericApplicationContext;
import uz.classguard.audit.api.AuditLog;

/** The password-only completion for tests of other packages (stands in for the separate test build). */
public final class TestCompletions {

    private TestCompletions() {
    }

    public static SignInCompletion passwordOnly(AuditLog audit, Clock clock) {
        return new PasswordOnlyCompletion(audit, clock);
    }

    /** Adds the password-only completion as the primary one to a server started in a test. */
    public static ApplicationContextInitializer<GenericApplicationContext> passwordOnlyServer() {
        return context -> context.registerBean("passwordOnlyCompletion", SignInCompletion.class,
                () -> passwordOnly(context.getBean(AuditLog.class), Clock.systemUTC()),
                definition -> definition.setPrimary(true));
    }
}
