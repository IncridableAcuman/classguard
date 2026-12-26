package uz.classguard.enrollment.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.security.cert.X509Certificate;
import java.time.Clock;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.CountedKind;
import uz.classguard.audit.internal.TestAuditLogs;
import uz.classguard.device.internal.TestDeviceRegistrations;
import uz.classguard.organization.api.CreationResult;
import uz.classguard.organization.api.NewOrganization;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.organization.internal.TestOrganizations;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.SlidingWindowLimit;
import uz.classguard.platform.api.Storage;
import uz.classguard.support.DeviceKeyMaterial;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/**
 * Audit of {@code f6cf92a} against PostgreSQL, as the application account: a server clock that differs from the
 * database clock never refuses an enrollment (the insert policies of 0020 check the database time, and the stored
 * times are the database time), and address-limited attempts are written as one count, not one write per attempt.
 */
class EnrollmentClockAndLimitDatabaseTest {

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static AuditLog audit;
    private static DeviceKeyMaterial keys;

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        audit = TestAuditLogs.real();
        keys = new DeviceKeyMaterial(material.root());
    }

    @AfterAll
    static void stop() {
        testStorage.close();
        database.close();
        material.close();
    }

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    private static OrganizationId organization(String name) {
        OrganizationId org = ((CreationResult.Created) TestOrganizations.creation(storage, audit)
                .create(new NewOrganization("Org " + name, name, "owner@example.org", null),
                        new OperatorActor(UUID.randomUUID(), "Operator", null, "setup"))).organization();
        sql("INSERT INTO app.user_account (organization_id, id, email, name, role, state, password_hash, created_at,"
                + " revision) VALUES ('" + org.value() + "', gen_random_uuid(), 'admin@example.org', 'Admin',"
                + " 'it_administrator', 'active', chr(36) || 'argon2id' || chr(36) || 'v=19', now(), 1);");
        return org;
    }

    /** An open token created an hour ago (a token's times come from the server clock, as its use does). */
    private static String token(OrganizationId org) {
        String value = TokenSecrets.newValue();
        sql("INSERT INTO app.enrollment_token (organization_id, id, token_hash, label, state, created_at, created_by,"
                + " created_by_name, expires_at) SELECT organization_id, gen_random_uuid(), '" + TokenSecrets.hash(value)
                + "', 'Lab', 'open', now() - interval '1 hour', id, 'Admin', now() + interval '23 hours'"
                + " FROM app.user_account WHERE organization_id = '" + org.value()
                + "' AND email = 'admin@example.org';");
        return value;
    }

    private static EnrollmentRedemption redemption(Clock clock) {
        return new EnrollmentRedemption(storage, audit, () -> false, TestDeviceRegistrations.real(audit),
                new SlidingWindowLimit(EnrollmentRedemption.FAILURES, EnrollmentRedemption.FAILURE_WINDOW, 1_000,
                        clock), clock);
    }

    private static EnrollmentRedemption.Outcome redeem(EnrollmentRedemption redemption, String token,
            DeviceKeyMaterial.Key key, String name) {
        return redemption.redeem(new EnrollmentRedemption.Request(token, key.publicKeyBase64(), name, "linux", "24.04",
                "1.0.0", "file"), new X509Certificate[] {key.certificate()}, "192.0.2.80", "r-clock");
    }

    @Test
    void aServerClockAwayFromTheDatabaseClockStillEnrollsWithTheDatabaseTime() {
        OrganizationId org = organization("clock-skew");
        for (Duration skew : new Duration[] {Duration.ofMinutes(-30), Duration.ofMinutes(10)}) {
            DeviceKeyMaterial.Key key = keys.p256();
            String name = "Skew-PC" + skew.toMinutes();
            EnrollmentRedemption.Outcome outcome = redeem(redemption(Clock.offset(Clock.systemUTC(), skew)),
                    token(org), key, name);

            assertThat(outcome).as("server clock %s", skew).isInstanceOf(EnrollmentRedemption.Outcome.Enrolled.class);
            EnrollmentRedemption.Outcome.Enrolled enrolled = (EnrollmentRedemption.Outcome.Enrolled) outcome;
            // Device creation and credential start are the database time of the transaction; the answer's end is
            // exactly 2160 hours after the stored start.
            assertThat(sql("SELECT (abs(extract(epoch FROM now() - d.created_at)) < 60) || '|'"
                    + " || (c.started_at = d.created_at) || '|'"
                    + " || (c.started_at + interval '2160 hours' = '" + enrolled.expiresAt() + "'::timestamptz)"
                    + " FROM app.device d JOIN app.device_credential c ON c.device_id = d.id WHERE d.id = '"
                    + enrolled.deviceId() + "';")).isEqualTo("true|true|true");
        }
    }

    @Test
    void addressLimitedAttemptsAreWrittenAsOneCount() {
        sql("TRUNCATE app.platform_audit_window;");
        LimitedAttempts attempts = LimitedAttempts.manual(storage, audit);
        for (int i = 0; i < 25; i++) {
            attempts.count();
        }
        assertThat(sql("SELECT count(*) FROM app.platform_audit_window;")).isEqualTo("0");
        assertThat(attempts.pending()).isEqualTo(25);

        assertThat(attempts.write()).isEqualTo(25);
        assertThat(attempts.pending()).isZero();
        assertThat(attempts.write()).isZero();
        attempts.count();
        attempts.close();
        assertThat(sql("SELECT sum(enrollment_refused) || '|' || bool_or(overflow) FROM app.platform_audit_window;"))
                .isEqualTo("26|false");
    }

    @Test
    void aCountOfManyEventsStopsAtTheHighestValueAndMarksTheWindow() {
        sql("TRUNCATE app.platform_audit_window;");
        storage.inPlatform(Access.READ_WRITE, s -> {
            audit.count(s, CountedKind.ENROLLMENT_REFUSED, null, 3);
            return null;
        });
        assertThat(sql("SELECT enrollment_refused || '|' || overflow FROM app.platform_audit_window;"))
                .isEqualTo("3|false");
        sql("UPDATE app.platform_audit_window SET enrollment_refused = 2147483645;");
        storage.inPlatform(Access.READ_WRITE, s -> {
            audit.count(s, CountedKind.ENROLLMENT_REFUSED, null, 2);
            return null;
        });
        assertThat(sql("SELECT enrollment_refused || '|' || overflow FROM app.platform_audit_window;"))
                .isEqualTo("2147483647|false");
        storage.inPlatform(Access.READ_WRITE, s -> {
            audit.count(s, CountedKind.ENROLLMENT_REFUSED, null, 5);
            return null;
        });
        assertThat(sql("SELECT enrollment_refused || '|' || overflow FROM app.platform_audit_window;"))
                .isEqualTo("2147483647|true");
    }
}
