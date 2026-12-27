package uz.classguard.policy.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.internal.TestAuditLogs;
import uz.classguard.device.api.AgentIdentity;
import uz.classguard.device.internal.DeviceGroupReach;
import uz.classguard.device.internal.DeviceRoomReach;
import uz.classguard.organization.api.CreationResult;
import uz.classguard.organization.api.NewOrganization;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.organization.internal.TestOrganizations;
import uz.classguard.platform.api.AccessScope;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/**
 * Smart Bell against PostgreSQL as the application account (D-275): the setting with its revision and audit record,
 * the bell computers, and the ring times in the signed rules of a bell computer only.
 */
class SmartBellDatabaseTest {

    private static final Set<String> ADMIN = Set.of("policy.read", "policy.manage");
    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static AuditLog audit;
    private static SiteRules rules;
    private static EffectiveRules effective;
    private static ClaimedIdentity identity;
    private static SmartBell bell;

    /** Claims the device given in {@link #claim}; the state comes from the database like the real identity. */
    static final class ClaimedIdentity implements AgentIdentity {
        volatile Claim claim;

        @Override
        public Optional<Claim> claim(Object connectionCertificates) {
            return Optional.ofNullable(claim);
        }

        @Override
        public Check check(StorageSession session, Claim claim, boolean forUpdate) {
            return session.queryOne("SELECT name, state FROM app.device WHERE id = ?", claim.device())
                    .<Check>map(r -> new Check.Valid(claim.device(), r.getString("name"), r.getString("state"), false))
                    .orElse(new Check.Refused());
        }
    }

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        audit = TestAuditLogs.real();
        rules = new SiteRules(storage, audit, () -> false, new DeviceRoomReach(), Clock.systemUTC());
        effective = new EffectiveRules(storage, new DeviceRoomReach(), new DeviceGroupReach(),
                new uz.classguard.device.internal.DeviceAgentIdentity(storage), new EffectiveRulesDatabaseTest.TestKey(),
                Clock.systemUTC());
        identity = new ClaimedIdentity();
        bell = new SmartBell(storage, audit, () -> false, Clock.systemUTC());
    }

    @AfterAll
    static void stop() {
        testStorage.close();
        database.close();
        material.close();
    }

    private static OrganizationId organization() {
        String name = "sb-" + UUID.randomUUID().toString().substring(0, 8);
        return ((CreationResult.Created) TestOrganizations.creation(storage, audit)
                .create(new NewOrganization("Org " + name, name, "owner@example.org", null),
                        new OperatorActor(UUID.randomUUID(), "Operator", null, "setup"))).organization();
    }

    private static ConsolePrincipal admin(OrganizationId org) {
        return new ConsolePrincipal(org, UUID.randomUUID(), "Admin", UUID.randomUUID(), ADMIN,
                Instant.now().plusSeconds(600), Instant.now());
    }

    private static ConsolePrincipal limited(OrganizationId org, Set<UUID> rooms) {
        return new ConsolePrincipal(org, UUID.randomUUID(), "Teacher", UUID.randomUUID(), ADMIN,
                Instant.now().plusSeconds(600), Instant.now(), AccessScope.limited(Set.of(), rooms));
    }

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    private static UUID room(OrganizationId org) {
        UUID branch = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        sql("INSERT INTO app.branch (organization_id, id, name, created_at, revision) VALUES ('" + org.value() + "', '"
                + branch + "', 'Branch " + branch + "', now(), 1);"
                + " INSERT INTO app.room (organization_id, id, branch_id, name, created_at, revision) VALUES ('"
                + org.value() + "', '" + id + "', '" + branch + "', 'Room " + id + "', now(), 1);");
        return id;
    }

    private static UUID device(OrganizationId org, UUID room, String state) {
        UUID id = UUID.randomUUID();
        sql("INSERT INTO app.device (organization_id, id, name, os, state, ownership, created_at, suspected_copy,"
                + " revision" + ("active".equals(state) ? ", activated_at" : "") + ") VALUES ('" + org.value() + "', '"
                + id + "', 'PC-" + id + "', 'windows', '" + state + "', 'corporate', now(), false, 1"
                + ("active".equals(state) ? ", now()" : "") + ");"
                + (room == null ? "" : " INSERT INTO app.room_device (organization_id, device_id, room_id, added_at)"
                        + " VALUES ('" + org.value() + "', '" + id + "', '" + room + "', now());"));
        return id;
    }

    private static UUID ruleSet(OrganizationId org) {
        return ((SiteRules.Result.Done) rules.create(admin(org), "Set " + UUID.randomUUID(), "block", "r",
                "192.0.2.1")).rules().id();
    }


    private static void lesson(OrganizationId org, UUID room, UUID set, int weekday, String start, String end) {
        sql("INSERT INTO app.room_timetable (organization_id, room_id, changed_at, changed_by_name, revision) VALUES ('"
                + org.value() + "', '" + room + "', now(), 'X', 1) ON CONFLICT DO NOTHING;"
                + " INSERT INTO app.room_lesson (organization_id, id, room_id, weekday, starts_at, ends_at, rule_set_id)"
                + " VALUES ('" + org.value() + "', gen_random_uuid(), '" + room + "', " + weekday + ", '" + start
                + "', '" + end + "', '" + set + "');");
    }

    private static SmartBell.Change change(OrganizationId org, boolean enabled, int warning, List<UUID> devices,
            long revision) {
        return bell.change(admin(org), enabled, true, true, warning, "bell", devices, revision, "r", "192.0.2.1");
    }

    @Test
    void offUntilChangedThenOnlyBellComputersGetTheRingTimes() {
        OrganizationId org = organization();
        UUID room = room(org);
        UUID ringing = device(org, room, "active");
        UUID other = device(org, room, "active");
        UUID set = ruleSet(org);
        lesson(org, room, set, 1, "08:30", "09:15");
        lesson(org, room, set, 1, "09:15", "10:00");
        SmartBell.Setting first = bell.setting(admin(org));
        assertThat(first.enabled()).isFalse();
        assertThat(first.revision()).isZero();
        String before = effective.preview(admin(org), ringing).orElseThrow().checksum();
        String otherBefore = effective.preview(admin(org), other).orElseThrow().checksum();

        SmartBell.Setting on = ((SmartBell.Change.Done) change(org, true, 5, List.of(ringing), 0)).setting();
        assertThat(on.revision()).isEqualTo(1);
        assertThat(on.devices()).extracting(SmartBell.BellDevice::id, SmartBell.BellDevice::room)
                .containsExactly(tuple(ringing, room));
        @SuppressWarnings("unchecked")
        java.util.Map<String, Object> rung = (java.util.Map<String, Object>) effective.preview(admin(org), ringing)
                .orElseThrow().content().get("bell");
        assertThat(rung).containsEntry("sound", "bell");
        assertThat(rung.get("times").toString()).isEqualTo("[{at=08:30, kind=start, weekday=1},"
                + " {at=09:10, kind=warning, weekday=1}, {at=09:15, kind=start, weekday=1},"
                + " {at=09:55, kind=warning, weekday=1}, {at=10:00, kind=end, weekday=1}]");
        assertThat(effective.preview(admin(org), ringing).orElseThrow().checksum()).isNotEqualTo(before);
        assertThat(effective.preview(admin(org), other).orElseThrow().content()).doesNotContainKey("bell");
        assertThat(effective.preview(admin(org), other).orElseThrow().checksum()).isEqualTo(otherBefore);
        assertThat(sql("SELECT count(*) FROM audit.organization_record WHERE organization_id = '" + org.value()
                + "' AND action = 'bell.changed';").strip()).isEqualTo("1");

        assertThat(change(org, false, 0, List.of(), 0)).isInstanceOf(SmartBell.Change.OldRevision.class);
        SmartBell.Setting off = ((SmartBell.Change.Done) change(org, false, 0, List.of(ringing), 1)).setting();
        assertThat(off.enabled()).isFalse();
        assertThat(effective.preview(admin(org), ringing).orElseThrow().checksum()).isEqualTo(before);
        assertThat(((SmartBell.Change.Done) change(org, true, 0, List.of(), 2)).setting().devices()).isEmpty();
        assertThat(sql("SELECT count(*) FROM app.bell_device WHERE organization_id = '" + org.value() + "';").strip())
                .isEqualTo("0");
    }

    @Test
    void refusesWrongValuesForeignComputersAndLimitedUsers() {
        OrganizationId org = organization();
        OrganizationId stranger = organization();
        UUID foreign = device(stranger, null, "active");
        assertThat(change(org, true, 0, List.of(foreign), 0)).isEqualTo(new SmartBell.Change.Invalid("deviceIds[1]"));
        assertThatThrownBy(() -> change(org, true, 16, List.of(), 0)).isInstanceOf(PolicyInvalid.class)
                .hasMessageContaining("warningMinutes");
        assertThatThrownBy(() -> bell.change(admin(org), true, true, true, 0, "siren", List.of(), 0L, "r", "a"))
                .isInstanceOf(PolicyInvalid.class).hasMessageContaining("sound");
        assertThatThrownBy(() -> bell.change(limited(org, Set.of()), true, true, true, 0, "bell", List.of(), 0L, "r",
                "a")).isInstanceOf(IllegalStateException.class);
        assertThat(bell.setting(admin(org)).revision()).isZero();
    }

    @Test
    void ringTimesPreferAStartAndSkipWarningsLongerThanTheLesson() {
        List<SmartBell.Lesson> lessons = List.of(
                new SmartBell.Lesson(2, java.time.LocalTime.of(8, 0), java.time.LocalTime.of(8, 10)),
                new SmartBell.Lesson(2, java.time.LocalTime.of(8, 10), java.time.LocalTime.of(8, 50)));
        assertThat(SmartBell.times(lessons, true, false, 15).toString()).isEqualTo(
                "[{at=08:00, kind=start, weekday=2}, {at=08:10, kind=start, weekday=2},"
                        + " {at=08:35, kind=warning, weekday=2}]");
        assertThat(SmartBell.times(lessons, false, false, 0)).isEmpty();
    }
}
