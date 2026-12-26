package uz.classguard.enrollment.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.security.cert.X509Certificate;
import java.time.Clock;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.internal.TestAuditLogs;
import uz.classguard.device.internal.DeviceRoomReach;
import uz.classguard.device.internal.TestDeviceRegistrations;
import uz.classguard.organization.api.CreationResult;
import uz.classguard.organization.api.NewOrganization;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.organization.internal.TestOrganizations;
import uz.classguard.platform.api.AccessScope;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.SlidingWindowLimit;
import uz.classguard.platform.api.Storage;
import uz.classguard.support.DeviceKeyMaterial;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/**
 * Room enrollment codes (C-7, D-176) against PostgreSQL as the application account with its row rules, the real audit
 * log, room reach and device registration. Nothing is mocked.
 */
class RoomEnrollmentCodesDatabaseTest {

    private static final Set<String> ENROLL = Set.of("device.enroll");
    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static AuditLog audit;
    private static RoomEnrollmentCodes codes;
    private static EnrollmentRedemption redemption;
    private static DeviceKeyMaterial keys;
    private static OrganizationId a;
    private static OrganizationId b;
    private static UUID adminA;
    private static UUID adminB;
    private static int address = 1;

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        audit = TestAuditLogs.real();
        DeviceRoomReach rooms = new DeviceRoomReach();
        codes = new RoomEnrollmentCodes(storage, audit, () -> false, rooms, Clock.systemUTC());
        redemption = new EnrollmentRedemption(storage, audit, () -> false, TestDeviceRegistrations.real(audit), rooms,
                new SlidingWindowLimit(EnrollmentRedemption.FAILURES, EnrollmentRedemption.FAILURE_WINDOW, 1_000,
                        Clock.systemUTC()), Clock.systemUTC());
        keys = new DeviceKeyMaterial(material.root());
        a = organization("codes-a");
        b = organization("codes-b");
        adminA = admin(a);
        adminB = admin(b);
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

    private static UUID admin(OrganizationId org) {
        UUID id = UUID.randomUUID();
        sql("INSERT INTO app.user_account (organization_id, id, email, name, role, state, password_hash, created_at,"
                + " revision) VALUES ('" + org.value() + "', '" + id + "', 'admin@example.org', 'Admin',"
                + " 'it_administrator', 'active', chr(36) || 'argon2id' || chr(36) || 'v=19', now(), 1);");
        return id;
    }

    private static ConsolePrincipal user(OrganizationId org, AccessScope scope) {
        return new ConsolePrincipal(org, org.equals(a) ? adminA : adminB, "Admin", UUID.randomUUID(), ENROLL,
                Instant.now().plusSeconds(600), Instant.now(), scope);
    }

    private static ConsolePrincipal user(OrganizationId org) {
        return user(org, AccessScope.ORGANIZATION);
    }

    private static UUID room(OrganizationId org, String name) {
        UUID branch = UUID.randomUUID();
        UUID room = UUID.randomUUID();
        sql("INSERT INTO app.branch (organization_id, id, name, created_at, revision) VALUES ('" + org.value() + "', '"
                + branch + "', 'Branch " + name + "', now(), 1);"
                + " INSERT INTO app.room (organization_id, id, branch_id, name, created_at, revision) VALUES ('"
                + org.value() + "', '" + room + "', '" + branch + "', '" + name + "', now(), 1);");
        return room;
    }

    private static RoomEnrollmentCodes.Created create(OrganizationId org, UUID room, Integer uses) {
        return ((RoomEnrollmentCodes.Result.Made) codes.create(user(org), room, uses, "Lab", "r", "192.0.2.1"))
                .code();
    }

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    private static EnrollmentRedemption.Outcome enroll(String code, DeviceKeyMaterial.Key key, String name) {
        return redemption.redeem(new EnrollmentRedemption.Request(null, code, key.publicKeyBase64(), name, "windows",
                "10.0.22631", "0.2.0", "dpapi_machine"), new X509Certificate[] {key.certificate()},
                "198.51.100." + (address++ % 250 + 1), "r-code");
    }

    private static String lastReason(OrganizationId org) {
        return sql("SELECT details->>'reason' FROM audit.organization_record WHERE organization_id = '" + org.value()
                + "' AND action = 'enrollment.refused' ORDER BY position DESC LIMIT 1;");
    }

