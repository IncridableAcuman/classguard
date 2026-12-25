package uz.classguard.device.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static uz.classguard.device.internal.DeviceTestSupport.NOW;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageException;
import uz.classguard.platform.api.StorageSession;

/**
 * FR-DEV-004, FR-DEV-005/1, /3 and FR-DEV-006 without a database: allowed transitions only, credentials end with the
 * revocation, repeated retirement records nothing, storage state, revision. The SQL was checked against PostgreSQL;
 * the Docker database tests are deferred.
 */
class DeviceLifecycleTest {

    private final Storage storage = mock(Storage.class);
    private final StorageSession session = mock(StorageSession.class);
    private final AuditLog audit = mock(AuditLog.class);
    private boolean storageStateActive;
    private final DeviceLifecycle lifecycle = new DeviceLifecycle(storage, audit, () -> storageStateActive,
            Clock.fixed(NOW, ZoneOffset.UTC));
    private final ConsolePrincipal admin = DeviceTestSupport.principal(DeviceTestSupport.IT_ADMIN);
    private final UUID device = UUID.randomUUID();

    @BeforeEach
    void storageRunsTheWork() {
        DeviceTestSupport.runs(storage, session);
    }

    private void locked(String state, Instant retirementRequested, long revision) {
        when(session.queryOne(contains("FROM app.device WHERE id = ? FOR UPDATE"), eq(device))).thenReturn(
                Optional.of(DeviceTestSupport.row("name", "PC-1", "state", state, "ownership", "corporate",
                        "retirement_requested_at", retirementRequested, "revision", revision)));
        when(session.update(contains("UPDATE app.device SET"), any(Object[].class))).thenReturn(1);
    }

    @Test
    void revokingEndsEveryCredentialAndIsRecordedWithItsHistoryEntry() {
        for (String state : new String[] {"pending", "active"}) {
            org.mockito.Mockito.reset(session, audit);
            DeviceTestSupport.runs(storage, session);
            locked(state, null, 4);
            when(session.update(contains("UPDATE app.device_credential"), any(Object[].class))).thenReturn(2);

            assertThat(lifecycle.revoke(admin, device, "Lost laptop", "req-1", "10.0.0.1"))
                    .isEqualTo(new DeviceLifecycle.Change.Done("revoked", null, 5));

            verify(session).update(contains("SET state = 'revoked', revoked_at = ?, revision = ?"), eq(NOW), eq(5L),
                    eq(device));
            verify(session).update(contains("end_reason = 'revoked' WHERE device_id = ? AND ended_at IS NULL"),
                    eq(NOW), eq(device));
            verify(session).update(contains("INSERT INTO app.device_event"), eq(DeviceTestSupport.ORG), any(),
                    eq(device), eq(NOW), eq("revoked"), eq("Revoked: Lost laptop"));
            ArgumentCaptor<AuditRecord> record = ArgumentCaptor.forClass(AuditRecord.class);
            verify(audit).recordInOrganization(eq(session), record.capture());
            assertThat(record.getValue().action()).isEqualTo("device.revoked");
            assertThat(record.getValue().targetId()).isEqualTo(device);
            assertThat(record.getValue().actorId()).isEqualTo(admin.actor());
            assertThat(record.getValue().details()).containsEntry("state_before", state)
                    .containsEntry("credentials_ended", "2").containsEntry("reason", "Lost laptop");
        }
    }

    /** FR-DEV-004 alternative flow and FR-DEV-004/2: revoked or retired is 409 and nothing changes. */
    @Test
    void anEndedDeviceCannotBeRevokedAgainOrBecomeActive() {
        for (String state : new String[] {"revoked", "retired"}) {
            locked(state, null, 3);
            assertThat(lifecycle.revoke(admin, device, "x", "r", null))
                    .isEqualTo(new DeviceLifecycle.Change.StateConflict(state));
        }
        verify(session, never()).update(anyString(), any(Object[].class));
        verifyNoInteractions(audit);
    }

    /** FR-DEV-004/4: revoking works in the storage state; retiring is refused there. */
    @Test
    void revokingWorksInTheStorageStateRetiringDoesNot() {
        storageStateActive = true;
        locked("active", null, 1);
        assertThat(lifecycle.revoke(admin, device, "x", "r", null)).isInstanceOf(DeviceLifecycle.Change.Done.class);
        assertThatThrownBy(() -> lifecycle.retire(admin, device, "x", "r", null))
                .isInstanceOf(StorageException.StorageFull.class);
        assertThatThrownBy(() -> lifecycle.changeOwnership(admin, device, "corporate", 1L, "r", null))
                .isInstanceOf(StorageException.StorageFull.class);
    }

