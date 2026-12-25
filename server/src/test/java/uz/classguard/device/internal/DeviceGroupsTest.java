package uz.classguard.device.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static uz.classguard.device.internal.DeviceTestSupport.NOW;

import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.device.api.GroupPolicies;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageException;
import uz.classguard.platform.api.StorageSession;

/** FR-DEV-007 without a database. The SQL, the unique name and the foreign keys were checked against PostgreSQL. */
class DeviceGroupsTest {

    private final Storage storage = mock(Storage.class);
    private final StorageSession session = mock(StorageSession.class);
    private final AuditLog audit = mock(AuditLog.class);
    private final GroupPolicies links = mock(GroupPolicies.class);
    private boolean storageStateActive;
    private final DeviceGroups groups = new DeviceGroups(storage, audit, () -> storageStateActive, links,
            Clock.fixed(NOW, ZoneOffset.UTC));
    private final ConsolePrincipal admin = DeviceTestSupport.principal(DeviceTestSupport.IT_ADMIN);
    private final UUID group = UUID.randomUUID();
    private final UUID active = UUID.randomUUID();
    private final UUID revoked = UUID.randomUUID();
    private final UUID member = UUID.randomUUID();

    @BeforeEach
    void storageRunsTheWork() {
        DeviceTestSupport.runs(storage, session);
    }

    private void lockedGroup(long revision) {
        when(session.queryOne(contains("FROM app.device_group WHERE id = ?"), eq(group))).thenReturn(Optional.of(
                DeviceTestSupport.row("name", "Lab", "revision", revision)));
    }

    @Test
    void createRecordsTheGroupAndRefusesAUsedNameRegardlessOfCase() {
        when(session.query(contains("lower(name) = lower(?)"), eq("Lab A"))).thenReturn(List.of());
        DeviceGroups.Result result = groups.create(admin, "Lab A", "r", null);
        assertThat(result).isInstanceOf(DeviceGroups.Result.Done.class);
        assertThat(((DeviceGroups.Result.Done) result).group().name()).isEqualTo("Lab A");
        verify(session).update(contains("INSERT INTO app.device_group"), eq(DeviceTestSupport.ORG), any(),
                eq("Lab A"), eq(NOW));
        verify(audit).recordInOrganization(eq(session), argThat(r -> r.action().equals("group.created")
                && r.targetKind().equals("group")));

        when(session.query(contains("lower(name) = lower(?)"), eq("LAB A"))).thenReturn(List.of(
                DeviceTestSupport.row("id", UUID.randomUUID())));
        assertThat(groups.create(admin, "LAB A", "r", null)).isInstanceOf(DeviceGroups.Result.NameUsed.class);
    }

    @Test
    void namesAreCheckedBeforeStorage() {
        for (String name : new String[] {"", " Lab", "Lab ", "a\tb", "x".repeat(101)}) {
            assertThatThrownBy(() -> groups.create(admin, name, "r", null)).as(name).isInstanceOf(InvalidInput.class);
        }
        verifyNoInteractions(storage);
    }

    @Test
    void renameNeedsTheRevisionAndAFreeName() {
        lockedGroup(3);
        assertThat(groups.rename(admin, group, "Lab B", 2L, "r", null))
                .isInstanceOf(DeviceGroups.Result.OldRevision.class);
        when(session.query(contains("lower(name) = lower(?)"), eq("Lab B"))).thenReturn(List.of(
                DeviceTestSupport.row("id", UUID.randomUUID())));
        assertThat(groups.rename(admin, group, "Lab B", 3L, "r", null)).isInstanceOf(DeviceGroups.Result.NameUsed.class);
        // Its own name in other capital letters is free for itself.
        when(session.query(contains("lower(name) = lower(?)"), eq("LAB"))).thenReturn(List.of(
                DeviceTestSupport.row("id", group)));
        when(session.queryOne(contains("count(*) AS n"), eq(group))).thenReturn(Optional.of(
                DeviceTestSupport.row("n", 2L)));
        DeviceGroups.Result renamed = groups.rename(admin, group, "LAB", 3L, "r", null);
        assertThat(((DeviceGroups.Result.Done) renamed).group()).isEqualTo(new DeviceGroups.Group(group, "LAB", 2,
                List.of(), 4));
        verify(audit).recordInOrganization(eq(session), argThat(r -> r.action().equals("group.changed")
                && r.details().get("name_before").equals("Lab")));
    }

