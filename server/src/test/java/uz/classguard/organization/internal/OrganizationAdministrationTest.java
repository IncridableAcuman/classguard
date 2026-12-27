package uz.classguard.organization.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;
import uz.classguard.platform.api.Work;

/**
 * FR-ORG-001 suspension, reactivation and list, without a database: the order of the steps, what is recorded, and what
 * is never touched. The SQL itself is checked against PostgreSQL by the database tests.
 */
class OrganizationAdministrationTest {

    private final Storage storage = mock(Storage.class);
    private final StorageSession session = mock(StorageSession.class);
    private final AuditLog audit = mock(AuditLog.class);
    private boolean storageStateActive;
    private final OrganizationAdministration administration = new OrganizationAdministration(storage, audit,
            Clock.fixed(Instant.parse("2026-12-25T10:00:00Z"), ZoneOffset.UTC), () -> storageStateActive);
    private final OperatorActor actor = new OperatorActor(UUID.randomUUID(), "Operator", "127.0.0.1", "req-1");
    private final UUID id = UUID.randomUUID();

    @BeforeEach
    @SuppressWarnings("unchecked")
    void storageRunsTheWork() {
        when(storage.inOrganization(any(), any(), any())).thenAnswer(i -> ((Work<Object>) i.getArgument(2))
                .run(session));
        when(storage.inPlatform(any(), any())).thenAnswer(i -> ((Work<Object>) i.getArgument(1)).run(session));
    }

    private static Row row(Map<String, Object> values) {
        return new Row(new HashMap<>(values));
    }

    private void organizationIs(String state) {
        when(session.queryOne(anyString(), any(OrganizationId.class)))
                .thenReturn(Optional.of(row(Map.of("sign_in_name", "alpha", "state", state))));
    }

    @Test
    void suspensionChangesTheStateAndRecordsInBothLogsInOneTransaction() {
        organizationIs("active");
        when(session.update(anyString(), any(), any())).thenReturn(1);

        OrganizationAdministration.StateChange result = administration.changeState(id, "suspended", "Contract ended",
                actor);

        assertThat(result).isEqualTo(new OrganizationAdministration.StateChange.Changed(id, "suspended"));
        verify(storage).inOrganization(eq(new OrganizationId(id)), eq(Access.READ_WRITE), any());
        InOrder order = inOrder(session, audit);
        order.verify(session).queryOne(org.mockito.ArgumentMatchers.contains("FOR UPDATE"), any(OrganizationId.class));
        order.verify(session).update(org.mockito.ArgumentMatchers.startsWith("UPDATE app.organization SET state"),
                eq("suspended"), eq(new OrganizationId(id)));
        ArgumentCaptor<AuditRecord> own = ArgumentCaptor.forClass(AuditRecord.class);
        order.verify(audit).recordInOrganization(eq(session), own.capture());
        order.verify(session).changeToPlatform();
        ArgumentCaptor<AuditRecord> platform = ArgumentCaptor.forClass(AuditRecord.class);
        order.verify(audit).recordInPlatform(eq(session), platform.capture());
        for (AuditRecord record : List.of(own.getValue(), platform.getValue())) {
            assertThat(record.action()).isEqualTo("organization.suspended");
            assertThat(record.targetId()).isEqualTo(id);
            assertThat(record.targetName()).isEqualTo("alpha");
            assertThat(record.actorId()).isEqualTo(actor.operatorId());
            assertThat(record.actorName()).isEqualTo("Operator");
            assertThat(record.requestId()).isEqualTo("req-1");
            assertThat(record.details()).containsEntry("reason", "Contract ended");
        }
    }

    @Test
    void reactivationIsRecordedAsReactivated() {
        organizationIs("suspended");
        when(session.update(anyString(), any(), any())).thenReturn(1);
        assertThat(administration.changeState(id, "active", "Paid", actor))
                .isEqualTo(new OrganizationAdministration.StateChange.Changed(id, "active"));
        ArgumentCaptor<AuditRecord> own = ArgumentCaptor.forClass(AuditRecord.class);
        verify(audit).recordInOrganization(eq(session), own.capture());
        assertThat(own.getValue().action()).isEqualTo("organization.reactivated");
    }

    @Test
    void theSameStateChangesNothingAndRecordsNothing() {
        organizationIs("suspended");
        assertThat(administration.changeState(id, "suspended", "again", actor))
                .isInstanceOf(OrganizationAdministration.StateChange.AlreadyInState.class);
        verify(session, never()).update(anyString(), any(), any());
        verifyNoInteractions(audit);
    }

