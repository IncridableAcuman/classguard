package uz.classguard.policy.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.internal.TestAuditLogs;
import uz.classguard.device.internal.DeviceGroupReach;
import uz.classguard.device.internal.DeviceRoomReach;
import uz.classguard.organization.api.CreationResult;
import uz.classguard.organization.api.NewOrganization;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.organization.internal.TestOrganizations;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.AccessScope;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Storage;
import uz.classguard.policy.internal.RuleLevels.Level;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/**
 * Website rule sets on the organization, branch, group and device levels against PostgreSQL as the application
 * account (map section 7, D-196 to D-199): inheritance, group priority, device exception over lessons, scope,
 * archive guard, group and branch deletion, compliance. Nothing is mocked.
 */
class RuleLevelsDatabaseTest {

    private static final Set<String> ADMIN = Set.of("policy.read", "policy.manage");
    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static AuditLog audit;
    private static SiteRules rules;
    private static Timetables timetables;
    private static RuleLevels levels;
    private static EffectiveRules effective;

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        audit = TestAuditLogs.real();
        rules = new SiteRules(storage, audit, () -> false, new DeviceRoomReach(), Clock.systemUTC());
        timetables = new Timetables(storage, audit, () -> false, new DeviceRoomReach(), Clock.systemUTC());
        levels = new RuleLevels(storage, audit, () -> false, new DeviceRoomReach(), new DeviceGroupReach(),
                Clock.systemUTC());
        effective = new EffectiveRules(storage, new DeviceRoomReach(), new DeviceGroupReach(),
                new uz.classguard.device.internal.DeviceAgentIdentity(storage), new EffectiveRulesDatabaseTest.TestKey(),
                Clock.systemUTC());
    }

    @AfterAll
    static void stop() {
        testStorage.close();
        database.close();
        material.close();
    }

    // ---------------------------------------------------------------- set-up helpers

    private static OrganizationId organization() {
        String name = "lv-" + UUID.randomUUID().toString().substring(0, 8);
        return ((CreationResult.Created) TestOrganizations.creation(storage, audit)
                .create(new NewOrganization("Org " + name, name, "owner@example.org", null),
                        new OperatorActor(UUID.randomUUID(), "Operator", null, "setup"))).organization();
    }

    private static ConsolePrincipal admin(OrganizationId org) {
        return new ConsolePrincipal(org, UUID.randomUUID(), "Admin", UUID.randomUUID(), ADMIN,
                Instant.now().plusSeconds(600), Instant.now());
    }

    private static ConsolePrincipal limited(OrganizationId org, Set<UUID> branches, Set<UUID> rooms) {
        return new ConsolePrincipal(org, UUID.randomUUID(), "Teacher", UUID.randomUUID(), ADMIN,
                Instant.now().plusSeconds(600), Instant.now(), AccessScope.limited(branches, rooms));
    }

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    private static UUID branch(OrganizationId org) {
        UUID id = UUID.randomUUID();
        sql("INSERT INTO app.branch (organization_id, id, name, created_at, revision) VALUES ('" + org.value() + "', '"
                + id + "', 'Branch " + id + "', now(), 1);");
        return id;
    }

    private static UUID room(OrganizationId org, UUID branch) {
        UUID id = UUID.randomUUID();
        sql("INSERT INTO app.room (organization_id, id, branch_id, name, created_at, revision) VALUES ('" + org.value()
                + "', '" + id + "', '" + branch + "', 'Room " + id + "', now(), 1);");
        return id;
    }

    private static UUID group(OrganizationId org) {
        UUID id = UUID.randomUUID();
        sql("INSERT INTO app.device_group (organization_id, id, name, created_at, revision) VALUES ('" + org.value()
                + "', '" + id + "', 'Group " + id + "', now(), 1);");
        return id;
    }

    private static UUID device(OrganizationId org, UUID room) {
        UUID id = UUID.randomUUID();
        sql("INSERT INTO app.device (organization_id, id, name, os, state, ownership, created_at, suspected_copy,"
                + " revision, activated_at) VALUES ('" + org.value() + "', '" + id + "', 'PC-" + id + "', 'windows',"
                + " 'active', 'corporate', now(), false, 1, now());"
                + (room == null ? "" : " INSERT INTO app.room_device (organization_id, device_id, room_id, added_at)"
                        + " VALUES ('" + org.value() + "', '" + id + "', '" + room + "', now());"));
        return id;
    }

    private static void member(OrganizationId org, UUID group, UUID device) {
        sql("INSERT INTO app.device_group_member (organization_id, group_id, device_id, added_at) VALUES ('"
                + org.value() + "', '" + group + "', '" + device + "', now());");
    }

    private static UUID published(OrganizationId org, String domain) {
        SiteRules.Details d = ((SiteRules.Result.Done) rules.create(admin(org), "Set " + UUID.randomUUID(), "block",
                "r", "192.0.2.1")).rules();
        d = ((SiteRules.Result.Done) rules.change(admin(org), d.id(), null, null, List.of(domain), null, d.revision(),
                "r", "192.0.2.1")).rules();
        rules.publish(admin(org), d.id(), d.revision(), "r", "192.0.2.1");
        return d.id();
    }

    private static RuleLevels.Result assign(OrganizationId org, Level level, UUID target, UUID set, Integer priority) {
        return levels.assign(admin(org), level, target, set, priority, "r", "192.0.2.1");
    }

    private static EffectiveRules.Preview preview(OrganizationId org, UUID device) {
        return effective.preview(admin(org), device).orElseThrow();
    }

    private static String winner(OrganizationId org, UUID device) {
        RuleLevels.Assignment w = preview(org, device).resolution().winner();
        return w == null ? null : w.level().key() + ":" + w.set().id();
    }

    private static long records(String action, UUID target) {
        return Long.parseLong(sql("SELECT count(*) FROM audit.organization_record WHERE action = '" + action
                + "' AND target_id = '" + target + "';"));
    }

    // ---------------------------------------------------------------- tests

    @Test
    void theNearestLevelWinsFromOrganizationDownToTheDevice() {
        OrganizationId org = organization();
        UUID branch = branch(org);
        UUID room = room(org, branch);
        UUID group = group(org);
        UUID device = device(org, room);
        UUID orgSet = published(org, "org.example");
        UUID branchSet = published(org, "branch.example");
        UUID roomSet = published(org, "room.example");
        UUID groupSet = published(org, "group.example");
        UUID deviceSet = published(org, "device.example");

        assertThat(winner(org, device)).isNull();
        assertThat(assign(org, Level.ORGANIZATION, null, orgSet, null)).isInstanceOf(RuleLevels.Result.Done.class);
        assertThat(winner(org, device)).isEqualTo("organization:" + orgSet);
        assign(org, Level.BRANCH, branch, branchSet, null);
        assertThat(winner(org, device)).isEqualTo("branch:" + branchSet);
        rules.assign(admin(org), roomSet, List.of(room), "r", "192.0.2.1");
        assertThat(winner(org, device)).isEqualTo("room:" + roomSet);
        member(org, group, device);
        assign(org, Level.GROUP, group, groupSet, 10);
        assertThat(winner(org, device)).isEqualTo("group:" + groupSet);
        assign(org, Level.DEVICE, device, deviceSet, null);
        EffectiveRules.Preview p = preview(org, device);
        assertThat(p.resolution().winner().level()).isEqualTo(Level.DEVICE);
        // Every level is explained, nearest first; only the device wins.
        assertThat(p.resolution().steps()).extracting(s -> s.assignment().level()).containsExactly(Level.DEVICE,
                Level.GROUP, Level.ROOM, Level.BRANCH, Level.ORGANIZATION);
        assertThat(p.resolution().steps()).extracting(RuleLevels.Step::wins).containsExactly(true, false, false,
                false, false);
        assertThat(p.resolution().steps().get(1).reason()).isEqualTo("overridden_by_device");
        assertThat(p.content().get("outsideLessons")).isEqualTo(deviceSet + "/1");
        assertThat(p.content().get("source").toString()).contains("level=device");

        // Ending levels one by one falls back to the next one.
        assertThat(assign(org, Level.DEVICE, device, null, null)).isInstanceOf(RuleLevels.Result.Removed.class);
        assertThat(winner(org, device)).isEqualTo("group:" + groupSet);
        assign(org, Level.GROUP, group, null, null);
        rules.assign(admin(org), roomSet, List.of(), "r", "192.0.2.1");
        assertThat(winner(org, device)).isEqualTo("branch:" + branchSet);
        // Repeating the same assignment changes nothing and writes nothing.
        long before = records("siterules.assignment_changed", branchSet);
        assertThat(assign(org, Level.BRANCH, branch, branchSet, null)).isInstanceOf(RuleLevels.Result.Unchanged.class);
        assertThat(records("siterules.assignment_changed", branchSet)).isEqualTo(before);
    }

    @Test
    void aDeviceOutsideAnyRoomFollowsTheOrganizationAndItsGroups() {
        OrganizationId org = organization();
        UUID device = device(org, null);
        UUID orgSet = published(org, "org.example");
        assign(org, Level.ORGANIZATION, null, orgSet, null);
        EffectiveRules.Preview p = preview(org, device);
        assertThat(p.content().get("room")).isNull();
        assertThat(p.content().get("outsideLessons")).isEqualTo(orgSet + "/1");
        assertThat(p.resolution().lessonsApply()).isFalse();
    }

    @Test
    void theGroupWithTheHighestPriorityWinsAndPrioritiesAreUnique() {
        OrganizationId org = organization();
        UUID device = device(org, null);
        UUID low = group(org);
        UUID high = group(org);
        UUID other = group(org);
        member(org, low, device);
        member(org, high, device);
        UUID lowSet = published(org, "low.example");
        UUID highSet = published(org, "high.example");
        assign(org, Level.GROUP, low, lowSet, 5);
        assign(org, Level.GROUP, high, highSet, 50);
        assertThat(winner(org, device)).isEqualTo("group:" + highSet);
        assertThat(preview(org, device).resolution().steps().get(1).reason()).isEqualTo("lower_priority");

        // A priority in use is refused and names the group that has it.
        RuleLevels.Result taken = assign(org, Level.GROUP, other, lowSet, 50);
        assertThat(taken).isInstanceOf(RuleLevels.Result.PriorityTaken.class);
        assertThat(((RuleLevels.Result.PriorityTaken) taken).group()).isEqualTo("Group " + high);
        // Changing only the priority flips the winner.
        assertThat(assign(org, Level.GROUP, low, lowSet, 60)).isInstanceOf(RuleLevels.Result.Done.class);
        assertThat(winner(org, device)).isEqualTo("group:" + lowSet);
        // A group needs a priority from 1 to 100; other levels take none.
        assertThatThrownBy(() -> assign(org, Level.GROUP, other, lowSet, null)).isInstanceOf(PolicyInvalid.class);
        assertThatThrownBy(() -> assign(org, Level.GROUP, other, lowSet, 101)).isInstanceOf(PolicyInvalid.class);
        assertThatThrownBy(() -> assign(org, Level.ORGANIZATION, null, lowSet, 3)).isInstanceOf(PolicyInvalid.class);
    }

    @Test
    void aDeviceExceptionWinsAlsoDuringLessons() {
        OrganizationId org = organization();
        UUID room = room(org, branch(org));
        UUID student = device(org, room);
        UUID teacher = device(org, room);
        UUID lesson = published(org, "lesson.example");
        UUID open = published(org, "teacher.example");
        timetables.replace(admin(org), room, List.of(new Timetables.NewLesson(1, "08:30", "09:15", lesson)), 0L, "r",
                "192.0.2.1");
        assign(org, Level.DEVICE, teacher, open, null);
        assertThat((List<?>) preview(org, student).content().get("lessons")).hasSize(1);
        EffectiveRules.Preview t = preview(org, teacher);
        assertThat((List<?>) t.content().get("lessons")).isEmpty();
        assertThat(t.resolution().lessonsApply()).isFalse();
        assertThat(t.content().get("outsideLessons")).isEqualTo(open + "/1");
    }

    @Test
    void onlyPublishedSetsAreAssignedAndAnAssignedSetCannotBeArchived() {
        OrganizationId org = organization();
        SiteRules.Details draft = ((SiteRules.Result.Done) rules.create(admin(org), "Draft only", "block", "r",
                "192.0.2.1")).rules();
        assertThat(assign(org, Level.ORGANIZATION, null, draft.id(), null))
                .isEqualTo(new RuleLevels.Result.StateConflict("not_published"));
        assertThat(assign(org, Level.ORGANIZATION, null, UUID.randomUUID(), null))
                .isInstanceOf(RuleLevels.Result.NotFound.class);
        UUID set = published(org, "a.example");
        assign(org, Level.ORGANIZATION, null, set, null);
        assertThat(rules.archive(admin(org), set, "r", "192.0.2.1"))
                .isEqualTo(new SiteRules.Result.StateConflict("assigned"));
        assign(org, Level.ORGANIZATION, null, null, null);
        assertThat(rules.archive(admin(org), set, "r", "192.0.2.1")).isInstanceOf(SiteRules.Result.Done.class);
        assertThat(assign(org, Level.ORGANIZATION, null, set, null))
                .isEqualTo(new RuleLevels.Result.StateConflict("archived"));
        // Started and ended, each recorded on the set.
        assertThat(records("siterules.assignment_changed", set)).isEqualTo(2);
    }

    @Test
    void replacingASetRecordsBothSetsAndUsagesNameTheLevels() {
        OrganizationId org = organization();
        UUID branch = branch(org);
        UUID first = published(org, "first.example");
        UUID second = published(org, "second.example");
        assign(org, Level.BRANCH, branch, first, null);
        assertThat(levels.usages(admin(org), first)).extracting(RuleLevels.Assignment::level)
                .containsExactly(Level.BRANCH);
        assign(org, Level.BRANCH, branch, second, null);
        assertThat(levels.usages(admin(org), first)).isEmpty();
        assertThat(records("siterules.assignment_changed", first)).isEqualTo(2);
        assertThat(sql("SELECT details->>'moved_to' FROM audit.organization_record WHERE target_id = '" + first
                + "' AND details->>'moved_to' IS NOT NULL;")).contains("Set ");
    }

    @Test
    void aLimitedUserReachesOnlyItsBranchesAndDevicesInItsRooms() {
        OrganizationId org = organization();
        UUID mine = branch(org);
        UUID theirs = branch(org);
        UUID myRoom = room(org, mine);
        UUID inMyRoom = device(org, myRoom);
        UUID nowhere = device(org, null);
        UUID set = published(org, "x.example");
        ConsolePrincipal teacher = limited(org, Set.of(mine), Set.of(myRoom));
        assertThat(levels.assign(teacher, Level.BRANCH, mine, set, null, "r", "192.0.2.1"))
                .isInstanceOf(RuleLevels.Result.Done.class);
        assertThat(levels.assign(teacher, Level.BRANCH, theirs, set, null, "r", "192.0.2.1"))
                .isInstanceOf(RuleLevels.Result.NotFound.class);
        assertThat(levels.assign(teacher, Level.DEVICE, inMyRoom, set, null, "r", "192.0.2.1"))
                .isInstanceOf(RuleLevels.Result.Done.class);
        assertThat(levels.assign(teacher, Level.DEVICE, nowhere, set, null, "r", "192.0.2.1"))
                .isInstanceOf(RuleLevels.Result.NotFound.class);
        assertThatThrownBy(() -> levels.assign(teacher, Level.ORGANIZATION, null, set, null, "r", "192.0.2.1"))
                .isInstanceOf(IllegalStateException.class);
        RuleLevels.Levels seen = levels.list(teacher);
        assertThat(seen.branches()).extracting(RuleLevels.Assignment::target).containsExactly(mine);
        assertThat(seen.devices()).extracting(RuleLevels.Assignment::target).containsExactly(inMyRoom);
        assertThat(seen.groups()).isEmpty();
        // Another organization sees none of it.
        OrganizationId other = organization();
        assertThat(levels.list(admin(other)).branches()).isEmpty();
        assertThat(levels.assign(admin(other), Level.BRANCH, mine, null, null, "r", "192.0.2.1"))
                .isInstanceOf(RuleLevels.Result.NotFound.class);
    }

    @Test
    void deletingAGroupOrABranchEndsItsAssignmentWithARecord() {
        OrganizationId org = organization();
        UUID group = group(org);
        UUID branch = branch(org);
        UUID set = published(org, "g.example");
        assign(org, Level.GROUP, group, set, 7);
        assign(org, Level.BRANCH, branch, set, null);
        PolicyGroupLinks links = new PolicyGroupLinks(audit);
        ConsolePrincipal actor = admin(org);
        java.util.Map<UUID, List<String>> assigned = storage.inOrganization(org,
                uz.classguard.platform.api.Access.READ_ONLY, s -> links.assigned(s, List.of(group)));
        assertThat(assigned).containsKey(group);
        List<String> ended = storage.inOrganization(org, uz.classguard.platform.api.Access.READ_WRITE,
                s -> links.endForDeletedGroup(s, group, "Group", actor, "r", "192.0.2.1"));
        assertThat(ended).hasSize(1);
        storage.inOrganization(org, uz.classguard.platform.api.Access.READ_WRITE,
                s -> rules.endForDeletedBranch(s, branch, "Branch", actor, "r", "192.0.2.1"));
        assertThat(levels.usages(admin(org), set)).isEmpty();
        assertThat(sql("SELECT count(*) FROM audit.organization_record WHERE target_id = '" + set
                + "' AND details->>'change' = 'ended';")).isEqualTo("2");
    }

    @Test
    void complianceCountsEveryReceivingComputerWithTheLevelItFollows() {
        OrganizationId org = organization();
        UUID branch = branch(org);
        UUID room = room(org, branch);
        UUID current = device(org, room);
        UUID waiting = device(org, room);
        UUID outside = device(org, null);
        UUID retired = device(org, null);
        sql("UPDATE app.device SET state = 'retired', retirement_requested_at = now(), retired_at = now(),"
                + " removal_confirmed = true WHERE id = '"
                + retired + "';");
        UUID set = published(org, "c.example");
        assign(org, Level.BRANCH, branch, set, null);
        String checksum = preview(org, current).checksum();
        sql("UPDATE app.device SET applied_rules_checksum = '" + checksum + "', applied_rules_at = now() WHERE id = '"
                + current + "'; UPDATE app.device SET applied_rules_checksum = repeat('0', 64), applied_rules_at = now()"
                + " WHERE id = '" + outside + "';");

        EffectiveRules.Compliance c = effective.compliance(admin(org), null, null);
        assertThat(c.devices()).extracting(EffectiveRules.ComplianceDevice::device)
                .containsExactlyInAnyOrder(current, waiting, outside);
        assertThat(c.devices()).filteredOn(d -> d.device().equals(current)).first()
                .satisfies(d -> {
                    assertThat(d.rules()).isEqualTo(EffectiveRules.RulesState.CURRENT);
                    assertThat(d.source().level()).isEqualTo(Level.BRANCH);
                });
        assertThat(c.devices()).filteredOn(d -> d.device().equals(waiting)).extracting(
                EffectiveRules.ComplianceDevice::rules).containsExactly(EffectiveRules.RulesState.WAITING);
        assertThat(c.devices()).filteredOn(d -> d.device().equals(outside)).extracting(
                EffectiveRules.ComplianceDevice::rules).containsExactly(EffectiveRules.RulesState.OUTDATED);
        assertThat(effective.compliance(admin(org), null, room).devices()).hasSize(2);
        assertThat(effective.compliance(admin(org), branch, null).devices()).hasSize(2);
        assertThat(effective.compliance(limited(org, Set.of(), Set.of(room)), null, null).devices()).hasSize(2);
    }

    /** A published policy with the given settings (null: not managed), assigned to the group. */
    private static UUID policy(OrganizationId org, String name, Boolean firewall, Integer lock, UUID group,
            boolean archived) {
        UUID id = UUID.randomUUID();
        sql("INSERT INTO app.policy (organization_id, id, name, draft_changed_at, draft_changed_by_name, created_at,"
                + " revision) VALUES ('" + org.value() + "', '" + id + "', '" + name + "', now(), 'X', now(), 1);"
                + " INSERT INTO app.policy_version (organization_id, policy_id, version, published_at, published_by,"
                + " published_by_name, firewall, screen_lock_minutes) VALUES ('" + org.value() + "', '" + id
                + "', 1, now(), gen_random_uuid(), 'X', " + firewall + ", " + lock + ");"
                + " INSERT INTO app.policy_version (organization_id, policy_id, version, published_at, published_by,"
                + " published_by_name, firewall, screen_lock_minutes) VALUES ('" + org.value() + "', '" + id
                + "', 2, now(), gen_random_uuid(), 'X', " + firewall + ", " + lock + ");"
                + " UPDATE app.policy SET current_version = 2" + (archived ? ", archived_at = now()" : "")
                + " WHERE id = '" + id + "';"
                + " INSERT INTO app.policy_assignment (organization_id, policy_id, group_id, assigned_at) VALUES ('"
                + org.value() + "', '" + id + "', '" + group + "', now());");
        return id;
    }

    /** D-240, AC-12.5, D-152: the stricter value wins, every policy giving it is named, sorted, with its version. */
    @Test
    void effectiveSettingsTakeTheStricterValueAndNameEverySource() {
        OrganizationId a = organization();
        UUID g1 = group(a);
        UUID g2 = group(a);
        UUID pc = device(a, null);
        UUID other = device(a, null);
        member(a, g1, pc);
        member(a, g2, pc);
        policy(a, "Zeta " + pc, true, 15, g1, false);
        UUID alpha = policy(a, "Alpha " + pc, true, 5, g2, false);
        UUID beta = policy(a, "Beta " + pc, null, 5, g1, false);
        policy(a, "Old " + pc, null, 1, g2, true);
        Map<String, EffectiveSettings.Setting> settings = storage.inOrganization(a, Access.READ_ONLY,
                s -> EffectiveSettings.of(s, pc));
        assertThat(settings.get(EffectiveSettings.FIREWALL).value()).isEqualTo(true);
        assertThat(settings.get(EffectiveSettings.FIREWALL).sources()).extracting(EffectiveSettings.Source::name)
                .containsExactly("Alpha " + pc, "Zeta " + pc);
        assertThat(settings.get(EffectiveSettings.SCREEN_LOCK)).isEqualTo(new EffectiveSettings.Setting(5, List.of(
                new EffectiveSettings.Source(alpha, "Alpha " + pc, 2), new EffectiveSettings.Source(beta, "Beta " + pc,
                        2))));
        Map<String, EffectiveSettings.Setting> none = storage.inOrganization(a, Access.READ_ONLY,
                s -> EffectiveSettings.of(s, other));
        assertThat(none).isEmpty();
    }

    /** FR-POL-004, D-240: per eligible device and managed setting the latest result; none yet is pending. */
    @Test
    void policyResultsListEligibleDevicesWithTheirLatestResult() {
        OrganizationId a = organization();
        UUID group = group(a);
        UUID first = device(a, null);
        UUID second = device(a, null);
        member(a, group, first);
        member(a, group, second);
        UUID policy = policy(a, "Lab " + first, true, null, group, false);
        sql("UPDATE app.device SET name = 'A-1' WHERE id = '" + first + "'; UPDATE app.device SET name = 'B-2'"
                + " WHERE id = '" + second + "';"
                + " INSERT INTO app.device_setting_result (organization_id, device_id, setting, result, reason,"
                + " rules_checksum, policy_id, policy_version, reported_at, received_at) VALUES ('" + a.value()
                + "', '" + first + "', 'firewall', 'failed', 'failed: remote access would be blocked', '"
                + "a".repeat(64) + "', '" + policy + "', 2, now(), now());");
        ConsolePrincipal reader = new ConsolePrincipal(a, UUID.randomUUID(), "Admin", UUID.randomUUID(),
                Set.of("policy.read"), Instant.now().plusSeconds(600), Instant.now());
        PolicyResults results = new PolicyResults(storage);
        PolicyResults.Page page = results.list(reader, policy, null, null).orElseThrow();
        assertThat(page.currentVersion()).isEqualTo(2);
        assertThat(page.items()).extracting(PolicyResults.Item::deviceName, PolicyResults.Item::setting,
                PolicyResults.Item::result, PolicyResults.Item::version).containsExactly(
                        org.assertj.core.groups.Tuple.tuple("A-1", "firewall", "failed", 2),
                        org.assertj.core.groups.Tuple.tuple("B-2", "firewall", "pending", null));
        assertThat(results.list(reader, policy, "pending", null).orElseThrow().items())
                .extracting(PolicyResults.Item::deviceId).containsExactly(second);
        assertThatThrownBy(() -> results.list(reader, policy, "nope", null)).isInstanceOf(PolicyInvalid.class);
        assertThat(results.list(reader, UUID.randomUUID(), null, null)).isEmpty();
    }
}
