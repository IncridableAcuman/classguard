package uz.classguard.enrollment.internal.retention;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageException;
import uz.classguard.platform.api.StorageSession;
import uz.classguard.platform.api.Work;

/**
 * SRS §7.1 EnrollmentToken ("30 days after end") and FR-ORG-005 without a database: the cut-off, the order of the
 * work, the audit records and the failure behavior. The SQL itself (end per state, the exact cut-off, row rules,
 * rights, races with a cancel) was checked on native PostgreSQL 18.1 and by a run of the retention program; the
 * Testcontainers tests in {@code RetentionProgramTest} are deferred.
 */
class EnrollmentTokenRetentionTest {

    private static final Instant NOW = Instant.parse("2026-12-26T03:00:00.123456789Z");
    private static final Instant CUTOFF = Instant.parse("2026-11-26T03:00:00.123456Z");

    private final Storage storage = mock(Storage.class);
    private final StorageSession session = mock(StorageSession.class);
    private final AuditLog audit = mock(AuditLog.class);
    private final EnrollmentTokenRetention retention = new EnrollmentTokenRetention(storage, audit,
            Clock.fixed(NOW, ZoneOffset.UTC));
    private final List<String> contexts = new ArrayList<>();
    private final Map<UUID, Deque<Integer>> deletions = new HashMap<>();
    private final List<List<UUID>> pages = new ArrayList<>();
    private OrganizationId current;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void wire() {
        when(storage.inPlatform(any(), any())).thenAnswer(call -> {
            contexts.add("platform " + call.getArgument(0));
            current = null;
            return ((Work<Object>) call.getArgument(1)).run(session);
        });
        when(storage.inOrganization(any(), any(), any())).thenAnswer(call -> {
            current = call.getArgument(0);
            contexts.add("organization " + current.value() + " " + call.getArgument(1));
            return ((Work<Object>) call.getArgument(2)).run(session);
        });
        when(session.query(eq(EnrollmentTokenRetention.ORGANIZATIONS), any(), any())).thenAnswer(call -> {
            List<UUID> page = pages.isEmpty() ? List.of() : pages.remove(0);
            return page.stream().map(id -> new Row(Map.of("organization_id", id))).toList();
        });
        when(session.update(eq(EnrollmentTokenRetention.DELETE), any(), any(), any(), any())).thenAnswer(call -> {
            Deque<Integer> queue = deletions.get(current.value());
            return queue == null || queue.isEmpty() ? 0 : queue.poll();
        });
    }

    private static UUID org(int n) {
        return UUID.fromString(String.format("00000000-0000-0000-0000-%012d", n));
    }

    private void deletes(UUID organization, Integer... batches) {
        deletions.put(organization, new ArrayDeque<>(List.of(batches)));
    }

    @Test
    void keepIsThirtyDaysAndTheEndCoversEveryState() {
        assertThat(EnrollmentTokenRetention.KEEP).isEqualTo(Duration.ofDays(30));
        assertThat(EnrollmentTokenRetention.END)
                .isEqualTo("least(expires_at, coalesce(cancelled_at, used_at, expires_at))");
        // Strictly older than the cut-off; only in the organization of the context; in bounded batches.
        assertThat(EnrollmentTokenRetention.DELETE).contains(EnrollmentTokenRetention.END + " < ?")
                .startsWith("DELETE FROM app.enrollment_token WHERE organization_id = ? AND id IN (")
                .contains("WHERE organization_id = ? AND").endsWith("LIMIT ?)")
                .doesNotContain("token_hash").doesNotContain("label");
    }

    @Test
    void deletesPerOrganizationInItsOwnContextWithTheCutoffAndRecordsEachDeletion() {
        pages.add(List.of(org(1), org(2), org(3)));
        deletes(org(1), 2);
        deletes(org(3), 1);

        EnrollmentTokenRetention.Outcome outcome = retention.run();

        assertThat(outcome).isEqualTo(new EnrollmentTokenRetention.Outcome(3, 3, 2));
        for (int n = 1; n <= 3; n++) {
            OrganizationId o = new OrganizationId(org(n));
            verify(session).update(EnrollmentTokenRetention.DELETE, o, o, CUTOFF, EnrollmentTokenRetention.BATCH);
        }
        assertThat(contexts).containsExactly("platform READ_ONLY",
                "organization " + org(1) + " READ_WRITE", "organization " + org(2) + " READ_WRITE",
                "organization " + org(3) + " READ_WRITE", "platform READ_WRITE");
        ArgumentCaptor<AuditRecord> records = ArgumentCaptor.forClass(AuditRecord.class);
        verify(audit, org.mockito.Mockito.times(2)).recordInOrganization(eq(session), records.capture());
        assertThat(records.getAllValues()).allSatisfy(r -> {
            assertThat(r.action()).isEqualTo("retention.enrollment_tokens_deleted");
            assertThat(r.actorKind()).isEqualTo(ActorKind.SYSTEM);
            assertThat(r.details()).containsEntry("before", CUTOFF.toString());
        });
        assertThat(records.getAllValues()).extracting(r -> r.details().get("deleted")).containsExactly("2", "1");
        ArgumentCaptor<AuditRecord> summary = ArgumentCaptor.forClass(AuditRecord.class);
        verify(audit).recordInPlatform(eq(session), summary.capture());
        assertThat(summary.getValue().details()).containsEntry("deleted", "3").containsEntry("organizations", "3")
                .containsEntry("organizations_with_deletions", "2").containsEntry("before", CUTOFF.toString());
    }

