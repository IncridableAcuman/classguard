package uz.classguard.device.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.security.Signature;
import java.security.cert.X509Certificate;
import java.util.Base64;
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
import uz.classguard.platform.api.DeviceKeys;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Storage;
import uz.classguard.support.DeviceKeyMaterial;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/**
 * FR-AGENT-004 against PostgreSQL (device map 13.14): renewal, first use, refusals; FR-DEV-003/4 and AT-106 (device map
 * 5.19): a replaced key marks a suspected copy.
 */
class DeviceCredentialRenewalDatabaseTest {

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static AuditLog audit;
    private static DeviceCredentialRenewal renewal;
    private static DeviceHeartbeat heartbeat;
    private static DeviceKeyMaterial keys;
    private static OrganizationId org;

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        audit = TestAuditLogs.real();
        renewal = new DeviceCredentialRenewal(storage, new DeviceAgentIdentity(storage), audit, () -> false);
        heartbeat = new DeviceHeartbeat(storage, audit, () -> false);
        keys = new DeviceKeyMaterial(material.root());
        org = ((CreationResult.Created) TestOrganizations.creation(storage, audit)
                .create(new NewOrganization("Org renew", "renew", "owner@example.org", null),
                        new OperatorActor(UUID.randomUUID(), "Operator", null, "setup"))).organization();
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

    private static String fingerprint(DeviceKeyMaterial.Key key) {
        return DeviceKeys.fingerprint(key.certificate().getPublicKey());
    }

    private static UUID device(DeviceKeyMaterial.Key key, String state, String age) {
        UUID id = UUID.randomUUID();
        sql("INSERT INTO app.device (organization_id, id, name, os, state, ownership, created_at, suspected_copy,"
                + " revision" + ("active".equals(state) ? ", activated_at" : ", revoked_at") + ") VALUES ('"
                + org.value() + "', '" + id + "', 'PC-" + id.toString().substring(0, 4) + "', 'windows', '" + state
                + "', 'corporate', now() - interval '" + age + "', false, 1, now());"
                + " INSERT INTO app.device_credential (organization_id, id, device_id, fingerprint, key_protection,"
                + " started_at, ended_at, end_reason) VALUES ('" + org.value() + "', gen_random_uuid(), '" + id
                + "', '" + fingerprint(key) + "', 'file', now() - interval '" + age + "', "
                + ("revoked".equals(state) ? "now(), 'revoked'" : "NULL, NULL") + ");");
        return id;
    }

