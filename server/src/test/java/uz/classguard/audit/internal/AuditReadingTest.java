package uz.classguard.audit.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;
import uz.classguard.platform.api.Work;

/** FR-AUD-003 without a database: the reading record once per hour and before content, filters, order, limits. */
class AuditReadingTest {

    private static final Instant NOW = Instant.parse("2026-12-25T10:42:17Z");
    private final Storage storage = mock(Storage.class);
    private final StorageSession session = mock(StorageSession.class);
    private final AuditLog audit = mock(AuditLog.class);
    private final AuditReading reading = new AuditReading(storage, audit, Clock.fixed(NOW, ZoneOffset.UTC));
    private final OrganizationId organization = new OrganizationId(UUID.randomUUID());
    private final ConsolePrincipal owner = new ConsolePrincipal(organization, UUID.randomUUID(), "Owner",
            UUID.randomUUID(), Set.of("audit.read", "user.manage"), NOW.plusSeconds(600), null);
    private final AuditReading.Filter all = new AuditReading.Filter(null, null, null, null, null, null, null);

    @BeforeEach
    @SuppressWarnings("unchecked")
    void storageRunsTheWork() {
        when(storage.inOrganization(any(), any(), any())).thenAnswer(i -> ((Work<Object>) i.getArgument(2))
                .run(session));
    }

    private static Row record(long position) {
        Map<String, Object> v = new HashMap<>();
        v.put("id", UUID.randomUUID());
        v.put("position", position);
        v.put("stored_at", NOW.minusSeconds(position));
        v.put("actor_kind", "user");
        v.put("actor_id", UUID.randomUUID());
        v.put("actor_name", "A");
        v.put("action", "user.changed");
        v.put("target_kind", "user");
        v.put("target_id", UUID.randomUUID());
        v.put("target_name", "t@x.org");
        v.put("result", "success");
        v.put("network_address", null);
        v.put("chain_value", "0".repeat(64));
        return new Row(v);
    }

    private void alreadyReadThisHour(boolean first, boolean afterLock) {
        when(session.query(contains("action = ? AND actor_kind"), any(), any(), any(), any()))
                .thenReturn(first ? List.of(record(9)) : List.of())
                .thenReturn(afterLock ? List.of(record(9)) : List.of());
    }

    @Test
    void theFirstReadOfTheHourIsRecordedBeforeTheContentIsRead() {
        alreadyReadThisHour(false, false);
        when(session.queryOne(contains("FOR UPDATE"), any())).thenReturn(Optional.empty());
        when(session.query(contains("ORDER BY position DESC"), any(Object[].class))).thenReturn(List.of(record(3)));

        reading.read(owner, all, "req-1", "10.0.0.2");

        InOrder order = inOrder(session, audit);
        order.verify(session).queryOne(contains("organization_chain WHERE organization_id = ? FOR UPDATE"),
                eq(organization));
        ArgumentCaptor<AuditRecord> record = ArgumentCaptor.forClass(AuditRecord.class);
        order.verify(audit).recordInOrganization(eq(session), record.capture());
        order.verify(session).query(contains("ORDER BY position DESC"), any(Object[].class));
        assertThat(record.getValue().action()).isEqualTo("audit.read");
        assertThat(record.getValue().actorId()).isEqualTo(owner.actor());
        assertThat(record.getValue().details()).containsEntry("hour_start", "2026-12-25T10:00:00Z")
                .containsEntry("hour_end", "2026-12-25T11:00:00Z").containsEntry("kind", "list");
        // Checked once without and once under the chain lock.
        verify(session, org.mockito.Mockito.times(2)).query(contains("action = ? AND actor_kind"), eq(Instant.parse("2026-12-25T10:00:00Z")),
                eq(Instant.parse("2026-12-25T11:00:00Z")), eq("audit.read"), eq(owner.actor()));
    }

    @Test
    void furtherReadsOfTheSameHourAreNotRecorded() {
        alreadyReadThisHour(true, true);
        when(session.query(contains("ORDER BY position DESC"), any(Object[].class))).thenReturn(List.of());
        assertThat(reading.read(owner, all, "r", null).items()).isEmpty();
        verify(session, never()).queryOne(contains("FOR UPDATE"), any());
        verifyNoInteractions(audit);
    }

