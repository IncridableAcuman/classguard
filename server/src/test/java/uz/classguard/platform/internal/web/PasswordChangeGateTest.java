package uz.classguard.platform.internal.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import uz.classguard.platform.api.AccessScope;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.RecentVerification;
import uz.classguard.platform.api.RouteRule;

/**
 * PO decision 2026-12-26: a session that still has the administrator's one-time password reaches only the own account,
 * the first password change and the sign-out; every other console route, even one of its permissions, answers
 * {@code password_change_required}. Open routes stay open; an account with an own password is not affected.
 */
class PasswordChangeGateTest {

    private static final RecentVerification ALWAYS = p -> true;

    private static ConsolePrincipal owner(boolean oneTimePassword) {
        return new ConsolePrincipal(new OrganizationId(UUID.randomUUID()), UUID.randomUUID(), "Owner",
                UUID.randomUUID(), Set.of("device.read", "user.manage"), Instant.now().plusSeconds(600),
                Instant.now(), AccessScope.ORGANIZATION, oneTimePassword);
    }

    @Test
    void onlyTheOwnAccountTheFirstChangeAndTheSignOutAreReached() {
        ConsolePrincipal marked = owner(true);
        assertThat(RouteAccess.decide(RouteRule.session("GET", "/api/v1/me"), marked, ALWAYS))
                .isEqualTo(RouteAccess.Decision.ALLOW);
        assertThat(RouteAccess.decide(RouteRule.session("PUT", "/api/v1/me/initial-password"), marked, ALWAYS))
                .isEqualTo(RouteAccess.Decision.ALLOW);
        assertThat(RouteAccess.decide(RouteRule.session("DELETE", "/api/v1/session"), marked, ALWAYS))
                .isEqualTo(RouteAccess.Decision.ALLOW);
        assertThat(RouteAccess.decide(RouteRule.permission("GET", "/api/v1/devices", "device.read"), marked, ALWAYS))
                .isEqualTo(RouteAccess.Decision.PASSWORD_CHANGE_REQUIRED);
        assertThat(RouteAccess.decide(RouteRule.verified("POST", "/api/v1/users", "user.manage"), marked, ALWAYS))
                .isEqualTo(RouteAccess.Decision.PASSWORD_CHANGE_REQUIRED);
        assertThat(RouteAccess.decide(RouteRule.sessionVerified("PUT", "/api/v1/me/password"), marked, ALWAYS))
                .isEqualTo(RouteAccess.Decision.PASSWORD_CHANGE_REQUIRED);
        assertThat(RouteAccess.decide(RouteRule.open("GET", "/welcome/"), marked, ALWAYS))
                .isEqualTo(RouteAccess.Decision.ALLOW);
    }

    @Test
    void anOwnPasswordReachesEverythingItsPermissionsAllow() {
        ConsolePrincipal own = owner(false);
        assertThat(RouteAccess.decide(RouteRule.permission("GET", "/api/v1/devices", "device.read"), own, ALWAYS))
                .isEqualTo(RouteAccess.Decision.ALLOW);
        assertThat(RouteAccess.decide(RouteRule.sessionVerified("PUT", "/api/v1/me/password"), own, ALWAYS))
                .isEqualTo(RouteAccess.Decision.ALLOW);
    }
}