    private static String proof(DeviceKeyMaterial.Key signer, UUID device, DeviceKeyMaterial.Key old,
            DeviceKeyMaterial.Key fresh) throws Exception {
        Signature s = Signature.getInstance("SHA256withECDSA");
        s.initSign(signer.privateKey());
        s.update(DeviceCredentialRenewal.proofText(device, fingerprint(old), fingerprint(fresh))
                .getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encodeToString(s.sign());
    }

    private static DeviceCredentialRenewal.Outcome renew(DeviceKeyMaterial.Key old, DeviceKeyMaterial.Key fresh,
            String proof) {
        return renewal.renew(fresh.publicKeyBase64(), proof, "file", new X509Certificate[] {old.certificate()},
                "192.0.2.30", "r");
    }

    private static DeviceCredentialRenewal.Outcome confirm(DeviceKeyMaterial.Key key) {
        return renewal.confirm(new X509Certificate[] {key.certificate()}, "192.0.2.30", "r");
    }

    private static DeviceHeartbeat.Outcome beat(DeviceKeyMaterial.Key key) {
        return heartbeat.beat(new DeviceHeartbeat.Beat("0.1.0", "10.0.19045", null, null),
                new X509Certificate[] {key.certificate()}, "192.0.2.30", "r");
    }

    @Test
    void aRenewalKeepsTheOldKeyUntilTheNewOneIsUsedAndThenEndsIt() throws Exception {
        DeviceKeyMaterial.Key old = keys.p256();
        DeviceKeyMaterial.Key fresh = keys.p256();
        UUID id = device(old, "active", "40 days");

        DeviceCredentialRenewal.Outcome renewed = renew(old, fresh, proof(fresh, id, old, fresh));
        assertThat(renewed).isInstanceOf(DeviceCredentialRenewal.Outcome.Renewed.class);
        assertThat(((DeviceCredentialRenewal.Outcome.Renewed) renewed).fingerprint()).isEqualTo(fingerprint(fresh));
        // No gap: both keys work until the first use of the new one.
        assertThat(beat(old)).isInstanceOf(DeviceHeartbeat.Outcome.Accepted.class);

        assertThat(confirm(fresh)).isInstanceOf(DeviceCredentialRenewal.Outcome.Confirmed.class);
        assertThat(beat(old)).isInstanceOf(DeviceHeartbeat.Outcome.Refused.class);
        assertThat(beat(fresh)).isInstanceOf(DeviceHeartbeat.Outcome.Accepted.class);
        assertThat(sql("SELECT string_agg(coalesce(end_reason, 'open'), ',' ORDER BY started_at)"
                + " FROM app.device_credential WHERE device_id = '" + id + "';")).isEqualTo("renewed,open");
        assertThat(sql("SELECT string_agg(action, ',' ORDER BY position) FROM audit.organization_record"
                + " WHERE target_id = '" + id + "' AND action LIKE 'device.credential%';"))
                .isEqualTo("device.credential_requested,device.credential_renewed");
    }

    @Test
    void aYoungCredentialAFalseProofAndARevokedDeviceAreRefused() throws Exception {
        DeviceKeyMaterial.Key young = keys.p256();
        DeviceKeyMaterial.Key fresh = keys.p256();
        UUID youngId = device(young, "active", "10 days");
        assertThat(renew(young, fresh, proof(fresh, youngId, young, fresh)))
                .isInstanceOf(DeviceCredentialRenewal.Outcome.NotDue.class);

        DeviceKeyMaterial.Key old = keys.p256();
        UUID id = device(old, "active", "40 days");
        DeviceKeyMaterial.Key other = keys.p256();
        assertThat(renew(old, fresh, proof(other, id, old, fresh)))
                .isEqualTo(new DeviceCredentialRenewal.Outcome.Invalid("proof"));
        assertThat(renew(old, fresh, null)).isEqualTo(new DeviceCredentialRenewal.Outcome.Invalid("proof"));
        assertThat(renew(old, fresh, proof(fresh, UUID.randomUUID(), old, fresh)))
                .isEqualTo(new DeviceCredentialRenewal.Outcome.Invalid("proof"));
        assertThat(beat(old)).isInstanceOf(DeviceHeartbeat.Outcome.Accepted.class);

        DeviceKeyMaterial.Key revoked = keys.p256();
        UUID revokedId = device(revoked, "revoked", "40 days");
        assertThat(renew(revoked, fresh, proof(fresh, revokedId, revoked, fresh)))
                .isInstanceOf(DeviceCredentialRenewal.Outcome.Refused.class);
    }

    @Test
    void aSecondRequestReplacesAnUnconfirmedKeyAndAHeartbeatIsAFirstUse() throws Exception {
        DeviceKeyMaterial.Key old = keys.p256();
        DeviceKeyMaterial.Key lost = keys.p256();
        DeviceKeyMaterial.Key fresh = keys.p256();
        UUID id = device(old, "active", "40 days");
        assertThat(renew(old, lost, proof(lost, id, old, lost)))
                .isInstanceOf(DeviceCredentialRenewal.Outcome.Renewed.class);
        // The answer was lost: the agent asks again with its old key and another new key.
        assertThat(renew(old, fresh, proof(fresh, id, old, fresh)))
                .isInstanceOf(DeviceCredentialRenewal.Outcome.Renewed.class);
        assertThat(confirm(lost)).isInstanceOf(DeviceCredentialRenewal.Outcome.Refused.class);
        assertThat(confirm(old)).isInstanceOf(DeviceCredentialRenewal.Outcome.NotNewest.class);

        assertThat(beat(fresh)).isInstanceOf(DeviceHeartbeat.Outcome.Accepted.class);
        assertThat(beat(old)).isInstanceOf(DeviceHeartbeat.Outcome.Refused.class);
        assertThat(sql("SELECT string_agg(coalesce(end_reason, 'open'), ',' ORDER BY started_at, end_reason)"
                + " FROM app.device_credential WHERE device_id = '" + id + "';")).isEqualTo("renewed,replaced,open");
    }

    private static UUID renewedDevice(DeviceKeyMaterial.Key old, DeviceKeyMaterial.Key fresh) throws Exception {
        UUID id = device(old, "active", "40 days");
        assertThat(renew(old, fresh, proof(fresh, id, old, fresh)))
                .isInstanceOf(DeviceCredentialRenewal.Outcome.Renewed.class);
        assertThat(beat(fresh)).isInstanceOf(DeviceHeartbeat.Outcome.Accepted.class);
        return id;
    }

    @Test
    void aReplacedKeyMarksTheDeviceAsASuspectedCopyOnceAndIsStillRefused() throws Exception {
        // AT-106: the copy renews first; the real computer still has the earlier key.
        DeviceKeyMaterial.Key old = keys.p256();
        DeviceKeyMaterial.Key copy = keys.p256();
        UUID id = renewedDevice(old, copy);

        assertThat(beat(old)).isInstanceOf(DeviceHeartbeat.Outcome.Refused.class);
        assertThat(sql("SELECT suspected_copy FROM app.device WHERE id = '" + id + "';")).isEqualTo("t");
        assertThat(beat(old)).isInstanceOf(DeviceHeartbeat.Outcome.Refused.class);
        assertThat(sql("SELECT count(*) FROM audit.organization_record WHERE target_id = '" + id
                + "' AND action = 'device.suspected_copy';")).isEqualTo("1");
        assertThat(sql("SELECT details->>'reason' FROM audit.organization_record WHERE target_id = '" + id
                + "' AND action = 'device.suspected_copy';")).isEqualTo("replaced_key");
        assertThat(sql("SELECT count(*) FROM app.device_event WHERE device_id = '" + id
                + "' AND type = 'suspected_copy';")).isEqualTo("1");
        // The marked device keeps its heartbeat but gets no new rules (FR-DEV-003 alternative flow).
        assertThat(beat(copy)).isInstanceOf(DeviceHeartbeat.Outcome.Accepted.class);
    }

    @Test
    void anOldReplacedKeyAndAKeyOfARevokedDeviceAreOnlyRefusedAndRecorded() throws Exception {
        DeviceKeyMaterial.Key old = keys.p256();
        DeviceKeyMaterial.Key fresh = keys.p256();
        UUID id = renewedDevice(old, fresh);
        sql("UPDATE app.device_credential SET started_at = now() - interval '130 days', ended_at = now() - interval '91 days' WHERE device_id = '" + id
                + "' AND end_reason = 'renewed';");
        assertThat(beat(old)).isInstanceOf(DeviceHeartbeat.Outcome.Refused.class);
        assertThat(beat(old)).isInstanceOf(DeviceHeartbeat.Outcome.Refused.class);
        assertThat(sql("SELECT suspected_copy FROM app.device WHERE id = '" + id + "';")).isEqualTo("f");
        assertThat(sql("SELECT count(*) FROM app.device_event WHERE device_id = '" + id
                + "' AND type = 'replaced_key_refused';")).isEqualTo("1");

        DeviceKeyMaterial.Key revokedOld = keys.p256();
        DeviceKeyMaterial.Key revokedFresh = keys.p256();
        UUID revoked = renewedDevice(revokedOld, revokedFresh);
        sql("UPDATE app.device SET state = 'revoked', revoked_at = now() WHERE id = '" + revoked + "';"
                + " UPDATE app.device_credential SET ended_at = now(), end_reason = 'revoked' WHERE device_id = '"
                + revoked + "' AND ended_at IS NULL;");
        assertThat(beat(revokedOld)).isInstanceOf(DeviceHeartbeat.Outcome.Refused.class);
        assertThat(sql("SELECT suspected_copy FROM app.device WHERE id = '" + revoked + "';")).isEqualTo("f");
        assertThat(sql("SELECT count(*) FROM app.device_event WHERE device_id = '" + revoked
                + "' AND type = 'replaced_key_refused';")).isEqualTo("1");
        assertThat(sql("SELECT count(*) FROM audit.organization_record WHERE target_id = '" + revoked
                + "' AND action = 'device.suspected_copy';")).isEqualTo("0");
    }
}
