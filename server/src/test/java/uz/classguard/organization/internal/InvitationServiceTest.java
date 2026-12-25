package uz.classguard.organization.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.StorageSession;

/** FR-ORG-002/2 rules of a link, without a database. */
class InvitationServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-25T10:00:00Z");
    private final InvitationService service = new InvitationService();

    @Test
    void aLinkIsUsableOnlyWhileOpenAndBeforeItsEnd() {
        assertThat(InvitationService.usable("open", NOW.plusSeconds(1), NOW)).isTrue();
        assertThat(InvitationService.usable("open", NOW, NOW)).as("at the end").isFalse();
        assertThat(InvitationService.usable("accepted", NOW.plusSeconds(60), NOW)).isFalse();
        assertThat(InvitationService.usable("cancelled", NOW.plusSeconds(60), NOW)).isFalse();
        assertThat(InvitationService.usable("expired", NOW.plusSeconds(60), NOW)).isFalse();
        assertThat(InvitationService.validityIs72Hours()).isTrue();
    }

    @Test
    void aMalformedTokenIsRefusedWithoutAnyQuery() {
        StorageSession platform = mock(StorageSession.class);
        when(platform.organization()).thenReturn(Optional.empty());
        assertThat(service.find(platform, null, NOW)).isEmpty();
        assertThat(service.find(platform, "short", NOW)).isEmpty();
        assertThat(service.find(platform, "x".repeat(42) + "'", NOW)).isEmpty();
        verify(platform, org.mockito.Mockito.atLeastOnce()).organization();
        verifyNoMoreInteractions(platform);
    }

    @Test
    void contextsAreChecked() {
        StorageSession organization = mock(StorageSession.class);
        when(organization.organization()).thenReturn(Optional.of(new OrganizationId(UUID.randomUUID())));
        assertThatThrownBy(() -> service.find(organization, "x".repeat(43), NOW))
                .isInstanceOf(IllegalStateException.class);
        StorageSession platform = mock(StorageSession.class);
        when(platform.organization()).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.claim(platform, UUID.randomUUID(), NOW))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> service.cancel(platform, UUID.randomUUID()))
                .isInstanceOf(IllegalStateException.class);
    }
}
