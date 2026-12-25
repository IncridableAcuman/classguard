package uz.classguard.policy.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.StorageSession;

/** The policy side of the group routes (FR-DEV-007): names per group and the confirmed end of assignments. */
class PolicyGroupLinksTest {

    private final StorageSession session = mock(StorageSession.class);
    private final AuditLog audit = mock(AuditLog.class);
    private final PolicyGroupLinks links = new PolicyGroupLinks(audit);
    private final UUID roomA = UUID.randomUUID();
    private final UUID roomB = UUID.randomUUID();
    private final ConsolePrincipal admin = new ConsolePrincipal(new OrganizationId(UUID.randomUUID()),
            UUID.randomUUID(), "Aziza Admin", UUID.randomUUID(), Set.of("group.manage"),
            Instant.parse("2026-12-25T12:00:00Z"), null);

    private static Row row(Object... pairs) {
        Map<String, Object> values = new HashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            values.put((String) pairs[i], pairs[i + 1]);
        }
        return new Row(values);
    }

    @Test
    void namesArePerGroupInTheOrderOfTheQuery() {
        when(session.query(contains("WHERE a.group_id IN (?, ?) ORDER BY lower(p.name)"), any(Object[].class)))
                .thenReturn(List.of(row("group_id", roomA, "name", "Exam"), row("group_id", roomB, "name", "Exam"),
                        row("group_id", roomA, "name", "Lab")));
        assertThat(links.assigned(session, List.of(roomA, roomB)))
                .isEqualTo(Map.of(roomA, List.of("Exam", "Lab"), roomB, List.of("Exam")));
        assertThat(links.assigned(mock(StorageSession.class), List.of())).isEmpty();
    }

    @Test
    void aConfirmedGroupDeleteEndsEachAssignmentWithItsOwnRecord() {
        UUID exam = UUID.randomUUID();
        UUID lab = UUID.randomUUID();
        when(session.query(contains("DELETE FROM app.policy_assignment a USING app.policy p"), eq(roomA)))
                .thenReturn(List.of(row("id", lab, "name", "Lab"), row("id", exam, "name", "exam")));
        assertThat(links.endForDeletedGroup(session, roomA, "Room A", admin, "req-1", "10.0.0.9"))
                .containsExactly("exam", "Lab");
        ArgumentCaptor<AuditRecord> records = ArgumentCaptor.forClass(AuditRecord.class);
        verify(audit, times(2)).recordInOrganization(eq(session), records.capture());
        AuditRecord first = records.getAllValues().get(0);
        assertThat(first.action()).isEqualTo("policy.assignment_changed");
        assertThat(first.targetKind()).isEqualTo("policy");
        assertThat(first.targetId()).isEqualTo(exam);
        assertThat(first.actorName()).isEqualTo("Aziza Admin");
        assertThat(first.details()).containsEntry("reason", "group_deleted").containsEntry("group", "Room A")
                .containsEntry("groups_removed", "1").containsEntry("groups_added", "0");
    }

    @Test
    void nothingAssignedNothingRecorded() {
        when(session.query(contains("DELETE FROM app.policy_assignment"), eq(roomA))).thenReturn(List.of());
        assertThat(links.endForDeletedGroup(session, roomA, "Room A", admin, "r", null)).isEmpty();
        verifyNoInteractions(audit);
    }
}
