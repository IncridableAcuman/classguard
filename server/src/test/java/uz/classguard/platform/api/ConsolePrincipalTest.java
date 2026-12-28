package uz.classguard.platform.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;

class ConsolePrincipalTest {

    private static final OrganizationId ORG = new OrganizationId(UUID.randomUUID());

    private static ConsolePrincipal user(OrganizationId org, String... permissions) {
        return new ConsolePrincipal(org, UUID.randomUUID(), "Admin", UUID.randomUUID(), Set.of(permissions),
                Instant.parse("2026-12-28T12:00:00Z"), null);
    }

    @Test
    void aServiceGetsTheOrganizationOnlyOfAUserWithThePermission() {
        assertThat(ConsolePrincipal.organizationWith(user(ORG, "device.read"), "device.read")).isEqualTo(ORG);
        assertThatThrownBy(() -> ConsolePrincipal.organizationWith(user(ORG, "device.read"), "device.manage"))
                .isInstanceOf(IllegalStateException.class).hasMessage("not a user with device.manage");
        // A Platform Operator has no organization; no principal at all is the same programming error.
        assertThatThrownBy(() -> ConsolePrincipal.organizationWith(user(null, "device.read"), "device.read"))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> ConsolePrincipal.organizationWith(null, "device.read"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void noRoomOrBranchIsReachedOnlyOrganizationWide() {
        UUID room = UUID.randomUUID();
        UUID branch = UUID.randomUUID();
        AccessScope limited = AccessScope.limited(Set.of(branch), Set.of(room));
        assertThat(limited.reachesRoom(room)).isTrue();
        assertThat(limited.reachesRoom(UUID.randomUUID())).isFalse();
        assertThat(limited.reachesRoom(null)).isFalse();
        assertThat(limited.reachesBranch(branch)).isTrue();
        assertThat(limited.reachesBranch(null)).isFalse();
        assertThat(AccessScope.ORGANIZATION.reachesRoom(null)).isTrue();
        assertThat(AccessScope.ORGANIZATION.reachesBranch(null)).isTrue();
    }
}
