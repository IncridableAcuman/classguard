package uz.classguard.device.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.time.Clock;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.internal.TestAuditLogs;
import uz.classguard.organization.api.CreationResult;
import uz.classguard.organization.api.NewOrganization;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.organization.internal.TestOrganizations;
import uz.classguard.platform.api.AccessScope;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Storage;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/**
 * Room-device API against PostgreSQL as the application account (D-277, D-276): keys shown once and found by hash,
 * each kind sending only its own values, late readings never replacing newer ones, counts per day, safety events,
 * warnings from fresh values only, revoked keys and limited readers.
 */
class RoomSensorsDatabaseTest {

    private static final Set<String> ADMIN = Set.of("device.read", "device.manage");
    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static AuditLog audit;
    private static RoomSensors sensors;

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        audit = TestAuditLogs.real();
        sensors = new RoomSensors(storage, audit, () -> false, Clock.systemUTC());
    }

    @AfterAll
    static void stop() {
        testStorage.close();
        database.close();
        material.close();
    }

    private static OrganizationId organization() {
        String name = "rs-" + UUID.randomUUID().toString().substring(0, 8);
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

    private static UUID room(OrganizationId org, String name) {
        UUID branch = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        sql("INSERT INTO app.branch (organization_id, id, name, created_at, revision) VALUES ('" + org.value() + "', '"
                + branch + "', 'Branch " + branch + "', now(), 1);"
                + " INSERT INTO app.room (organization_id, id, branch_id, name, created_at, revision) VALUES ('"
                + org.value() + "', '" + id + "', '" + branch + "', '" + name + "', now(), 1);");
        return id;
    }

    private static String key(OrganizationId org, UUID room, String kind) {
        return ((RoomSensors.Result.Created) sensors.create(admin(org), room, "Sensor " + kind, kind, "r", "192.0.2.1"))
                .value();
    }

    private static RoomSensors.Reading people(Integer people, Integer entries, Integer exits, String at) {
        return new RoomSensors.Reading(at, people, entries, exits, null, null, null, null, null);
    }

    private static RoomSensors.Reading air(Double temperature, Double humidity, Integer co2, String at) {
        return new RoomSensors.Reading(at, null, null, null, temperature, humidity, co2, 300, null);
    }

    private static RoomSensors.Condition condition(OrganizationId org, UUID room) {
        return sensors.conditions(admin(org)).stream().filter(c -> c.roomId().equals(room)).findFirst().orElseThrow();
    }

    private static RoomSensors.Condition only(OrganizationId org) {
        return sensors.conditions(admin(org)).getFirst();
    }

    @Test
    void readingsBuildTheRoomPictureWithOccupancyCountsAndWarnings() {
        OrganizationId org = organization();
        UUID room = room(org, "203");
        String counter = key(org, room, "people_counter");
        String air = key(org, room, "environment");
        assertThat(counter).startsWith("cgr_").hasSize(47);
        assertThat(sql("SELECT count(*) FROM app.room_sensor WHERE token_hash = '" + RoomSensors.hash(counter)
                + "' AND prefix = '" + counter.substring(0, 10) + "';").strip()).isEqualTo("1");
        assertThat(sensors.capacity(admin(org), room, 30, "r", "192.0.2.1")).isEqualTo(new RoomSensors.Result.Done());

        assertThat(sensors.read(counter, people(24, 20, 2, null))).isEqualTo(new RoomSensors.Outcome.Stored());
        assertThat(sensors.read(counter, people(null, 5, 1, null))).isEqualTo(new RoomSensors.Outcome.Stored());
        assertThat(sensors.read(air, air(23.0, 45.0, 1650, null))).isEqualTo(new RoomSensors.Outcome.Stored());
        // A late reading does not replace the newer value.
        assertThat(sensors.read(counter, people(3, null, null, Instant.now().minusSeconds(3600).toString())))
                .isEqualTo(new RoomSensors.Outcome.Stored());

        RoomSensors.Condition c = only(org);
        assertThat(c.roomName()).isEqualTo("203");
        assertThat(c.people()).isEqualTo(24);
        assertThat(c.occupancy()).isEqualTo(80);
        assertThat(c.entriesToday()).isEqualTo(25);
        assertThat(c.exitsToday()).isEqualTo(3);
        assertThat(c.temperature()).isEqualTo(23.0);
        assertThat(c.co2()).isEqualTo(1650);
        assertThat(c.sensors()).isEqualTo(2);
        assertThat(c.warnings()).extracting(RoomSensors.Warning::kind, RoomSensors.Warning::level)
                .containsExactly(tuple("co2_high", "critical"));
        assertThat(sql("SELECT count(*) FROM audit.organization_record WHERE organization_id = '" + org.value()
                + "' AND action IN ('room.sensor_created', 'room.capacity_changed');").strip()).isEqualTo("3");
    }

    @Test
    void eachKindSendsOnlyItsOwnValuesAndCamerasReportSafetyEvents() {
        OrganizationId org = organization();
        UUID room = room(org, "Gym");
        String counter = key(org, room, "people_counter");
        String air = key(org, room, "environment");
        String camera = key(org, room, "camera");
        assertThat(sensors.read(counter, air(20.0, null, null, null)))
                .isEqualTo(new RoomSensors.Outcome.Invalid("temperature"));
        assertThat(sensors.read(air, people(5, null, null, null))).isEqualTo(new RoomSensors.Outcome.Invalid("people"));
        assertThat(sensors.read(counter, new RoomSensors.Reading(null, null, null, null, null, null, null, null,
                "fall"))).isEqualTo(new RoomSensors.Outcome.Invalid("event"));
        assertThat(sensors.read(camera, new RoomSensors.Reading(null, 10, null, null, null, null, null, null,
                "fall"))).isEqualTo(new RoomSensors.Outcome.Stored());
        assertThat(sensors.read(camera, people(-1, null, null, null))).isEqualTo(new RoomSensors.Outcome.Invalid("people"));
        assertThat(sensors.read(camera, people(null, null, null, null))).isEqualTo(new RoomSensors.Outcome.Invalid("body"));
        assertThat(sensors.read(camera, people(1, null, null, "2020-01-01T00:00:00Z")))
                .isEqualTo(new RoomSensors.Outcome.Invalid("at"));
        // Stale values raise no warning.
        sensors.read(air, air(12.0, 80.0, 3000, Instant.now().minusSeconds(7200).toString()));

        RoomSensors.Condition c = only(org);
        assertThat(c.events()).extracting(RoomSensors.Event::kind).containsExactly("fall");
        assertThat(c.warnings()).extracting(RoomSensors.Warning::kind).containsExactly("safety_event");
        assertThat(c.co2()).isEqualTo(3000);
    }

    @Test
    void revokedOrUnknownKeysAreRefusedAndLimitedReadersSeeTheirRoomsOnly() {
        OrganizationId org = organization();
        UUID mine = room(org, "A");
        UUID other = room(org, "B");
        String a = key(org, mine, "gateway");
        String b = key(org, other, "gateway");
        UUID id = sensors.sensors(admin(org)).stream().filter(s -> s.roomId().equals(mine)).findFirst().orElseThrow()
                .id();
        assertThat(sensors.read("cgr_" + "x".repeat(43), people(1, null, null, null)))
                .isEqualTo(new RoomSensors.Outcome.Refused());
        assertThat(sensors.read("cg_nope", people(1, null, null, null))).isEqualTo(new RoomSensors.Outcome.Refused());

        assertThat(sensors.sensors(limited(org, Set.of(mine)))).extracting(RoomSensors.Sensor::roomId)
                .containsExactly(mine);
        assertThat(sensors.conditions(limited(org, Set.of(mine)))).extracting(RoomSensors.Condition::roomId)
                .containsExactly(mine);
        assertThat(sensors.create(limited(org, Set.of(mine)), other, "X", "camera", "r", "192.0.2.1"))
                .isEqualTo(new RoomSensors.Result.NotFound());
        assertThat(sensors.create(admin(org), mine, "X", "microphone", "r", "192.0.2.1"))
                .isEqualTo(new RoomSensors.Result.Invalid("kind"));

        assertThat(sensors.revoke(admin(org), id, "r", "192.0.2.1")).isEqualTo(new RoomSensors.Result.Done());
        assertThat(sensors.read(a, people(1, null, null, null))).isEqualTo(new RoomSensors.Outcome.Refused());
        assertThat(sensors.sensors(admin(org))).filteredOn(s -> s.id().equals(id))
                .extracting(s -> s.revokedAt() != null).containsExactly(true);

        sql("UPDATE app.organization SET state = 'suspended' WHERE id = '" + org.value() + "';");
        assertThat(sensors.read(b, people(1, null, null, null))).isEqualTo(new RoomSensors.Outcome.Suspended());
    }

    @Test
    void theOrganizationsLimitsDecideTheWarningsAndTheAlertJobOpensClosesAndMailsRoomAlerts() {
        OrganizationId org = organization();
        UUID room = room(org, "105");
        UUID other = room(org, "106");
        String air = key(org, room, "environment");
        String camera = key(org, other, "camera");
        sensors.read(air, air(23.0, 45.0, 1200, null));
        assertThat(condition(org, room).warnings()).extracting(RoomSensors.Warning::kind).containsExactly("co2_high");

        RoomAlerts.Limits defaults = sensors.limits(admin(org));
        assertThat(defaults).isEqualTo(RoomAlerts.DEFAULTS);
        assertThat(sensors.changeLimits(admin(org), 1500, 1400, 18, 26, 30, 60, 0L, "r", "192.0.2.1"))
                .isEqualTo(new RoomSensors.LimitsChange.Invalid("co2Critical"));
        RoomSensors.LimitsChange.Done done = (RoomSensors.LimitsChange.Done) sensors.changeLimits(admin(org), 1300,
                2000, 20, 22, 30, 60, 0L, "r", "192.0.2.1");
        assertThat(done.limits().revision()).isEqualTo(1);
        assertThat(sensors.changeLimits(admin(org), 1300, 2000, 20, 22, 30, 60, 0L, "r", "192.0.2.1"))
                .isEqualTo(new RoomSensors.LimitsChange.OldRevision());
        // 1200 ppm is fine now, 23 degrees too warm.
        assertThat(condition(org, room).warnings()).extracting(RoomSensors.Warning::kind).containsExactly("temperature_high");
        assertThat(sql("SELECT count(*) FROM audit.organization_record WHERE organization_id = '" + org.value()
                + "' AND action = 'room.alert_limits_changed';").strip()).isEqualTo("1");

        // The alert job: one alert per room and kind, the camera's event critical.
        sensors.read(camera, new RoomSensors.Reading(null, null, null, null, null, null, null, null, "fall"));
        java.util.List<RoomAlerts.Opened> opened = storage.inOrganization(org,
                uz.classguard.platform.api.Access.READ_WRITE, s -> RoomAlerts.check(s, org, Instant.now()));
        assertThat(opened).extracting(RoomAlerts.Opened::kind)
                .containsExactlyInAnyOrder("temperature_high", "safety_event");
        java.util.List<RoomAlerts.Opened> again = storage.inOrganization(org,
                uz.classguard.platform.api.Access.READ_WRITE, s -> RoomAlerts.check(s, org, Instant.now()));
        assertThat(again).isEmpty();
        assertThat(sensors.alerts(admin(org), true)).extracting(RoomSensors.RoomAlert::kind)
                .containsExactly("safety_event", "temperature_high");
        assertThat(sensors.alerts(limited(org, Set.of(room)), true)).extracting(RoomSensors.RoomAlert::roomName)
                .containsExactly("105");

        // A user with alert e-mails on, limited to room 105, gets one e-mail about that room only.
        UUID user = UUID.randomUUID();
        sql("INSERT INTO app.user_account (organization_id, id, email, name, role, scope, state, password_hash,"
                + " created_at, revision) VALUES ('" + org.value() + "', '" + user + "', 'teacher@x.test', 'T',"
                + " 'it_administrator', 'limited', 'active', chr(36) || 'argon2id' || chr(36) || 'v=19', now(), 1);"
                + " INSERT INTO app.user_scope (organization_id, id, user_id, room_id) VALUES ('" + org.value()
                + "', gen_random_uuid(), '" + user + "', '" + room + "');"
                + " INSERT INTO app.user_alert_preference (organization_id, user_id, muted_kinds, email) VALUES ('"
                + org.value() + "', '" + user + "', '{}', true);");
        storage.inOrganization(org, uz.classguard.platform.api.Access.READ_WRITE, s -> {
            RoomAlerts.mail(s, org, opened, Instant.now());
            return null;
        });
        assertThat(sql("SELECT reason || ' ' || recipient || ' ' || subject FROM app.email_message WHERE"
                + " organization_id = '" + org.value() + "';").strip())
                .isEqualTo("room_alert_opened teacher@x.test ClassGuard xona ogohlantirishi: 105: juda issiq");

        // Back within the limits: the alert closes and is listed as closed.
        sensors.read(air, air(21.0, 45.0, 800, null));
        storage.inOrganization(org, uz.classguard.platform.api.Access.READ_WRITE,
                s -> RoomAlerts.check(s, org, Instant.now()));
        assertThat(sensors.alerts(admin(org), true)).extracting(RoomSensors.RoomAlert::kind)
                .containsExactly("safety_event");
        assertThat(sensors.alerts(admin(org), false)).extracting(RoomSensors.RoomAlert::kind)
                .containsExactly("temperature_high");
    }

    @Test
    void entriesAndExitsAddUpPerDayAndRoomAndMakeAReport() {
        OrganizationId org = organization();
        UUID a = room(org, "A1");
        UUID b = room(org, "B1");
        String today = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Tashkent")).toString();
        String earlier = java.time.LocalDate.parse(today).minusDays(3).toString();
        sql("INSERT INTO app.room_count_day (organization_id, room_id, day, entries, exits) VALUES ('" + org.value()
                + "', '" + a + "', '" + today + "', 10, 4), ('" + org.value() + "', '" + a + "', '" + earlier
                + "', 5, 5), ('" + org.value() + "', '" + b + "', '" + today + "', 7, 1);");

        RoomSensors.Counts all = sensors.counts(admin(org), 7, null);
        assertThat(all.byDay()).hasSize(7);
        assertThat(all.byDay().getLast()).isEqualTo(new RoomSensors.DayCount(today, 17, 5));
        assertThat(all.byDay().get(3)).isEqualTo(new RoomSensors.DayCount(earlier, 5, 5));
        assertThat(all.byRoom()).extracting(RoomSensors.RoomCount::roomName, RoomSensors.RoomCount::entries)
                .containsExactlyInAnyOrder(tuple("A1", 15L), tuple("B1", 7L));
        assertThat(sensors.counts(admin(org), 7, b).byDay().getLast().entries()).isEqualTo(7);
        assertThat(sensors.counts(limited(org, Set.of(b)), 30, null).byRoom())
                .extracting(RoomSensors.RoomCount::roomName).containsExactly("B1");

        java.util.List<uz.classguard.platform.api.ReportSource.Section> report = new RoomCountsReport(sensors).build(
                admin(org), Instant.now().minus(java.time.Duration.ofDays(10)), Instant.now(), "en");
        assertThat(report.get(0).rows()).extracting(r -> r.get(0) + " " + r.get(2) + " " + r.get(3))
                .containsExactlyInAnyOrder("A1 15 9", "B1 7 1");
        assertThat(report.get(1).rows()).hasSize(11);
    }
}
