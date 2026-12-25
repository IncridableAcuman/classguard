package uz.classguard.policy.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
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
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.device.api.GroupReach;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageException;
import uz.classguard.platform.api.StorageSession;
import uz.classguard.platform.api.Work;

/**
 * FR-POL-001 and FR-POL-002 without a database. The SQL, the unchangeable versions, the unique name and the foreign
 * group refusal were checked against PostgreSQL; the Docker database tests are deferred.
 */
class PoliciesTest {

    private static final Instant NOW = Instant.parse("2026-12-25T10:00:00Z");
    private static final OrganizationId ORG = new OrganizationId(UUID.fromString("11111111-1111-1111-1111-111111111111"));
    private static final Set<String> ADMIN = Set.of("policy.read", "policy.manage", "device.read");
    private static final Set<String> READ_ONLY = Set.of("policy.read", "device.read");

    private final Storage storage = mock(Storage.class);
    private final StorageSession session = mock(StorageSession.class);
    private final AuditLog audit = mock(AuditLog.class);
    private final GroupReach groups = mock(GroupReach.class);
    private boolean storageStateActive;
    private final Policies policies = new Policies(storage, audit, () -> storageStateActive, groups,
            Clock.fixed(NOW, ZoneOffset.UTC));
    private final ConsolePrincipal admin = principal(ADMIN);
    private final UUID policy = UUID.randomUUID();
    private final UUID roomA = UUID.randomUUID();
    private final UUID roomB = UUID.randomUUID();
    private final List<Row> versions = new ArrayList<>();
    private final List<Row> assignments = new ArrayList<>();
    private Access lastAccess;

    private static ConsolePrincipal principal(Set<String> permissions) {
        return new ConsolePrincipal(ORG, UUID.randomUUID(), "Aziza Admin", UUID.randomUUID(), permissions,
                NOW.plusSeconds(600), NOW);
    }