    @Test
    void retiringAnActiveDeviceRequestsItOnceAndARepeatRecordsNothing() {
        locked("active", null, 2);
        assertThat(lifecycle.retire(admin, device, "End of lease", "r", null))
                .isEqualTo(new DeviceLifecycle.Change.Done("active", NOW, 3));
        verify(session).update(contains("SET retirement_requested_at = ?, revision = ?"), eq(NOW), eq(3L),
                eq(device));
        verify(audit).recordInOrganization(eq(session), org.mockito.ArgumentMatchers.argThat(
                r -> r.action().equals("device.retirement_requested")));

        org.mockito.Mockito.reset(session, audit);
        DeviceTestSupport.runs(storage, session);
        Instant earlier = NOW.minusSeconds(3600);
        locked("active", earlier, 3);
        assertThat(lifecycle.retire(admin, device, "again", "r", null))
                .isEqualTo(new DeviceLifecycle.Change.Done("active", earlier, 3));
        verify(session, never()).update(anyString(), any(Object[].class));
        verifyNoInteractions(audit);
    }

    /** FR-DEV-005 alternative flow and criterion 3: revoked becomes retired at once, removal not confirmed. */
    @Test
    void aRevokedDeviceIsRetiredWithoutContactAndUnconfirmed() {
        locked("revoked", null, 5);
        assertThat(lifecycle.retire(admin, device, "Gone", "r", null))
                .isEqualTo(new DeviceLifecycle.Change.Done("retired", null, 6));
        verify(session).update(contains("SET state = 'retired', retired_at = ?, removal_confirmed = false"), eq(NOW),
                eq(6L), eq(device));
        ArgumentCaptor<AuditRecord> record = ArgumentCaptor.forClass(AuditRecord.class);
        verify(audit).recordInOrganization(eq(session), record.capture());
        assertThat(record.getValue().action()).isEqualTo("device.retired");
        assertThat(record.getValue().details()).containsEntry("removal_confirmed", "false");
    }

    /** FR-DEV-005/1: pending and retired devices cannot be retired. */
    @Test
    void pendingAndRetiredDevicesCannotBeRetired() {
        for (String state : new String[] {"pending", "retired"}) {
            locked(state, null, 1);
            assertThat(lifecycle.retire(admin, device, "x", "r", null))
                    .isEqualTo(new DeviceLifecycle.Change.StateConflict(state));
        }
        verify(session, never()).update(anyString(), any(Object[].class));
    }

    /** FR-DEV-006/1: only corporate; the revision protects against an older view. */
    @Test
    void ownershipTypeIsOnlyCorporateWithTheRevision() {
        for (String value : new String[] {"byod", "shared", "kiosk", "CORPORATE", ""}) {
            assertThatThrownBy(() -> lifecycle.changeOwnership(admin, device, value, 1L, "r", null))
                    .isInstanceOf(InvalidInput.class).extracting("field").isEqualTo("ownership");
        }
        assertThatThrownBy(() -> lifecycle.changeOwnership(admin, device, "corporate", null, "r", null))
                .isInstanceOf(InvalidInput.class).extracting("field").isEqualTo("revision");
        verifyNoInteractions(storage);
        locked("active", null, 7);
        assertThat(lifecycle.changeOwnership(admin, device, "corporate", 6L, "r", null))
                .isInstanceOf(DeviceLifecycle.Change.OldRevision.class);
        assertThat(lifecycle.changeOwnership(admin, device, "corporate", 7L, "r", null))
                .isEqualTo(new DeviceLifecycle.Change.Done("active", null, 7));
        verify(session, never()).update(anyString(), any(Object[].class));
        verifyNoInteractions(audit);
    }

    @Test
    void unknownOrForeignDeviceIsNotFoundAndReasonIsRequired() {
        when(session.queryOne(contains("FOR UPDATE"), eq(device))).thenReturn(Optional.empty());
        assertThat(lifecycle.revoke(admin, device, "x", "r", null)).isInstanceOf(DeviceLifecycle.Change.NotFound.class);
        assertThat(lifecycle.retire(admin, device, "x", "r", null)).isInstanceOf(DeviceLifecycle.Change.NotFound.class);
        assertThatThrownBy(() -> lifecycle.revoke(admin, device, " ", "r", null)).isInstanceOf(InvalidInput.class);
        assertThatThrownBy(() -> lifecycle.revoke(admin, device, "x".repeat(501), "r", null))
                .isInstanceOf(InvalidInput.class);
    }

    @Test
    void aReadOnlyOperatorCannotChangeADevice() {
        ConsolePrincipal readOnly = DeviceTestSupport.principal(DeviceTestSupport.READ_ONLY);
        assertThatThrownBy(() -> lifecycle.revoke(readOnly, device, "x", "r", null))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> lifecycle.retire(readOnly, device, "x", "r", null))
                .isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(storage, audit);
    }
}
