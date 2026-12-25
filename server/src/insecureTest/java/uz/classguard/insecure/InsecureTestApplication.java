package uz.classguard.insecure;

import jakarta.servlet.Filter;
import java.time.Clock;
import org.slf4j.LoggerFactory;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.support.GenericApplicationContext;
import uz.classguard.ClassGuardApplication;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.identity.internal.signin.PasswordOnlyCompletion;
import uz.classguard.identity.internal.reset.ResetFactorCheck;
import uz.classguard.identity.internal.signin.SignInCompletion;
import uz.classguard.platform.api.RecentVerification;
import uz.classguard.platform.internal.storage.TestDatabaseOnly;

/**
 * The separate insecure-test build (SECURITY_ARCHITECTURE §2.2, D-44): the normal server with four replacements, a
 * complete sign-in by the password step alone, no check of the recent verification "V" (FR-IAM-002/4, SRS §6.1), a
 * password reset completed without the factor code (FR-IAM-009, the same rule) and
 * the rule that the database must have the test mark. It keeps every
 * other rule of the normal server, in M1 also the loopback-only address (D-81). It warns at the start and in every
 * answer. Only invented data and own test devices; never reachable from the internet.
 */
public final class InsecureTestApplication {

    public static final String WARNING = "INSECURE TEST BUILD: sign-in without the second factor; only invented data"
            + " on a test database";

    /** Header of every answer of this build. */
    public static final String WARNING_HEADER = "X-ClassGuard-Build";

    private InsecureTestApplication() {
    }

    public static void main(String[] args) {
        builder().run(args);
    }

    public static SpringApplicationBuilder builder() {
        return new SpringApplicationBuilder(ClassGuardApplication.class).initializers(initializer());
    }

    /** The replacements of this build, for a server started in tests as well. */
    public static ApplicationContextInitializer<GenericApplicationContext> initializer() {
        return context -> {
            LoggerFactory.getLogger(InsecureTestApplication.class).warn(WARNING);
            TestDatabaseOnly.register(context);
            context.registerBean("passwordOnlyCompletion", SignInCompletion.class,
                    () -> new PasswordOnlyCompletion(context.getBean(AuditLog.class), Clock.systemUTC()),
                    definition -> definition.setPrimary(true));
            context.registerBean("noVerificationCheck", RecentVerification.class, () -> principal -> true,
                    definition -> definition.setPrimary(true));
            context.registerBean("noResetFactorCheck", ResetFactorCheck.class,
                    () -> (session, organization, user, code) -> ResetFactorCheck.Outcome.VERIFIED,
                    definition -> definition.setPrimary(true));
            context.registerBean("insecureTestWarning", Filter.class, () -> (request, response, chain) -> {
                ((jakarta.servlet.http.HttpServletResponse) response).setHeader(WARNING_HEADER, "insecure-test");
                chain.doFilter(request, response);
            });
        };
    }
}