    @Test
    void deleteRemovesMembersThenTheGroup() {
        lockedGroup(1);
        when(session.update(contains("DELETE FROM app.device_group_member"), eq(group))).thenReturn(4);
        when(session.update(contains("DELETE FROM app.device_group WHERE"), eq(group))).thenReturn(1);
        assertThat(groups.delete(admin, group, false, "r", null)).isInstanceOf(DeviceGroups.Result.Deleted.class);
        verify(audit).recordInOrganization(eq(session), argThat(r -> r.action().equals("group.deleted")
                && r.details().get("members_removed").equals("4")
                && r.details().get("policy_assignments_ended").equals("0")));
        verify(links, never()).endForDeletedGroup(any(), any(), any(), any(), any(), any());
    }

    /** FR-DEV-007 alternative flow, SRS §6.3 "409 confirmation missing": nothing changes without confirm. */
    @Test
    void aGroupWithAssignedPoliciesNeedsConfirmation() {
        lockedGroup(1);
        when(links.assigned(session, List.of(group))).thenReturn(java.util.Map.of(group, List.of("Exam", "Lab")));
        assertThat(groups.delete(admin, group, false, "r", null))
                .isEqualTo(new DeviceGroups.Result.ConfirmationMissing(List.of("Exam", "Lab")));
        verify(session).queryOne(contains("FOR UPDATE"), eq(group));
        verify(session, never()).update(anyString(), any(Object[].class));
        verify(links, never()).endForDeletedGroup(any(), any(), any(), any(), any(), any());
        verifyNoInteractions(audit);
    }

    /** With confirm, the assignments end (with their own records) before the memberships and the group. */
    @Test
    void confirmedDeleteEndsTheAssignmentsInTheSameTransactionFirst() {
        lockedGroup(1);
        when(links.assigned(session, List.of(group))).thenReturn(java.util.Map.of(group, List.of("Exam", "Lab")));
        when(links.endForDeletedGroup(session, group, "Lab", admin, "r", "10.0.0.9"))
                .thenReturn(List.of("Exam", "Lab"));
        when(session.update(contains("DELETE FROM app.device_group WHERE"), eq(group))).thenReturn(1);
        assertThat(groups.delete(admin, group, true, "r", "10.0.0.9")).isInstanceOf(DeviceGroups.Result.Deleted.class);
        org.mockito.InOrder order = org.mockito.Mockito.inOrder(session, links);
        order.verify(session).queryOne(contains("FOR UPDATE"), eq(group));
        order.verify(links).endForDeletedGroup(session, group, "Lab", admin, "r", "10.0.0.9");
        order.verify(session).update(contains("DELETE FROM app.device_group_member"), eq(group));
        order.verify(session).update(contains("DELETE FROM app.device_group WHERE"), eq(group));
        verify(audit).recordInOrganization(eq(session), argThat(r -> r.action().equals("group.deleted")
                && r.details().get("policy_assignments_ended").equals("2")));
    }

    @Test
    void theListNamesThePoliciesOfEachGroup() {
        UUID other = UUID.randomUUID();
        when(session.query(contains("FROM app.device_group g"), any(Object[].class))).thenReturn(List.of(
                DeviceTestSupport.row("id", group, "name", "Lab", "name_key", "lab", "revision", 1L, "device_count", 0L),
                DeviceTestSupport.row("id", other, "name", "Room", "name_key", "room", "revision", 2L,
                        "device_count", 0L)));
        when(links.assigned(session, List.of(group, other))).thenReturn(java.util.Map.of(group, List.of("Exam")));
        assertThat(groups.list(DeviceTestSupport.principal(DeviceTestSupport.IT_ADMIN), null, null).items())
                .containsExactly(new DeviceGroups.Group(group, "Lab", 0, List.of("Exam"), 1),
                        new DeviceGroups.Group(other, "Room", 0, List.of(), 2));
    }

    private void devices() {
        when(session.query(contains("FROM app.device WHERE id IN"), any(Object[].class))).thenAnswer(i -> {
            List<uz.classguard.platform.api.Row> rows = new java.util.ArrayList<>();
            Object[] args = i.getArguments();
            for (int k = 1; k < args.length; k++) {
                UUID id = (UUID) args[k];
                if (id.equals(active) || id.equals(member)) {
                    rows.add(DeviceTestSupport.row("id", id, "state", "active"));
                } else if (id.equals(revoked)) {
                    rows.add(DeviceTestSupport.row("id", id, "state", "revoked"));
                }
            }
            return rows;
        });
        when(session.query(contains("FROM app.device_group_member WHERE group_id = ?"), any(Object[].class)))
                .thenReturn(List.of(DeviceTestSupport.row("device_id", member)));
    }