    private static Row row(Object... pairs) {
        Map<String, Object> values = new HashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            values.put((String) pairs[i], pairs[i + 1]);
        }
        return new Row(values);
    }

    @SuppressWarnings("unchecked")
    @BeforeEach
    void storageRunsTheWork() {
        doAnswer(i -> {
            lastAccess = i.getArgument(1);
            return ((Work<Object>) i.getArgument(2)).run(session);
        }).when(storage).inOrganization(any(), any(), any());
        when(session.query(contains("FROM app.policy_version"), any(Object[].class))).thenAnswer(i -> versions);
        when(session.query(contains("FROM app.policy_assignment"), any(Object[].class))).thenAnswer(i -> assignments);
        when(session.query(contains("lower(name) = lower(?)"), any(Object[].class))).thenReturn(List.of());
        doAnswer(i -> names(i.getArgument(1))).when(groups).names(any(), any());
        doAnswer(i -> names(i.getArgument(1))).when(groups).lockExisting(any(), any());
    }

    private Map<UUID, String> names(java.util.Collection<UUID> ids) {
        Map<UUID, String> found = new java.util.LinkedHashMap<>();
        for (UUID id : ids) {
            if (id.equals(roomA)) {
                found.put(id, "Room A");
            } else if (id.equals(roomB)) {
                found.put(id, "Room B");
            }
        }
        return found;
    }

    private void stored(Boolean firewall, Integer lock, Integer currentVersion, long revision, Instant archived) {
        when(session.queryOne(contains("FROM app.policy WHERE id = ?"), eq(policy))).thenReturn(Optional.of(row(
                "id", policy, "name", "Lab policy", "draft_firewall", firewall, "draft_screen_lock_minutes", lock,
                "draft_changed_at", NOW, "draft_changed_by_name", "Aziza Admin", "current_version", currentVersion,
                "created_at", NOW.minusSeconds(3600), "archived_at", archived, "revision", revision)));
    }

    private void version(int number, Boolean firewall, Integer lock) {
        versions.add(row("version", number, "firewall", firewall, "screen_lock_minutes", lock, "published_at",
                NOW.minusSeconds(100L * (10 - number)), "published_by", UUID.randomUUID(), "published_by_name",
                "Olim Owner", "restored_from", null));
    }

    private AuditRecord recorded() {
        ArgumentCaptor<AuditRecord> record = ArgumentCaptor.forClass(AuditRecord.class);
        verify(audit).recordInOrganization(eq(session), record.capture());
        return record.getValue();
    }

    @Test
    void createStoresTheDraftAndRecordsDraftCreated() {
        stored(null, 10, null, 1, null);
        Policies.Result result = policies.create(admin, "Lab policy", Map.of("screenLockMinutes", 10), "r", "10.0.0.1");
        assertThat(result).isInstanceOf(Policies.Result.Done.class);
        verify(session).update(contains("INSERT INTO app.policy"), eq(ORG), any(UUID.class), eq("Lab policy"),
                eq(null), eq(10), eq(NOW), eq("Aziza Admin"), eq(NOW));
        AuditRecord record = recorded();
        assertThat(record.action()).isEqualTo("policy.draft_created");
        assertThat(record.targetKind()).isEqualTo("policy");
        assertThat(record.details()).containsEntry("settings", "screenLockMinutes=10");
    }

    @Test
    void aUsedNameIs409AndInvalidNamesOrSettingsAre422BeforeStorage() {
        when(session.query(contains("lower(name) = lower(?)"), eq("LAB POLICY"))).thenReturn(List.of(
                row("id", UUID.randomUUID())));
        assertThat(policies.create(admin, "LAB POLICY", Map.of(), "r", null))
                .isInstanceOf(Policies.Result.NameUsed.class);
        org.mockito.Mockito.reset(storage);
        for (String name : new String[] {"", " Lab", "a\nb", "x".repeat(101)}) {
            assertThatThrownBy(() -> policies.create(admin, name, Map.of(), "r", null)).as(name)
                    .isInstanceOf(PolicyInvalid.class).extracting("field").isEqualTo("name");
        }
        assertThatThrownBy(() -> policies.create(admin, "Lab", Map.of("screenLockMinutes", 61), "r", null))
                .isInstanceOf(PolicyInvalid.class).extracting("field").isEqualTo("settings.screenLockMinutes");
        verifyNoInteractions(storage);
    }

    /** FR-POL-001 alternative flow: two people edit the same draft, the second gets 409. */
    @Test
    void theSecondEditorWithAnOldRevisionGets409() {
        stored(true, 10, null, 4, null);
        assertThat(policies.change(admin, policy, null, Map.of("screenLockMinutes", 5), 3L, "r", null))
                .isInstanceOf(Policies.Result.OldRevision.class);
        verify(session, never()).update(anyString(), any(Object[].class));
        verifyNoInteractions(audit);
    }

    @Test
    void changingTheDraftLocksBumpsTheRevisionAndRecords() {
        stored(true, 10, null, 4, null);
        assertThat(policies.change(admin, policy, null, Map.of("firewall", true, "screenLockMinutes", 5), 4L, "r",
                null)).isInstanceOf(Policies.Result.Done.class);
        verify(session).queryOne(contains("FOR UPDATE"), eq(policy));
        verify(session).update(contains("UPDATE app.policy SET name = ?"), eq("Lab policy"), eq(true), eq(5), eq(NOW),
                eq("Aziza Admin"), eq(5L), eq(policy));
        assertThat(recorded().details()).containsEntry("settings_before", "firewall=on screenLockMinutes=10")
                .containsEntry("settings_after", "firewall=on screenLockMinutes=5");
    }

    @Test
    void publishingCreatesTheNextUnchangeableVersion() {
        stored(true, 5, 1, 6, null);
        version(1, true, 10);
        assertThat(policies.publish(admin, policy, 6L, null, "r", null))
                .isEqualTo(new Policies.Result.Published(2, 7));
        verify(session).update(contains("INSERT INTO app.policy_version"), eq(ORG), eq(policy), eq(2), eq(true),
                eq(5), eq(NOW), eq(admin.actor()), eq("Aziza Admin"), eq(null));
        verify(session, never()).update(contains("UPDATE app.policy_version"), any(Object[].class));
        AuditRecord record = recorded();
        assertThat(record.action()).isEqualTo("policy.version_published");
        assertThat(record.details()).containsEntry("version", "2").containsEntry("settings_before",
                "firewall=on screenLockMinutes=10");
    }

    /** FR-POL-001/3: restoring version 1 creates a new version with the earlier content. */
    @Test
    void restoringCreatesANewVersionWithTheEarlierContent() {
        stored(true, 5, 3, 9, null);
        version(1, true, 10);
        version(2, null, 20);
        version(3, true, 5);
        assertThat(policies.publish(admin, policy, null, 1, "r", null)).isEqualTo(new Policies.Result.Published(4, 10));
        verify(session).update(contains("INSERT INTO app.policy_version"), eq(ORG), eq(policy), eq(4), eq(true),
                eq(10), eq(NOW), eq(admin.actor()), eq("Aziza Admin"), eq(1));
        verify(session).update(contains("UPDATE app.policy SET current_version = ?"), eq(4), eq(true), eq(10),
                eq(10L), eq(policy));
        assertThat(recorded().action()).isEqualTo("policy.version_restored");
        assertThatThrownBy(() -> policies.publish(admin, policy, null, 9, "r", null))
                .isInstanceOf(PolicyInvalid.class).extracting("field").isEqualTo("restoreVersion");
    }

    @Test
    void anEmptyDraftIs422AndAnUnchangedOneIs409() {
        stored(null, null, null, 1, null);
        assertThatThrownBy(() -> policies.publish(admin, policy, 1L, null, "r", null))
                .isInstanceOf(PolicyInvalid.class).extracting("field").isEqualTo("settings");
        org.mockito.Mockito.reset(session);
        storageRunsTheWork();
        stored(true, 10, 1, 2, null);
        version(1, true, 10);
        assertThat(policies.publish(admin, policy, 2L, null, "r", null))
                .isEqualTo(new Policies.Result.StateConflict("unchanged"));
        verifyNoInteractions(audit);
    }

    @Test
    void detailsListVersionsNewestFirstWithAuthorAndWhatChanged() {
        stored(true, 10, 2, 3, null);
        version(1, null, 10);
        version(2, true, 10);
        assignments.add(row("policy_id", policy, "group_id", roomA));
        Policies.Details d = policies.details(principal(READ_ONLY), policy).orElseThrow();
        assertThat(d.versions()).extracting(Policies.Version::version).containsExactly(2, 1);
        assertThat(d.versions().get(0).publishedByName()).isEqualTo("Olim Owner");
        assertThat(d.versions().get(0).changes()).containsExactly(new Settings.Change("firewall", null, true));
        assertThat(d.draftPublished()).isTrue();
        assertThat(d.groups()).containsExactly(new Policies.GroupRef(roomA, "Room A"));
        assertThat(lastAccess).isEqualTo(Access.READ_ONLY);
    }

    @Test
    void anUnknownOrForeignPolicyIsNotFound() {
        when(session.queryOne(contains("FROM app.policy WHERE id = ?"), any())).thenReturn(Optional.empty());
        assertThat(policies.details(admin, policy)).isEmpty();
        assertThat(policies.change(admin, policy, "X", null, 1L, "r", null)).isInstanceOf(Policies.Result.NotFound.class);
        assertThat(policies.publish(admin, policy, 1L, null, "r", null)).isInstanceOf(Policies.Result.NotFound.class);
        assertThat(policies.assign(admin, policy, List.of(roomA), true, "r", null))
                .isInstanceOf(Policies.Result.NotFound.class);
        assertThat(policies.archive(admin, policy, "r", null)).isInstanceOf(Policies.Result.NotFound.class);
        verifyNoInteractions(audit);
    }

    /** FR-POL-002 precondition: a published version is needed (409). */
    @Test
    void assignmentNeedsAPublishedVersion() {
        stored(true, 10, null, 1, null);
        assertThat(policies.assign(admin, policy, List.of(roomA), false, "r", null))
                .isEqualTo(new Policies.Result.StateConflict("no_published_version"));
    }

    /** FR-POL-002/1: the number of devices per system first, nothing changed or recorded. */
    @Test
    void previewCountsDevicesPerSystemAndChangesNothing() {
        stored(true, 10, 1, 2, null);
        version(1, true, 10);
        storageStateActive = true;
        when(groups.reachBySystem(any(), eq(Set.of(roomA, roomB)))).thenReturn(Map.of("linux", 3L, "windows", 1L));
        Policies.Result result = policies.assign(admin, policy, List.of(roomA, roomB), true, "r", null);
        assertThat(result).isEqualTo(new Policies.Result.Assignment(Map.of("linux", 3L, "windows", 1L), 4,
                List.of(new Policies.GroupRef(roomA, "Room A"), new Policies.GroupRef(roomB, "Room B")), false));
        assertThat(lastAccess).isEqualTo(Access.READ_ONLY);
        verify(groups, never()).lockExisting(any(), any());
        verify(session, never()).update(anyString(), any(Object[].class));
        verifyNoInteractions(audit);
    }

    @Test
    void assignmentReplacesTheGroupsWithLockedGroupsAndOneRecord() {
        stored(true, 10, 1, 2, null);
        version(1, true, 10);
        assignments.add(row("policy_id", policy, "group_id", roomA));
        when(groups.reachBySystem(any(), any())).thenReturn(Map.of());
        when(session.update(anyString(), any(Object[].class))).thenReturn(1);
        Policies.Result result = policies.assign(admin, policy, List.of(roomB), false, "r", null);
        assertThat(result).isEqualTo(new Policies.Result.Assignment(Map.of(), 0,
                List.of(new Policies.GroupRef(roomB, "Room B")), true));
        verify(groups).lockExisting(any(), eq(Set.of(roomB)));
        verify(session).update(contains("DELETE FROM app.policy_assignment"), eq(policy), eq(roomA));
        verify(session).update(contains("INSERT INTO app.policy_assignment"), eq(ORG), eq(policy), eq(roomB), eq(NOW));
        assertThat(recorded().details()).containsEntry("groups_added", "1").containsEntry("groups_removed", "1")
                .containsEntry("devices", "0");
    }

    /** Tenant isolation: a group of another organization is invisible in the transaction, so the answer is 404. */
    @Test
    void aForeignOrUnknownGroupIsNotFoundAndNothingChanges() {
        stored(true, 10, 1, 2, null);
        version(1, true, 10);
        assertThat(policies.assign(admin, policy, List.of(roomA, UUID.randomUUID()), false, "r", null))
                .isInstanceOf(Policies.Result.NotFound.class);
        verify(session, never()).update(anyString(), any(Object[].class));
        verifyNoInteractions(audit);
    }

    @Test
    void groupListsAreChecked() {
        List<UUID> many = new ArrayList<>();
        for (int i = 0; i < 101; i++) {
            many.add(UUID.randomUUID());
        }
        for (List<UUID> bad : List.of(many, List.of(roomA, roomA))) {
            assertThatThrownBy(() -> policies.assign(admin, policy, bad, true, "r", null))
                    .isInstanceOf(PolicyInvalid.class).extracting("field").isEqualTo("groupIds");
        }
        assertThatThrownBy(() -> policies.assign(admin, policy, null, true, "r", null))
                .isInstanceOf(PolicyInvalid.class);
        verifyNoInteractions(storage);
    }

    @Test
    void archivingNeedsNoAssignmentsAndArchivedPoliciesCannotChange() {
        stored(true, 10, 1, 2, null);
        version(1, true, 10);
        assignments.add(row("policy_id", policy, "group_id", roomA));
        assertThat(policies.archive(admin, policy, "r", null))
                .isEqualTo(new Policies.Result.StateConflict("still_assigned"));
        assignments.clear();
        assertThat(policies.archive(admin, policy, "r", null)).isInstanceOf(Policies.Result.Archived.class);
        verify(session).update(contains("SET archived_at = ?"), eq(NOW), eq(3L), eq(policy));
        assertThat(recorded().action()).isEqualTo("policy.archived");

        org.mockito.Mockito.reset(session, audit);
        storageRunsTheWork();
        stored(true, 10, 1, 3, NOW);
        for (Policies.Result r : List.of(policies.change(admin, policy, "New", null, 3L, "r", null),
                policies.publish(admin, policy, 3L, null, "r", null),
                policies.assign(admin, policy, List.of(roomA), false, "r", null),
                policies.archive(admin, policy, "r", null))) {
            assertThat(r).isEqualTo(new Policies.Result.StateConflict("archived"));
        }
        verifyNoInteractions(audit);
    }

    @Test
    void changesAreRefusedInTheStorageStateAndWithoutPolicyManage() {
        storageStateActive = true;
        assertThatThrownBy(() -> policies.create(admin, "Lab", Map.of(), "r", null))
                .isInstanceOf(StorageException.StorageFull.class);
        assertThatThrownBy(() -> policies.publish(admin, policy, 1L, null, "r", null))
                .isInstanceOf(StorageException.StorageFull.class);
        assertThatThrownBy(() -> policies.assign(admin, policy, List.of(roomA), false, "r", null))
                .isInstanceOf(StorageException.StorageFull.class);
        storageStateActive = false;
        ConsolePrincipal reader = principal(READ_ONLY);
        assertThatThrownBy(() -> policies.create(reader, "Lab", Map.of(), "r", null))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> policies.assign(reader, policy, List.of(roomA), true, "r", null))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> policies.list(principal(Set.of("device.read")), null, null))
                .isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(storage, audit);
    }

    @Test
    void listShowsCurrentVersionAndGroupsWithACursorThatSurvivesTheSeparator() {
        UUID other = UUID.randomUUID();
        when(session.query(contains("FROM app.policy WHERE archived_at IS NULL"), any(Object[].class))).thenReturn(
                List.of(row("id", policy, "name", "A|1", "name_key", "a|1", "current_version", 2),
                        row("id", other, "name", "B", "name_key", "b", "current_version", null)));
        assignments.add(row("policy_id", policy, "group_id", roomA));
        Policies.Page<Policies.Listed> page = policies.list(principal(READ_ONLY), null, 1);
        assertThat(page.items()).containsExactly(new Policies.Listed(policy, "A|1", 2,
                List.of(new Policies.GroupRef(roomA, "Room A"))));
        assertThat(Policies.cursor(page.nextCursor())).containsExactly("a|1", policy.toString());
        assertThatThrownBy(() -> Policies.cursor("%%")).isInstanceOf(PolicyInvalid.class);
        assertThatThrownBy(() -> policies.list(principal(READ_ONLY), null, 201)).isInstanceOf(PolicyInvalid.class);
    }
}
