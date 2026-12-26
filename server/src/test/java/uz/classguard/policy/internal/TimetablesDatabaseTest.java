package uz.classguard.policy.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.internal.TestAuditLogs;
import uz.classguard.device.internal.DeviceRoomReach;
import uz.classguard.organization.api.CreationResult;
import uz.classguard.organization.api.NewOrganization;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.organization.internal.TestOrganizations;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageException;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/**
 * Lesson timetables against PostgreSQL as the application account, with the real audit log, room access and website
 * rules (classroom track C-3, D-168). Nothing is mocked; the clock is Monday 2026-12-28 08:40 in Tashkent.
 */
class TimetablesDatabaseTest {

    private static final Set<String> ADMIN = Set.of("policy.read", "policy.manage");
    private static final Set<String> READER = Set.of("policy.read");
    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static AuditLog audit;
    private static SiteRules rules;
    private static Timetables timetables;
    private static OrganizationId a;
    private static OrganizationId b;

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        audit = TestAuditLogs.real();
        rules = new SiteRules(storage, audit, () -> false, new DeviceRoomReach(), Clock.systemUTC());
        timetables = new Timetables(storage, audit, () -> false, new DeviceRoomReach(),
                Clock.fixed(Instant.parse("2026-12-28T03:40:00Z"), java.time.ZoneOffset.UTC));
        a = organization("times-a");
        b = organization("times-b");
    }

    @AfterAll
    static void stop() {
        testStorage.close();
        database.close();
        material.close();
    }

    private static OrganizationId organization(String name) {
        return ((CreationResult.Created) TestOrganizations.creation(storage, audit)
                .create(new NewOrganization("Org " + name, name, "owner@example.org", null),
                        new OperatorActor(UUID.randomUUID(), "Operator", null, "setup"))).organization();
    }

    private static ConsolePrincipal user(OrganizationId org, Set<String> permissions) {
        return new ConsolePrincipal(org, UUID.randomUUID(), "Admin", UUID.randomUUID(), permissions,
                Instant.now().plusSeconds(600), Instant.now());
    }

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    private static UUID room(OrganizationId org, String name) {
        UUID branch = UUID.randomUUID();
        UUID room = UUID.randomUUID();
        sql("INSERT INTO app.branch (organization_id, id, name, created_at, revision) VALUES ('" + org.value() + "', '"
                + branch + "', 'Branch " + room + "', now(), 1); INSERT INTO app.room (organization_id, id, branch_id,"
                + " name, created_at, revision) VALUES ('" + org.value() + "', '" + room + "', '" + branch + "', '"
                + name + "', now(), 1);");
        return room;
    }

    private static SiteRules.Details create(OrganizationId org, String name, String mode) {
        return ((SiteRules.Result.Done) rules.create(user(org, ADMIN), name, mode, "r", "192.0.2.1")).rules();
    }

    private static SiteRules.Details change(SiteRules.Details d, List<String> domains, List<String> pages) {
        return ((SiteRules.Result.Done) rules.change(user(a, ADMIN), d.id(), null, null, domains, pages, d.revision(),
                "r", "192.0.2.1")).rules();
    }

    private static long records(String action, UUID target) {
        return Long.parseLong(sql("SELECT count(*) FROM audit.organization_record WHERE action = '" + action
                + "' AND target_id = '" + target + "';"));
    }

    private static UUID published(OrganizationId org, String name) {
        SiteRules.Details d = create(org, name, "block");
        d = ((SiteRules.Result.Done) rules.change(user(org, ADMIN), d.id(), null, null, List.of("games.example"), null,
                d.revision(), "r", "192.0.2.1")).rules();
        rules.publish(user(org, ADMIN), d.id(), d.revision(), "r", "192.0.2.1");
        return d.id();
    }

    private static Timetables.Result replace(OrganizationId org, UUID room, long revision, Timetables.NewLesson... lessons) {
        return timetables.replace(user(org, ADMIN), room, List.of(lessons), revision, "r", "192.0.2.1");
    }

    @Test
    void aRoomTimetableIsReplacedAsAWholeAndSaysWhatAppliesNow() {
        UUID lessons = published(a, "Lessons " + UUID.randomUUID());
        UUID breaks = published(a, "Breaks " + UUID.randomUUID());
        UUID room = room(a, "Room 11");
        rules.assign(user(a, ADMIN), breaks, List.of(room), "r", "192.0.2.1");
        Timetables.Timetable empty = timetables.timetable(user(a, READER), room).orElseThrow();
        assertThat(empty.revision()).isZero();
        assertThat(empty.timeZone()).isEqualTo("Asia/Tashkent");
        assertThat(empty.now().ruleSet().id()).isEqualTo(breaks);

        Timetables.Result done = replace(a, room, 0, new Timetables.NewLesson(1, "09:20", "10:05", lessons),
                new Timetables.NewLesson(1, "08:30", "09:15", lessons));
        Timetables.Timetable t = ((Timetables.Result.Done) done).timetable();
        assertThat(t.revision()).isEqualTo(1);
        assertThat(t.lessons()).extracting(l -> l.start().toString()).containsExactly("08:30", "09:20");
        // Monday 08:40 in Tashkent: the first lesson runs until 09:15.
        assertThat(t.now()).isEqualTo(new Timetables.Now(new Timetables.Ref(lessons, t.lessons().get(0).ruleSet().name()),
                t.lessons().get(0).id(), java.time.LocalTime.of(9, 15)));
        assertThat(t.outsideLessons().id()).isEqualTo(breaks);

        // The same lessons again change nothing; an old revision is refused.
        assertThat(replace(a, room, 1, new Timetables.NewLesson(1, "08:30", "09:15", lessons),
                new Timetables.NewLesson(1, "09:20", "10:05", lessons))).isInstanceOf(Timetables.Result.Done.class);
        assertThat(replace(a, room, 0)).isInstanceOf(Timetables.Result.OldRevision.class);
        assertThat(records("timetable.changed", room)).isEqualTo(1);

        // In another time zone the same moment (03:40 UTC) is before the lessons.
        timetables.changeZone(user(a, ADMIN), "Europe/London", 0L, "r", "192.0.2.1");
        Timetables.Timetable london = timetables.timetable(user(a, READER), room).orElseThrow();
        assertThat(london.now()).isEqualTo(new Timetables.Now(london.outsideLessons(), null, java.time.LocalTime.of(8, 30)));
        assertThat(records("timetable.zone_changed", a.value())).isEqualTo(1);
        timetables.changeZone(user(a, ADMIN), "Asia/Tashkent", 1L, "r", "192.0.2.1");

        // Removing every lesson keeps the timetable row with a new revision.
        Timetables.Timetable cleared = ((Timetables.Result.Done) replace(a, room, 1)).timetable();
        assertThat(cleared.lessons()).isEmpty();
        assertThat(cleared.revision()).isEqualTo(2);
    }

    @Test
    void aLessonNeedsAPublishedRuleSetThatIsNotArchivedAndKeepsItFromArchiving() {
        UUID room = room(a, "Room 12");
        SiteRules.Details draft = create(a, "Draft only " + UUID.randomUUID(), "block");
        assertThat(replace(a, room, 0, new Timetables.NewLesson(2, "08:30", "09:15", draft.id())))
                .isEqualTo(new Timetables.Result.NotPublished("lessons[1].ruleSetId"));
        assertThat(replace(a, room, 0, new Timetables.NewLesson(2, "08:30", "09:15", UUID.randomUUID())))
                .isEqualTo(new Timetables.Result.Invalid("lessons[1].ruleSetId"));
        UUID used = published(a, "Used " + UUID.randomUUID());
        replace(a, room, 0, new Timetables.NewLesson(2, "08:30", "09:15", used));
        assertThat(rules.archive(user(a, ADMIN), used, "r", "192.0.2.1"))
                .isEqualTo(new SiteRules.Result.StateConflict("in_lessons"));
        // Deleting the room removes its timetable; then the set can be archived.
        storage.inOrganization(a, Access.READ_WRITE, s -> s.update("DELETE FROM app.room WHERE id = ?", room));
        assertThat(sql("SELECT count(*) FROM app.room_lesson WHERE room_id = '" + room + "';")).isEqualTo("0");
        assertThat(rules.archive(user(a, ADMIN), used, "r", "192.0.2.1")).isInstanceOf(SiteRules.Result.Done.class);
        UUID archived = used;
        UUID other = room(a, "Room 13");
        assertThat(replace(a, other, 0, new Timetables.NewLesson(2, "08:30", "09:15", archived)))
                .isEqualTo(new Timetables.Result.Invalid("lessons[1].ruleSetId"));
    }

    @Test
    void anotherOrganizationNeitherSeesNorUsesRoomsOrRuleSets() {
        UUID room = room(a, "Room 14");
        UUID set = published(a, "Private " + UUID.randomUUID());
        assertThat(timetables.timetable(user(b, READER), room)).isEmpty();
        assertThat(replace(b, room, 0)).isInstanceOf(Timetables.Result.NotFound.class);
        UUID foreignRoom = room(b, "Room B");
        assertThat(replace(b, foreignRoom, 0, new Timetables.NewLesson(1, "08:00", "08:45", set)))
                .isEqualTo(new Timetables.Result.Invalid("lessons[1].ruleSetId"));
        assertThat(timetables.zone(user(b, READER))).isEqualTo(new Timetables.Zone("Asia/Tashkent", 0));
    }

    @Test
    void theTablesRefuseLessonsTheApplicationWouldNeverWrite() {
        UUID room = room(a, "Room 15");
        UUID set = published(a, "Bounds " + UUID.randomUUID());
        replace(a, room, 0, new Timetables.NewLesson(4, "08:30", "09:15", set));
        for (String bad : new String[] {"8, '08:30', '09:15'", "4, '09:15', '08:30'", "4, '08:30:30', '09:15'"}) {
            assertThatThrownBy(() -> storage.inOrganization(a, Access.READ_WRITE, s -> s.update(
                    "INSERT INTO app.room_lesson (organization_id, id, room_id, weekday, starts_at, ends_at, rule_set_id)"
                            + " VALUES (?, gen_random_uuid(), ?, " + bad + ", ?)", a, room, set)))
                    .as(bad).isInstanceOf(StorageException.class);
        }
        assertThatThrownBy(() -> storage.inOrganization(a, Access.READ_WRITE, s -> s.update(
                "UPDATE app.room_lesson SET weekday = 5 WHERE room_id = ?", room)))
                .isInstanceOf(StorageException.NotPermitted.class);
    }
}