    /** Two parallel first reads: the second one finds the record of the first after waiting for the chain lock. */
    @Test
    void aParallelFirstReadFindsTheRecordAfterTheLock() {
        alreadyReadThisHour(false, true);
        when(session.queryOne(contains("FOR UPDATE"), any())).thenReturn(Optional.empty());
        when(session.query(contains("ORDER BY position DESC"), any(Object[].class))).thenReturn(List.of());
        reading.read(owner, all, "r", null);
        verify(session).queryOne(contains("FOR UPDATE"), any());
        verifyNoInteractions(audit);
    }

    @Test
    void newestFirstWithACursorForTheNextPage() {
        alreadyReadThisHour(true, true);
        when(session.query(contains("ORDER BY position DESC"), any(Object[].class)))
                .thenReturn(List.of(record(30), record(29), record(28)));
        AuditReading.Page page = reading.read(owner,
                new AuditReading.Filter(null, null, null, null, null, null, 2), "r", null);
        assertThat(page.items()).extracting(AuditReading.Entry::position).containsExactly(30L, 29L);
        assertThat(page.nextCursor()).isEqualTo(29L);
    }

    @Test
    void everyFilterBecomesAPlaceholderInOrder() {
        UUID actor = UUID.randomUUID();
        UUID target = UUID.randomUUID();
        Instant from = Instant.parse("2026-12-01T00:00:00Z");
        Instant to = Instant.parse("2026-12-02T00:00:00Z");
        AuditReading.Filter f = new AuditReading.Filter(from, to, actor, "user.disabled", target, 100L, 10);
        String sql = AuditReading.query(f);
        assertThat(sql).contains("stored_at >= ?", "stored_at < ?", "actor_id = ?", "action = ?", "target_id = ?",
                "position < ?").endsWith("ORDER BY position DESC LIMIT ?").doesNotContain("user.disabled");
        assertThat(AuditReading.parameters(f, 11)).containsExactly(from, to, actor, "user.disabled", target, 100L,
                11);
        assertThat(AuditReading.query(all)).doesNotContain("?  ").contains("WHERE true ORDER BY");
        assertThat(AuditReading.parameters(all, 51)).containsExactly(51);
    }

    @Test
    void wrongFiltersAreRefusedBeforeStorage() {
        Instant t = Instant.parse("2026-12-01T00:00:00Z");
        assertThatThrownBy(() -> reading.read(owner, new AuditReading.Filter(t, t, null, null, null, null, null),
                "r", null)).isInstanceOf(AuditReading.InvalidFilter.class).extracting("field").isEqualTo("to");
        assertThatThrownBy(() -> reading.read(owner, new AuditReading.Filter(null, null, null, "x' OR 1=1", null,
                null, null), "r", null)).extracting("field").isEqualTo("action");
        assertThatThrownBy(() -> reading.read(owner, new AuditReading.Filter(null, null, null, null, null, 0L,
                null), "r", null)).extracting("field").isEqualTo("cursor");
        assertThatThrownBy(() -> reading.read(owner, new AuditReading.Filter(null, null, null, null, null, null,
                201), "r", null)).extracting("field").isEqualTo("limit");
        verifyNoInteractions(storage, audit);
    }

    /** Criterion 2 at the service as well: without audit.read, or as an operator, nothing is read. */
    @Test
    void onlyUsersWithAuditReadOfAnOrganization() {
        ConsolePrincipal readOnly = new ConsolePrincipal(organization, UUID.randomUUID(), "R", UUID.randomUUID(),
                Set.of("device.read", "policy.read"), NOW, null);
        ConsolePrincipal operator = new ConsolePrincipal(null, UUID.randomUUID(), "Op", UUID.randomUUID(),
                Set.of("org.manage", "service.view", "release.manage"), NOW, null);
        assertThatThrownBy(() -> reading.read(readOnly, all, "r", null)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> reading.read(operator, all, "r", null)).isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(storage);
        verify(storage, never()).inPlatform(any(), any());
    }
}