    @Test
    void anOrganizationWithNothingToDeleteGetsNoRecord() {
        pages.add(List.of(org(1)));

        assertThat(retention.run()).isEqualTo(new EnrollmentTokenRetention.Outcome(0, 1, 0));

        verify(audit, never()).recordInOrganization(any(), any());
        verify(audit).recordInPlatform(eq(session), any());
    }

    @Test
    void aSecondRunFindsNothingAndOnlyRecordsItself() {
        pages.add(List.of(org(1)));
        deletes(org(1), 4);
        retention.run();
        pages.add(List.of(org(1)));

        assertThat(retention.run()).isEqualTo(new EnrollmentTokenRetention.Outcome(0, 1, 0));

        verify(audit, org.mockito.Mockito.times(1)).recordInOrganization(any(), any());
        verify(audit, org.mockito.Mockito.times(2)).recordInPlatform(any(), any());
    }

    @Test
    void fullBatchesRepeatUntilABatchIsNotFull() {
        int full = EnrollmentTokenRetention.BATCH;
        pages.add(List.of(org(1)));
        deletes(org(1), full, full, 7);

        assertThat(retention.run().deleted()).isEqualTo(2L * full + 7);

        verify(audit, org.mockito.Mockito.times(3)).recordInOrganization(any(), any());
    }

    @Test
    void organizationsArePagedByTheirIdentity() {
        List<UUID> first = new ArrayList<>();
        for (int n = 1; n <= EnrollmentTokenRetention.ORGANIZATION_PAGE; n++) {
            first.add(org(n));
        }
        pages.add(first);
        pages.add(List.of(org(EnrollmentTokenRetention.ORGANIZATION_PAGE + 1)));

        assertThat(retention.run().organizations()).isEqualTo(EnrollmentTokenRetention.ORGANIZATION_PAGE + 1);

        verify(session).query(EnrollmentTokenRetention.ORGANIZATIONS, null, EnrollmentTokenRetention.ORGANIZATION_PAGE);
        verify(session).query(EnrollmentTokenRetention.ORGANIZATIONS, org(EnrollmentTokenRetention.ORGANIZATION_PAGE),
                EnrollmentTokenRetention.ORGANIZATION_PAGE);
    }

    /** No stored record, no deletion: the failure leaves the transaction and the run fails visibly. */
    @Test
    void aFailedAuditRecordFailsTheRun() {
        pages.add(List.of(org(1), org(2)));
        deletes(org(1), 3);
        deletes(org(2), 3);
        when(audit.recordInOrganization(any(), any())).thenThrow(new StorageException.NotPermitted("42501"));

        assertThatThrownBy(retention::run).isInstanceOf(StorageException.class);

        verify(audit, never()).recordInPlatform(any(), any());
        assertThat(contexts).doesNotContain("organization " + org(2) + " READ_WRITE");
    }

    @Test
    void aFailedSummaryFailsTheRun() {
        pages.add(List.of());
        when(audit.recordInPlatform(any(), any())).thenThrow(new StorageException.StorageFull("53100"));

        assertThatThrownBy(retention::run).isInstanceOf(StorageException.class);
    }

    @Test
    void neverReadsOrRecordsATokenValueOrHash() {
        pages.add(List.of(org(1)));
        deletes(org(1), 1);
        retention.run();

        verify(session, never()).query(org.mockito.ArgumentMatchers.contains("token_hash"), any());
        ArgumentCaptor<AuditRecord> records = ArgumentCaptor.forClass(AuditRecord.class);
        verify(audit).recordInOrganization(any(), records.capture());
        assertThat(records.getValue().details().keySet()).containsExactlyInAnyOrder("deleted", "before");
        assertThat(records.getValue().targetId()).isNull();
        verify(session, never()).update(anyString());
    }
}
