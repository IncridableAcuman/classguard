package uz.classguard.identity.internal.signin;

import java.time.Clock;
import java.time.temporal.ChronoUnit;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.platform.api.StorageSession;

/**
 * Complete sign-in by the password step alone: only in the separate insecure-test build (SECURITY_ARCHITECTURE §2.2,
 * D-44, FR-IAM-002/4). It lives in the source set {@code insecureTest}, never in the normal program.
 */
public final class PasswordOnlyCompletion implements SignInCompletion {

    private final AuditLog audit;
    private final Clock clock;

    public PasswordOnlyCompletion(AuditLog audit, Clock clock) {
        this.audit = audit;
        this.clock = clock;
    }

    @Override
    public SignInResult complete(StorageSession s, PasswordAccepted accepted) {
        return SessionOpening.open(s, audit, accepted, clock.instant().truncatedTo(ChronoUnit.MICROS), false);
    }
}
