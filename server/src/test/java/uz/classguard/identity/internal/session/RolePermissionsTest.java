package uz.classguard.identity.internal.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;

/**
 * SRS §5 written out once more, row by row, and compared with the role table of the program (FR-IAM-007/1, AT-011
 * permission part), plus the verification window of FR-IAM-005.
 */
class RolePermissionsTest {

    /** Columns: Platform Operator, Owner, IT Administrator, Read-only Operator (SRS §5). */
    private static final Map<String, String> SRS_TABLE = new LinkedHashMap<>();

    static {
        SRS_TABLE.put("org.manage", "Y---");
        SRS_TABLE.put("service.view", "Y---");
        SRS_TABLE.put("release.manage", "Y---");
        SRS_TABLE.put("organization.manage", "-Y--");
        SRS_TABLE.put("user.manage", "-Y--");
        SRS_TABLE.put("audit.read", "-YY-");
        SRS_TABLE.put("device.read", "-YYY");
        SRS_TABLE.put("device.enroll", "-YY-");
        SRS_TABLE.put("device.manage", "-YY-");
        SRS_TABLE.put("group.manage", "-YY-");
        SRS_TABLE.put("policy.read", "-YYY");
        SRS_TABLE.put("policy.manage", "-YY-");
        SRS_TABLE.put("data.export", "-Y--");
    }

    private static Set<String> column(int index) {
        Set<String> permissions = new TreeSet<>();
        SRS_TABLE.forEach((permission, row) -> {
            if (row.charAt(index) == 'Y') {
                permissions.add(permission);
            }
        });
        return permissions;
    }

    @Test
    void everyRoleHasExactlyThePermissionsOfTheSrsTable() {
        assertThat(Permissions.PLATFORM_OPERATOR).containsExactlyInAnyOrderElementsOf(column(0));
        assertThat(Permissions.of("owner")).containsExactlyInAnyOrderElementsOf(column(1));
        assertThat(Permissions.of("it_administrator")).containsExactlyInAnyOrderElementsOf(column(2));
        assertThat(Permissions.of("read_only")).containsExactlyInAnyOrderElementsOf(column(3));
        assertThat(ConsoleSessions.OPERATOR_PERMISSIONS).isEqualTo(Permissions.PLATFORM_OPERATOR);
    }

    @Test
    void theCatalogNamesEveryPermissionOfTheTableAndNothingElse() {
        assertThat(Permissions.ALL).containsExactlyInAnyOrderElementsOf(SRS_TABLE.keySet());
    }

    /** FR-IAM-007/3: the operator holds no permission of an organization's data, and no user holds one of the platform. */
    @Test
    void operatorAndOrganizationPermissionsDoNotOverlap() {
        for (String role : new String[] {"owner", "it_administrator", "read_only"}) {
            assertThat(Permissions.of(role)).doesNotContainAnyElementsOf(Permissions.PLATFORM_OPERATOR);
        }
    }

    @Test
    void anUnknownStoredRoleHasNoPermission() {
        assertThat(Permissions.of("platform_operator")).isEmpty();
        assertThat(Permissions.of("OWNER")).isEmpty();
        assertThat(Permissions.of("")).isEmpty();
        assertThatThrownBy(() -> Permissions.apiRole("admin")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void verificationCountsOnlyWithinFiveMinutes() {
        Instant now = Instant.parse("2026-12-25T10:00:00Z");
        StoredVerification check = new StoredVerification(Clock.fixed(now, ZoneOffset.UTC));
        assertThat(check.isRecent(principal(null))).isFalse();
        assertThat(check.isRecent(principal(now))).isTrue();
        assertThat(check.isRecent(principal(now.minus(Duration.ofMinutes(5)).plusMillis(1)))).isTrue();
        assertThat(check.isRecent(principal(now.minus(Duration.ofMinutes(5))))).isFalse();
        assertThat(check.isRecent(principal(now.minus(Duration.ofHours(1))))).isFalse();
        // A time in the future is never trusted.
        assertThat(check.isRecent(principal(now.plusSeconds(1)))).isFalse();
    }

    private static ConsolePrincipal principal(Instant verifiedAt) {
        return new ConsolePrincipal(null, UUID.randomUUID(), "Operator", UUID.randomUUID(),
                Permissions.PLATFORM_OPERATOR, Instant.parse("2026-12-25T10:30:00Z"), verifiedAt);
    }
}