    /** FR-ORG-004/2: an unknown identifier is "not found" and leaves no trace in any log of an organization. */
    @Test
    void anUnknownOrganizationIsNotFound() {
        when(session.queryOne(anyString(), any(OrganizationId.class))).thenReturn(Optional.empty());
        assertThat(administration.changeState(id, "suspended", "x", actor))
                .isInstanceOf(OrganizationAdministration.StateChange.NotFound.class);
        verify(session, never()).update(anyString(), any(), any());
        verifyNoInteractions(audit);
    }

    @Test
    void wrongValuesAreRefusedBeforeAnyStorage() {
        assertThatThrownBy(() -> administration.changeState(id, "deleted", "x", actor))
                .isInstanceOf(InvalidInput.class).extracting("field").isEqualTo("state");
        assertThatThrownBy(() -> administration.changeState(id, null, "x", actor))
                .isInstanceOf(InvalidInput.class).extracting("field").isEqualTo("state");
        assertThatThrownBy(() -> administration.changeState(id, "suspended", " ", actor))
                .isInstanceOf(InvalidInput.class).extracting("field").isEqualTo("reason");
        assertThatThrownBy(() -> administration.changeState(id, "suspended", "a\nb", actor))
                .isInstanceOf(InvalidInput.class).extracting("field").isEqualTo("reason");
        assertThatThrownBy(() -> administration.changeState(id, "suspended", "x".repeat(501), actor))
                .isInstanceOf(InvalidInput.class).extracting("field").isEqualTo("reason");
        verifyNoInteractions(storage, audit);
    }

    @Test
    void theListReadsOnePageMoreToKnowWhetherAnotherFollows() {
        List<Row> rows = new ArrayList<>();
        List<UUID> ids = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            UUID organization = UUID.randomUUID();
            ids.add(organization);
            rows.add(row(Map.of("organization_id", organization, "display_name", "Org " + i, "sign_in_name",
                    "org-" + i, "state", "active")));
        }
        when(session.query(anyString(), any(), any())).thenReturn(rows);
        when(session.queryOne(anyString())).thenReturn(Optional.of(row(Map.of("devices", 7L))));

        OrganizationAdministration.Page page = administration.list(null, 2);

        assertThat(page.items()).hasSize(2);
        // Each organization's devices are counted in its own context (row rules), retired ones left out.
        assertThat(page.items()).extracting(OrganizationAdministration.Listed::deviceCount).containsExactly(7L, 7L);
        verify(storage).inOrganization(eq(new OrganizationId(ids.get(0))), eq(Access.READ_ONLY), any());
        verify(session, org.mockito.Mockito.times(2)).queryOne(
                "SELECT count(*) AS devices FROM app.device WHERE state <> 'retired'");
        assertThat(page.nextCursor()).isEqualTo(ids.get(1));
        verify(storage).inPlatform(eq(Access.READ_ONLY), any());
        verify(session).query("SELECT * FROM lookup.organization_list(?, ?)", null, 3);
        verifyNoInteractions(audit);
    }

    @Test
    void theLastPageHasNoCursor() {
        when(session.query(anyString(), any(), any())).thenReturn(List.of(row(Map.of("organization_id",
                UUID.randomUUID(), "display_name", "A", "sign_in_name", "a-1", "state", "suspended"))));
        when(session.queryOne(anyString())).thenReturn(Optional.of(row(Map.of("devices", 0L))));
        UUID after = UUID.randomUUID();
        OrganizationAdministration.Page page = administration.list(after, null);
        assertThat(page.items()).hasSize(1);
        assertThat(page.items().get(0).state()).isEqualTo("suspended");
        assertThat(page.nextCursor()).isNull();
        verify(session).query("SELECT * FROM lookup.organization_list(?, ?)", after, 51);
    }

    @Test
    void pageSizesFollowSrs61() {
        assertThat(OrganizationAdministration.pageSize(null)).isEqualTo(50);
        assertThat(OrganizationAdministration.pageSize(1)).isEqualTo(1);
        assertThat(OrganizationAdministration.pageSize(200)).isEqualTo(200);
        assertThatThrownBy(() -> OrganizationAdministration.pageSize(0)).isInstanceOf(InvalidInput.class);
        assertThatThrownBy(() -> OrganizationAdministration.pageSize(201)).isInstanceOf(InvalidInput.class);
    }

    /** FR-AUD-004/12: in the storage state, suspension and reactivation get 503 and change nothing. */
    @Test
    void theStorageStateRefusesStateChanges() {
        storageStateActive = true;
        assertThatThrownBy(() -> administration.changeState(id, "suspended", "x", actor))
                .isInstanceOf(uz.classguard.platform.api.StorageException.StorageFull.class);
        verifyNoInteractions(storage, audit);
    }
}
