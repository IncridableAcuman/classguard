package uz.classguard.enrollment.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.security.cert.X509Certificate;
import java.time.Clock;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.internal.TestAuditLogs;
import uz.classguard.device.internal.TestDeviceRegistrations;
import uz.classguard.organization.api.CreationResult;
import uz.classguard.organization.api.NewOrganization;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.organization.internal.TestOrganizations;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.DeviceKeys;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.SlidingWindowLimit;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageException;
import uz.classguard.support.DeviceKeyMaterial;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/**
 * Redemption against PostgreSQL with the real audit log and device registration, as the application account with its
 * row rules (M4-1; plan §5, §7, §8; FR-DEV-002, AC-05.3, PA-11, D-160). Nothing is mocked; the mock tests of
 * {@code EnrollmentRedemptionTest} cover the order of the decisions, this test what the database keeps.
 */
class EnrollmentRedemptionDatabaseTest {

    private static final String ADDRESS = "192.0.2.10";
    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static AuditLog audit;
    private static EnrollmentRedemption redemption;
    private static DeviceKeyMaterial keys;
    private static OrganizationId a;
    private static OrganizationId b;

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        audit = TestAuditLogs.real();
        redemption = new EnrollmentRedemption(storage, audit, () -> false, TestDeviceRegistrations.real(audit),
                new SlidingWindowLimit(EnrollmentRedemption.FAILURES, EnrollmentRedemption.FAILURE_WINDOW, 1_000,
                        Clock.systemUTC()), Clock.systemUTC());
        keys = new DeviceKeyMaterial(material.root());
        a = organization("redeem-a");
        b = organization("redeem-b");
    }

    @AfterAll
    static void stop() {
        testStorage.close();
        database.close();
        material.close();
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

    /** A new open token of the organization; returns its value (only its hash is stored). */
    private static String token(OrganizationId org, String state) {
        String value = TokenSecrets.newValue();
        sql("INSERT INTO app.enrollment_token (organization_id, id, token_hash, label, state, created_at, created_by,"
                + " created_by_name, expires_at" + ("cancelled".equals(state) ? ", cancelled_at, cancelled_by_name" : "") + ")"
                + " SELECT organization_id, gen_random_uuid(), '" + TokenSecrets.hash(value) + "', 'Lab', '" + state
                + "', now(), id, 'Admin', now() + interval '24 hours'" + ("cancelled".equals(state) ? ", now(), 'Admin'" : "")
                + " FROM app.user_account WHERE organization_id = '" + org.value() + "' AND email = 'admin@example.org';");
        return value;
    }

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    private static EnrollmentRedemption.Outcome redeem(String token, DeviceKeyMaterial.Key key, String name,
            String address) {
        return redemption.redeem(new EnrollmentRedemption.Request(token, key.publicKeyBase64(), name, "linux", "24.04",
                "1.0.0", "file"), new X509Certificate[] {key.certificate()}, address, "r-db");
    }

    private static String tokenState(String value) {
        return sql("SELECT state || '|' || (device_id IS NOT NULL) FROM app.enrollment_token WHERE token_hash = '"
                + TokenSecrets.hash(value) + "';");
    }

    private static long records(OrganizationId org, String action) {
        return Long.parseLong(sql("SELECT count(*) FROM audit.organization_record WHERE organization_id = '"
                + org.value() + "' AND action = '" + action + "';"));
    }

    @Test
    void anEnrollmentStoresAPendingDeviceItsCredentialTheTokenUseAndTheRecordsAndARepeatOnlyAnswers() {
        DeviceKeyMaterial.Key key = keys.p256();
        String value = token(a, "open");

        EnrollmentRedemption.Outcome first = redeem(value, key, "Lab-PC-1", ADDRESS);

        assertThat(first).isInstanceOf(EnrollmentRedemption.Outcome.Enrolled.class);
        EnrollmentRedemption.Outcome.Enrolled enrolled = (EnrollmentRedemption.Outcome.Enrolled) first;
        assertThat(enrolled.repeated()).isFalse();
        assertThat(enrolled.fingerprint()).isEqualTo(DeviceKeys.fingerprint(key.certificate().getPublicKey()));
        assertThat(sql("SELECT d.organization_id || '|' || d.state || '|' || d.ownership || '|' || d.suspected_copy"
                + " || '|' || c.fingerprint || '|' || c.key_protection || '|' || (c.ended_at IS NULL)"
                + " || '|' || (c.started_at + interval '90 days' = '" + enrolled.expiresAt() + "'::timestamptz)"
                + " FROM app.device d JOIN app.device_credential c ON c.organization_id = d.organization_id"
                + " AND c.device_id = d.id WHERE d.id = '" + enrolled.deviceId() + "';"))
                .isEqualTo(a.value() + "|pending|corporate|false|" + enrolled.fingerprint() + "|file|true|true");
        assertThat(tokenState(value)).isEqualTo("used|true");
        assertThat(records(a, "device.enrolled")).isEqualTo(1);
        assertThat(records(a, "enrollment.token_used")).isEqualTo(1);
        long allRecords = Long.parseLong(sql("SELECT count(*) FROM audit.organization_record WHERE organization_id = '"
                + a.value() + "';"));

        // FR-DEV-002/4, PA-11: the same token and key again gives the same device, nothing new is stored (D-160
        // proposal: no audit record for a repeat).
        EnrollmentRedemption.Outcome again = redeem(value, key, "Lab-PC-1", ADDRESS);
        assertThat(again).isEqualTo(new EnrollmentRedemption.Outcome.Enrolled(enrolled.deviceId(),
                enrolled.fingerprint(), enrolled.expiresAt(), true));
        assertThat(sql("SELECT count(*) FROM app.device WHERE organization_id = '" + a.value() + "';")).isEqualTo("1");
        assertThat(sql("SELECT count(*) FROM audit.organization_record WHERE organization_id = '" + a.value() + "';"))
                .isEqualTo(Long.toString(allRecords));

        // FR-DEV-002/5: the same token with another key is refused and recorded.
        assertThat(redeem(value, keys.p256(), "Other", ADDRESS)).isInstanceOf(EnrollmentRedemption.Outcome.Refused.class);
        assertThat(sql("SELECT details->>'reason' FROM audit.organization_record WHERE organization_id = '"
                + a.value() + "' AND action = 'enrollment.refused' ORDER BY position DESC LIMIT 1;")).isEqualTo("used");
    }

    /** AC-05.3 without a lookup across organizations (plan §5): the unique fingerprint refuses, the token stays open. */
    @Test
    void aKeyThatIsAlreadyACredentialInAnotherOrganizationIsRefusedAndTheTokenStaysOpen() {
        DeviceKeyMaterial.Key key = keys.p256();
        assertThat(redeem(token(a, "open"), key, "First", "192.0.2.20"))
                .isInstanceOf(EnrollmentRedemption.Outcome.Enrolled.class);
        String other = token(b, "open");
        long devicesOfB = Long.parseLong(sql("SELECT count(*) FROM app.device WHERE organization_id = '" + b.value()
                + "';"));

        assertThat(redeem(other, key, "Second", "192.0.2.20")).isInstanceOf(EnrollmentRedemption.Outcome.Refused.class);

        assertThat(tokenState(other)).isEqualTo("open|false");
        assertThat(sql("SELECT count(*) FROM app.device WHERE organization_id = '" + b.value() + "';"))
                .isEqualTo(Long.toString(devicesOfB));
        assertThat(sql("SELECT details->>'reason' FROM audit.organization_record WHERE organization_id = '"
                + b.value() + "' AND action = 'enrollment.refused' ORDER BY position DESC LIMIT 1;"))
                .isEqualTo("key_in_use");
        // Organization A's log says nothing about organization B's attempt.
        assertThat(sql("SELECT count(*) FROM audit.organization_record WHERE organization_id = '" + a.value()
                + "' AND details->>'reason' = 'key_in_use';")).isEqualTo("0");
    }

    /** Plan §5 item 3: the restrictive insert rules hold whatever the application sends. */
    @Test
    void theApplicationAccountCanInsertOnlyPendingDevicesAndNewCredentials() {
        assertThatThrownBy(() -> storage.inOrganization(a, Access.READ_WRITE, s -> s.update(
                "INSERT INTO app.device (organization_id, id, name, os, state, ownership, created_at, activated_at,"
                        + " suspected_copy, revision) VALUES (?, gen_random_uuid(), 'X', 'linux', 'active', 'corporate',"
                        + " now(), now(), false, 1)", a))).isInstanceOf(StorageException.NotPermitted.class);
        UUID device = UUID.randomUUID();
        storage.inOrganization(a, Access.READ_WRITE, s -> s.update("INSERT INTO app.device (organization_id, id, name,"
                + " os, state, ownership, created_at, suspected_copy, revision) VALUES (?, ?, 'Y', 'linux', 'pending',"
                + " 'corporate', now(), false, 1)", a, device));
        assertThatThrownBy(() -> storage.inOrganization(a, Access.READ_WRITE, s -> s.update(
                "INSERT INTO app.device_credential (organization_id, id, device_id, fingerprint, started_at, ended_at,"
                        + " end_reason) VALUES (?, gen_random_uuid(), ?, ?, now(), now(), 'revoked')", a, device,
                "b".repeat(64)))).isInstanceOf(StorageException.NotPermitted.class);
        assertThatThrownBy(() -> storage.inOrganization(a, Access.READ_WRITE, s -> s.update(
                "INSERT INTO app.device_credential (organization_id, id, device_id, fingerprint, started_at,"
                        + " first_used_at) VALUES (?, gen_random_uuid(), ?, ?, now(), now())", a, device,
                "c".repeat(64)))).isInstanceOf(StorageException.NotPermitted.class);
        // Audit 2026-12-26: a backdated credential (already expired) or device is refused as well.
        assertThatThrownBy(() -> storage.inOrganization(a, Access.READ_WRITE, s -> s.update(
                "INSERT INTO app.device_credential (organization_id, id, device_id, fingerprint, started_at)"
                        + " VALUES (?, gen_random_uuid(), ?, ?, now() - interval '100 days')", a, device,
                "d".repeat(64)))).isInstanceOf(StorageException.NotPermitted.class);
        assertThatThrownBy(() -> storage.inOrganization(a, Access.READ_WRITE, s -> s.update(
                "INSERT INTO app.device (organization_id, id, name, os, state, ownership, created_at,"
                        + " suspected_copy, revision) VALUES (?, gen_random_uuid(), 'Z', 'linux', 'pending',"
                        + " 'corporate', now() - interval '1 day', false, 1)", a)))
                .isInstanceOf(StorageException.NotPermitted.class);
        storage.inOrganization(a, Access.READ_WRITE, s -> s.update("INSERT INTO app.device_credential"
                + " (organization_id, id, device_id, fingerprint, started_at) VALUES (?, gen_random_uuid(), ?, ?, now())",
                a, device, "e".repeat(64)));
    }

    /** D-160, FR-AUD-004/1-2: 200 single refusal records per hour and log, then the own counter (not sign-in's). */
    @Test
    void refusalsAboveTheLimitOfSingleRecordsAreCountedInTheirOwnColumn() {
        OrganizationId c = organization("redeem-c");
        String cancelled = token(c, "cancelled");
        DeviceKeyMaterial.Key key = keys.p256();
        int limit = EnrollmentRedemption.RECORDS_PER_HOUR;
        for (int i = 0; i < limit + 2; i++) {
            // A new address for each attempt: the network limit (10 per address) is not what is tested here.
            assertThat(redeem(cancelled, key, "PC", "198.51." + (i / 250) + "." + (i % 250 + 1)))
                    .isInstanceOf(EnrollmentRedemption.Outcome.Refused.class);
        }
        assertThat(records(c, "enrollment.refused")).isEqualTo(limit);
        assertThat(sql("SELECT sum(enrollment_refused) || '|' || sum(over_limit) FROM app.organization_audit_window"
                + " WHERE organization_id = '" + c.value() + "';")).isEqualTo("2|0");
    }

    @Test
    void theNetworkLimitRefusesTheEleventhFailureWithAWaitingTime() {
        String unknown = "Z".repeat(43);
        DeviceKeyMaterial.Key key = keys.p256();
        for (int i = 0; i < EnrollmentRedemption.FAILURES; i++) {
            assertThat(redeem(unknown, key, "PC", "203.0.113.7")).isInstanceOf(EnrollmentRedemption.Outcome.Refused.class);
        }
        EnrollmentRedemption.Outcome limited = redeem(token(a, "open"), key, "PC", "203.0.113.7");
        assertThat(limited).isInstanceOf(EnrollmentRedemption.Outcome.Limited.class);
        assertThat(((EnrollmentRedemption.Outcome.Limited) limited).waitingTime())
                .isPositive().isLessThanOrEqualTo(Duration.ofMinutes(15));
    }
}