    @Test
    void aCodeIsShownOnceStoredAsAHashAndEnrollsDevicesIntoItsRoom() {
        UUID room = room(a, "Room 21");
        RoomEnrollmentCodes.Created code = create(a, room, null);

        assertThat(code.code()).matches("([A-Z2-7]{4}-){7}[A-Z2-7]{4}");
        assertThat(code.maxUses()).isEqualTo(50);
        assertThat(code.toString()).doesNotContain(code.code());
        assertThat(sql("SELECT code_hash FROM app.room_enrollment_code WHERE id = '" + code.id() + "';"))
                .isEqualTo(TokenSecrets.hash(RoomCodeSecrets.normalize(code.code())));
        assertThat(sql("SELECT count(*) FROM audit.organization_record WHERE details::text LIKE '%"
                + RoomCodeSecrets.normalize(code.code()) + "%' OR details::text LIKE '%" + code.code() + "%';"))
                .isEqualTo("0");

        // Lower case and without dashes is the same code (an installer command line may change either).
        String typed = code.code().replace("-", "").toLowerCase(java.util.Locale.ROOT);
        EnrollmentRedemption.Outcome first = enroll(typed, keys.p256(), "PC-21-01");
        EnrollmentRedemption.Outcome second = enroll(code.code(), keys.p256(), "PC-21-02");
        assertThat(first).isInstanceOf(EnrollmentRedemption.Outcome.Enrolled.class);
        assertThat(second).isInstanceOf(EnrollmentRedemption.Outcome.Enrolled.class);
        UUID device = ((EnrollmentRedemption.Outcome.Enrolled) first).deviceId();

        assertThat(sql("SELECT d.state || '|' || m.room_id FROM app.device d JOIN app.room_device m"
                + " ON m.organization_id = d.organization_id AND m.device_id = d.id WHERE d.id = '" + device + "';"))
                .isEqualTo("pending|" + room);
        assertThat(sql("SELECT use_count || '|' || (last_used_at IS NOT NULL) FROM app.room_enrollment_code"
                + " WHERE id = '" + code.id() + "';")).isEqualTo("2|true");
        assertThat(sql("SELECT revision FROM app.room WHERE id = '" + room + "';")).isEqualTo("3");
        assertThat(sql("SELECT count(*) FROM audit.organization_record WHERE organization_id = '" + a.value()
                + "' AND action = 'enrollment.room_code_used' AND target_id = '" + code.id() + "';")).isEqualTo("2");
        assertThat(sql("SELECT count(*) FROM audit.organization_record WHERE organization_id = '" + a.value()
                + "' AND action = 'room.changed' AND target_id = '" + room + "';")).isEqualTo("2");
        assertThat(sql("SELECT details->>'room_code_id' FROM audit.organization_record WHERE organization_id = '"
                + a.value() + "' AND action = 'device.enrolled' AND target_id = '" + device + "';"))
                .isEqualTo(code.id().toString());

        RoomEnrollmentCodes.Result listed = codes.list(user(a), room);
        assertThat(((RoomEnrollmentCodes.Result.Listing) listed).items()).singleElement()
                .satisfies(l -> {
                    assertThat(l.state()).isEqualTo("open");
                    assertThat(l.useCount()).isEqualTo(2);
                    assertThat(l.label()).isEqualTo("Lab");
                });
    }

    @Test
    void theSameKeyAgainGetsTheSameDeviceWithoutAUse() {
        UUID room = room(a, "Room 22");
        RoomEnrollmentCodes.Created code = create(a, room, 5);
        DeviceKeyMaterial.Key key = keys.p256();
        EnrollmentRedemption.Outcome.Enrolled first = (EnrollmentRedemption.Outcome.Enrolled) enroll(code.code(), key,
                "PC-22-01");

        EnrollmentRedemption.Outcome again = enroll(code.code(), key, "PC-22-01");

        assertThat(again).isEqualTo(new EnrollmentRedemption.Outcome.Enrolled(first.deviceId(), first.fingerprint(),
                first.expiresAt(), true));
        assertThat(sql("SELECT use_count FROM app.room_enrollment_code WHERE id = '" + code.id() + "';"))
                .isEqualTo("1");
    }

