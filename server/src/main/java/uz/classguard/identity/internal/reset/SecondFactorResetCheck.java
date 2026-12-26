package uz.classguard.identity.internal.reset;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import uz.classguard.identity.internal.signin.SecondFactors;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.StorageSession;

/**
 * The factor check of a password reset in the normal program (FR-IAM-009/3, D-181): the user confirms the existing
 * second factor with a TOTP code (a recovery code is not enough). A user without a confirmed factor has none to
 * confirm and registers one at the next sign-in; but when the factor was reset by an owner within the last 7 days,
 * password and factor would both be replaced, so the reset cannot be completed here (FR-IAM-009/4: such a second reset
 * takes effect only after 24 hours, through the delayed reset).
 */
public final class SecondFactorResetCheck implements ResetFactorCheck {

    static final Duration RECENT = Duration.ofDays(7);

    private final SecondFactors factors;
    private final Clock clock;

    public SecondFactorResetCheck(SecondFactors factors, Clock clock) {
        this.factors = factors;
        this.clock = clock;
    }

    @Override
    public Outcome check(StorageSession s, OrganizationId organization, UUID user, String code) {
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        SecondFactors.Account account = new SecondFactors.Account(organization, user);
        if (factors.confirmed(s, account)) {
            return code != null && factors.checkCode(s, account, code, now, false) ? Outcome.VERIFIED
                    : Outcome.REFUSED;
        }
        Instant reset = s.queryOne("SELECT factor_reset_at FROM app.user_account WHERE id = ?", user)
                .map(r -> r.getInstant("factor_reset_at")).orElse(null);
        return reset != null && reset.isAfter(now.minus(RECENT)) ? Outcome.NOT_AVAILABLE : Outcome.VERIFIED;
    }
}