    @Test
    void membersAddAndRemoveOnlyWhatChangesAndAreRecorded() {
        lockedGroup(1);
        devices();
        DeviceGroups.Result result = groups.members(admin, group, List.of(active, member), List.of(), false, "r",
                null);
        // member is already in the group: only one device changes.
        assertThat(result).isEqualTo(new DeviceGroups.Result.Members(List.of(), 1, true));
        verify(session).update(contains("INSERT INTO app.device_group_member"), eq(DeviceTestSupport.ORG), eq(group),
                eq(active), eq(NOW));
        verify(session, never()).update(contains("INSERT INTO app.device_group_member"), any(), any(), eq(member),
                any());
        verify(session).query(contains("FOR SHARE"), any(Object[].class));
        verify(audit).recordInOrganization(eq(session), argThat(r -> r.details().get("added").equals("1")
                && r.details().get("removed").equals("0")));
    }

    @Test
    void previewChangesNothingAndRecordsNothing() {
        when(session.queryOne(contains("SELECT name, revision FROM app.device_group WHERE id = ?"), eq(group)))
                .thenReturn(Optional.of(DeviceTestSupport.row("name", "Lab", "revision", 1L)));
        devices();
        storageStateActive = true;
        // AC-09.2: the preview names the policies of the group before saving.
        when(links.assigned(session, List.of(group))).thenReturn(java.util.Map.of(group, List.of("Lab policy")));
        assertThat(groups.members(admin, group, List.of(active), List.of(member), true, "r", null))
                .isEqualTo(new DeviceGroups.Result.Members(List.of("Lab policy"), 2, false));
        verify(session, never()).update(anyString(), any(Object[].class));
        verifyNoInteractions(audit);
    }

    /** FR-DEV-007/3 and the 409 of SRS §6.3. */
    @Test
    void foreignOrUnknownDevicesAre404AndEndedDevices409() {
        lockedGroup(1);
        devices();
        assertThat(groups.members(admin, group, List.of(UUID.randomUUID()), List.of(), false, "r", null))
                .isInstanceOf(DeviceGroups.Result.NotFound.class);
        assertThat(groups.members(admin, group, List.of(revoked), List.of(), false, "r", null))
                .isEqualTo(new DeviceGroups.Result.DeviceEnded(revoked));
        verify(session, never()).update(anyString(), any(Object[].class));
        verifyNoInteractions(audit);
    }

    @Test
    void memberListsAreChecked() {
        assertThatThrownBy(() -> groups.members(admin, group, List.of(active), List.of(active), false, "r", null))
                .isInstanceOf(InvalidInput.class).extracting("field").isEqualTo("remove");
        assertThatThrownBy(() -> groups.members(admin, group, List.of(), List.of(), false, "r", null))
                .isInstanceOf(InvalidInput.class);
        List<UUID> many = new java.util.ArrayList<>();
        for (int i = 0; i < 501; i++) {
            many.add(UUID.randomUUID());
        }
        assertThatThrownBy(() -> groups.members(admin, group, many, null, false, "r", null))
                .isInstanceOf(InvalidInput.class).extracting("field").isEqualTo("add");
        verifyNoInteractions(storage);
    }

    @Test
    void changesAreRefusedInTheStorageStateAndWithoutGroupManage() {
        storageStateActive = true;
        assertThatThrownBy(() -> groups.create(admin, "Lab", "r", null))
                .isInstanceOf(StorageException.StorageFull.class);
        assertThatThrownBy(() -> groups.delete(admin, group, false, "r", null))
                .isInstanceOf(StorageException.StorageFull.class);
        storageStateActive = false;
        ConsolePrincipal readOnly = DeviceTestSupport.principal(DeviceTestSupport.READ_ONLY);
        assertThatThrownBy(() -> groups.create(readOnly, "Lab", "r", null)).isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(storage, audit);
        when(session.query(contains("FROM app.device_group g"), any(Object[].class))).thenReturn(List.of());
        assertThat(groups.list(readOnly, null, null).items()).isEmpty();
    }
}