    @Test
    void aCodeIsRefusedAfterItsUsesAfterSevenDaysAndAfterCancellation() {
        UUID room = room(a, "Room 23");
        RoomEnrollmentCodes.Created two = create(a, room, 2);
        assertThat(enroll(two.code(), keys.p256(), "A1")).isInstanceOf(EnrollmentRedemption.Outcome.Enrolled.class);
        assertThat(enroll(two.code(), keys.p256(), "A2")).isInstanceOf(EnrollmentRedemption.Outcome.Enrolled.class);
        assertThat(enroll(two.code(), keys.p256(), "A3")).isInstanceOf(EnrollmentRedemption.Outcome.Refused.class);
        assertThat(lastReason(a)).isEqualTo("used_up");
        assertThat(((RoomEnrollmentCodes.Result.Listing) codes.list(user(a), room)).items()).singleElement()
                .satisfies(l -> assertThat(l.state()).isEqualTo("used_up"));

        RoomEnrollmentCodes.Created old = create(a, room, 10);
        sql("UPDATE app.room_enrollment_code SET created_at = created_at - interval '8 days',"
                + " expires_at = expires_at - interval '8 days' WHERE id = '" + old.id() + "';");
        assertThat(enroll(old.code(), keys.p256(), "B1")).isInstanceOf(EnrollmentRedemption.Outcome.Refused.class);
        assertThat(lastReason(a)).isEqualTo("expired");

        RoomEnrollmentCodes.Created cancelled = create(a, room, 10);
        assertThat(codes.cancel(user(a), cancelled.id(), "r", "192.0.2.1"))
                .isEqualTo(new RoomEnrollmentCodes.Result.Cancelled(true));
        assertThat(codes.cancel(user(a), cancelled.id(), "r", "192.0.2.1"))
                .isEqualTo(new RoomEnrollmentCodes.Result.Cancelled(false));
        assertThat(enroll(cancelled.code(), keys.p256(), "C1")).isInstanceOf(EnrollmentRedemption.Outcome.Refused.class);
        assertThat(lastReason(a)).isEqualTo("cancelled");
        assertThat(sql("SELECT count(*) FROM audit.organization_record WHERE organization_id = '" + a.value()
                + "' AND action = 'enrollment.room_code_cancelled' AND target_id = '" + cancelled.id() + "';"))
                .isEqualTo("1");

        // An unknown value: refused in the platform log, never in an organization's.
        assertThat(enroll(RoomCodeSecrets.newValue(), keys.p256(), "D1"))
                .isInstanceOf(EnrollmentRedemption.Outcome.Refused.class);
        assertThat(enroll("not a code", keys.p256(), "D2")).isInstanceOf(EnrollmentRedemption.Outcome.Refused.class);
    }

    @Test
    void aTokenAndACodeTogetherAreInvalid() {
        RoomEnrollmentCodes.Created code = create(a, room(a, "Room 24"), 1);
        DeviceKeyMaterial.Key key = keys.p256();
        assertThat(redemption.redeem(new EnrollmentRedemption.Request(TokenSecrets.newValue(), code.code(),
                key.publicKeyBase64(), "X", "windows", "10", "0.2.0", null), new X509Certificate[] {key.certificate()},
                "192.0.2.99", "r")).isEqualTo(new EnrollmentRedemption.Outcome.Invalid("roomCode"));
    }

    @Test
    void roomsOutsideTheScopeOrOrganizationLookUnknownAndCodesGoWithTheirRoom() {
        UUID roomA = room(a, "Room 25");
        UUID other = room(a, "Room 26");
        ConsolePrincipal limited = user(a, AccessScope.limited(Set.of(), Set.of(other)));
        assertThat(codes.create(limited, roomA, 5, null, "r", "192.0.2.1"))
                .isEqualTo(new RoomEnrollmentCodes.Result.NotFound());
        assertThat(codes.list(limited, roomA)).isEqualTo(new RoomEnrollmentCodes.Result.NotFound());
        assertThat(codes.create(user(b), roomA, 5, null, "r", "192.0.2.1"))
                .isEqualTo(new RoomEnrollmentCodes.Result.NotFound());
        RoomEnrollmentCodes.Created code = create(a, roomA, 5);
        assertThat(codes.cancel(limited, code.id(), "r", "192.0.2.1")).isEqualTo(new RoomEnrollmentCodes.Result.NotFound());
        assertThat(codes.cancel(user(b), code.id(), "r", "192.0.2.1")).isEqualTo(new RoomEnrollmentCodes.Result.NotFound());
        assertThatThrownBy(() -> codes.create(user(a), roomA, 501, null, "r", "192.0.2.1"))
                .isInstanceOf(EnrollmentInvalid.class);
        assertThatThrownBy(() -> codes.create(user(a), roomA, 0, null, "r", "192.0.2.1"))
                .isInstanceOf(EnrollmentInvalid.class);

        assertThat(enroll(code.code(), keys.p256(), "E1")).isInstanceOf(EnrollmentRedemption.Outcome.Enrolled.class);
        // Deleting the room (as the room page does: devices out first) takes its codes and their uses with it.
        sql("DELETE FROM app.room_device WHERE room_id = '" + roomA + "'; DELETE FROM app.room WHERE id = '" + roomA
                + "';");
        assertThat(sql("SELECT count(*) FROM app.room_enrollment_code WHERE id = '" + code.id() + "';")).isEqualTo("0");
        assertThat(enroll(code.code(), keys.p256(), "E2")).isInstanceOf(EnrollmentRedemption.Outcome.Refused.class);
    }
}
