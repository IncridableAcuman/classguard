package uz.classguard.identity.internal.session;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RecentVerification;

/**
 * "V" of SRS §6.1 in the normal program (FR-IAM-005): the session's stored verification time is less than 5 minutes
 * old. Until the second factor is built, no session is ever verified, so every "V" route is refused with 403
 * {@code verification_required}; only the separate test build replaces this check.
 */
public final class StoredVerification implements RecentVerification {

    /** FR-IAM-005. */
    public static final Duration WINDOW = Duration.ofMinutes(5);

    private final Clock clock;

    public StoredVerification(Clock clock) {
        this.clock = clock;
    }

    @Override
    public boolean isRecent(ConsolePrincipal principal) {
        Instant verified = principal.verifiedAt();
        if (verified == null) {
            return false;
        }
        Instant now = clock.instant();
        return !verified.isAfter(now) && now.isBefore(verified.plus(WINDOW));
    }
}
