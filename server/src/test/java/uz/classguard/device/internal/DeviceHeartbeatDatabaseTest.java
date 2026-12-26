package uz.classguard.device.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.security.cert.X509Certificate;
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
 * The heartbeat against PostgreSQL as the application account with its row rules and the lookup function of change
 * file 0023 (classroom track C-5a; FR-MON-001, FR-DEV-002 step 4, FR-AGENT-003, FR-AGENT-004, D-157, D-173, D-174).
 */
class DeviceHeartbeatDatabaseTest {

    private static final String ADDRESS = "192.0.2.20";
    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static AuditLog audit;
    private static DeviceHeartbeat heartbeat;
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
        heartbeat = new DeviceHeartbeat(storage, audit, () -> false);
        keys = new DeviceKeyMaterial(material.root());
        a = organization("beat-a");
        b = organization("beat-b");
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

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    /** A device in the given state with the key as its credential, started {@code age} ago. */
    private static UUID device(OrganizationId org, DeviceKeyMaterial.Key key, String state, String age) {
        UUID id = UUID.randomUUID();
        String fingerprint = DeviceKeys.fingerprint(key.certificate().getPublicKey());
        String lifecycle = switch (state) {
            case "active" -> ", activated_at";
            case "revoked" -> ", revoked_at";
            default -> "";
        };
        sql("INSERT INTO app.device (organization_id, id, name, os, state, ownership, created_at, suspected_copy,"
                + " revision" + lifecycle + ") VALUES ('" + org.value() + "', '" + id + "', 'PC-" + id.toString()
                .substring(0, 4) + "', 'windows', '" + state + "', 'corporate', now() - interval '" + age + "', false,"
                + " 1" + (lifecycle.isEmpty() ? "" : ", now()") + ");"
                + " INSERT INTO app.device_credential (organization_id, id, device_id, fingerprint, key_protection,"
                + " started_at) VALUES ('" + org.value() + "', gen_random_uuid(), '" + id + "', '" + fingerprint
                + "', 'file', now() - interval '" + age + "');");
        return id;
    }

    private static DeviceHeartbeat.Outcome beat(DeviceKeyMaterial.Key key, String account, Boolean admin) {
        return heartbeat.beat(new DeviceHeartbeat.Beat("0.1.0", "10.0.19045", account, admin),
                new X509Certificate[] {key.certificate()}, ADDRESS, "r-beat");
    }

    private static long records(OrganizationId org, String action) {
        return Long.parseLong(sql("SELECT count(*) FROM audit.organization_record WHERE organization_id = '"
                + org.value() + "' AND action = '" + action + "';"));
    }

    @Test
    void theFirstHeartbeatActivatesAPendingDeviceAndLaterOnesOnlyKeepTheLatestContactAndAccount() {
        DeviceKeyMaterial.Key key = keys.p256();
        UUID id = device(a, key, "pending", "1 minute");

        DeviceHeartbeat.Outcome first = beat(key, "PC12\\student", false);

        assertThat(first).isInstanceOf(DeviceHeartbeat.Outcome.Accepted.class);
        DeviceHeartbeat.Outcome.Accepted accepted = (DeviceHeartbeat.Outcome.Accepted) first;
        assertThat(accepted.activated()).isTrue();
        assertThat(accepted.deviceId()).isEqualTo(id);
        assertThat(accepted.interval()).isEqualTo(DeviceHeartbeat.INTERVAL);
        assertThat(sql("SELECT d.state || '|' || (d.activated_at = d.last_seen_at) || '|' || d.agent_version || '|'"
                + " || d.os_version || '|' || d.session_account || '|' || d.session_account_admin || '|' || d.revision"
                + " || '|' || (c.first_used_at = d.last_seen_at) || '|' || (d.last_seen_at = '" + accepted.serverTime()
                + "'::timestamptz) FROM app.device d JOIN app.device_credential c ON c.organization_id ="
                + " d.organization_id AND c.device_id = d.id WHERE d.id = '" + id + "';"))
                .isEqualTo("active|true|0.1.0|10.0.19045|PC12\\student|false|2|true|true");
        assertThat(records(a, "device.activated")).isEqualTo(1);
        assertThat(sql("SELECT count(*) FROM app.device_event WHERE device_id = '" + id + "' AND type = 'activated';"))
                .isEqualTo("1");

        // A later heartbeat: no new record or history entry, the first use stays, the account is the latest value
        // (nobody signed in: empty, D-174).
        String firstUse = sql("SELECT first_used_at FROM app.device_credential WHERE device_id = '" + id + "';");
        DeviceHeartbeat.Outcome second = beat(key, null, null);
        assertThat(((DeviceHeartbeat.Outcome.Accepted) second).activated()).isFalse();
        assertThat(sql("SELECT state || '|' || coalesce(session_account, '-') || '|'"
                + " || coalesce(session_account_admin::text, '-') || '|' || revision FROM app.device WHERE id = '"
                + id + "';")).isEqualTo("active|-|-|2");
        assertThat(records(a, "device.activated")).isEqualTo(1);
        assertThat(sql("SELECT first_used_at FROM app.device_credential WHERE device_id = '" + id + "';"))
                .isEqualTo(firstUse);

        // D-173: an administrator account is reported as such.
        beat(key, "PC12\\teacher", true);
        assertThat(sql("SELECT session_account || '|' || session_account_admin FROM app.device WHERE id = '" + id
                + "';")).isEqualTo("PC12\\teacher|true");
    }

    @Test
    void onlyTheProvenKeyOfALiveDeviceWithAValidCredentialIsAccepted() {
        // No key in the connection; a key that is nobody's credential.
        assertThat(heartbeat.beat(new DeviceHeartbeat.Beat("0.1.0", null, null, null), null, ADDRESS, "r"))
                .isEqualTo(new DeviceHeartbeat.Outcome.Refused());
        assertThat(beat(keys.p256(), null, null)).isEqualTo(new DeviceHeartbeat.Outcome.Refused());

        // A revoked device; a credential older than 90 days (FR-AGENT-004); an ended credential.
        DeviceKeyMaterial.Key revoked = keys.p256();
        UUID revokedId = device(a, revoked, "revoked", "1 day");
        assertThat(beat(revoked, null, null)).isEqualTo(new DeviceHeartbeat.Outcome.Refused());
        DeviceKeyMaterial.Key old = keys.p256();
        device(a, old, "active", "91 days");
        assertThat(beat(old, null, null)).isEqualTo(new DeviceHeartbeat.Outcome.Refused());
        DeviceKeyMaterial.Key ended = keys.p256();
        UUID endedId = device(a, ended, "active", "1 day");
        sql("UPDATE app.device_credential SET ended_at = now(), end_reason = 'replaced' WHERE device_id = '" + endedId
                + "';");
        assertThat(beat(ended, null, null)).isEqualTo(new DeviceHeartbeat.Outcome.Refused());
        assertThat(sql("SELECT count(*) FROM app.device WHERE id IN ('" + revokedId + "', '" + endedId
                + "') AND last_seen_at IS NOT NULL;")).isEqualTo("0");
    }

    @Test
    void aKeyReachesOnlyItsOwnOrganizationsDeviceAndASuspendedOrganizationIsRefused() {
        DeviceKeyMaterial.Key keyA = keys.p256();
        DeviceKeyMaterial.Key keyB = keys.p256();
        UUID deviceA = device(a, keyA, "active", "1 day");
        UUID deviceB = device(b, keyB, "active", "1 day");

        DeviceHeartbeat.Outcome outcome = beat(keyB, "B\\user", false);

        assertThat(((DeviceHeartbeat.Outcome.Accepted) outcome).deviceId()).isEqualTo(deviceB);
        assertThat(sql("SELECT coalesce(session_account, '-') FROM app.device WHERE id = '" + deviceA + "';"))
                .isEqualTo("-");

        sql("UPDATE app.organization SET state = 'suspended' WHERE id = '" + b.value() + "';");
        try {
            assertThat(beat(keyB, null, null)).isEqualTo(new DeviceHeartbeat.Outcome.Suspended());
            assertThat(sql("SELECT session_account FROM app.device WHERE id = '" + deviceB + "';"))
                    .isEqualTo("B\\user");
        } finally {
            sql("UPDATE app.organization SET state = 'active' WHERE id = '" + b.value() + "';");
        }
    }

    @Test
    void reportedValuesAreChecked() {
        DeviceKeyMaterial.Key key = keys.p256();
        device(a, key, "active", "1 day");
        X509Certificate[] chain = {key.certificate()};
        assertThat(heartbeat.beat(new DeviceHeartbeat.Beat(null, null, null, null), chain, ADDRESS, "r"))
                .isEqualTo(new DeviceHeartbeat.Outcome.Invalid("agentVersion"));
        assertThat(heartbeat.beat(new DeviceHeartbeat.Beat("0.1.0", null, "PC\\x", null), chain, ADDRESS, "r"))
                .isEqualTo(new DeviceHeartbeat.Outcome.Invalid("sessionAccountAdmin"));
        assertThat(heartbeat.beat(new DeviceHeartbeat.Beat("0.1.0", null, "a\nb", false), chain, ADDRESS, "r"))
                .isEqualTo(new DeviceHeartbeat.Outcome.Invalid("sessionAccount"));
        assertThat(heartbeat.beat(new DeviceHeartbeat.Beat("0.1.0", null, "x".repeat(257), false), chain, ADDRESS,
                "r")).isEqualTo(new DeviceHeartbeat.Outcome.Invalid("sessionAccount"));
        assertThat(heartbeat.beat(new DeviceHeartbeat.Beat("0.1.0", null, "  ", true), chain, ADDRESS, "r"))
                .isInstanceOf(DeviceHeartbeat.Outcome.Accepted.class);
    }

    private static final String CURRENT = "a".repeat(64);

    /** C-6: the applied checksum is stored, policyChanged says when it differs, agent events become history. */
    @Test
    void theAppliedRulesAreStoredPolicyChangedComparesAndEventsBecomeHistory() {
        DeviceHeartbeat withRules = new DeviceHeartbeat(storage, audit, () -> false,
                (session, org, id) -> java.util.Optional.of(CURRENT));
        DeviceKeyMaterial.Key key = keys.p256();
        UUID id = device(a, key, "active", "1 day");
        java.util.function.Function<DeviceHeartbeat.Beat, DeviceHeartbeat.Outcome> send = b -> withRules.beat(b,
                new X509Certificate[] {key.certificate()}, ADDRESS, "r-c6");
        DeviceHeartbeat.Outcome.Accepted none = (DeviceHeartbeat.Outcome.Accepted) send.apply(
                new DeviceHeartbeat.Beat("0.1.0", null, null, null, null, java.util.List.of()));
        assertThat(none.policyChanged()).isTrue();
        assertThat(sql("SELECT coalesce(applied_rules_checksum, '-') FROM app.device WHERE id = '" + id + "';"))
                .isEqualTo("-");

        DeviceHeartbeat.Outcome.Accepted old = (DeviceHeartbeat.Outcome.Accepted) send.apply(
                new DeviceHeartbeat.Beat("0.1.0", null, null, null, "b".repeat(64), java.util.List.of()));
        assertThat(old.policyChanged()).isTrue();
        DeviceHeartbeat.Outcome.Accepted current = (DeviceHeartbeat.Outcome.Accepted) send.apply(
                new DeviceHeartbeat.Beat("0.1.0", null, null, null, CURRENT, java.util.List.of()));
        assertThat(current.policyChanged()).isFalse();
        String at = sql("SELECT applied_rules_at FROM app.device WHERE id = '" + id + "';");
        send.apply(new DeviceHeartbeat.Beat("0.1.0", null, null, null, CURRENT, java.util.List.of()));
        assertThat(sql("SELECT applied_rules_checksum || ' ' || applied_rules_at FROM app.device WHERE id = '" + id
                + "';")).isEqualTo(CURRENT + " " + at);
        // No checksum reported (for example right after a restart): the stored one stays.
        send.apply(new DeviceHeartbeat.Beat("0.1.0", null, null, null, null, java.util.List.of()));
        assertThat(sql("SELECT applied_rules_checksum FROM app.device WHERE id = '" + id + "';")).isEqualTo(CURRENT);

        send.apply(new DeviceHeartbeat.Beat("0.1.0", null, null, null, CURRENT, java.util.List.of(
                new DeviceHeartbeat.Event("browsers_stopped", java.util.List.of("opera.exe", "brave.exe"), null),
                new DeviceHeartbeat.Event("rules_refused", null, "older"),
                new DeviceHeartbeat.Event("policies_failed", null, null))));
        assertThat(sql("SELECT string_agg(type || ': ' || summary, ' | ' ORDER BY type) FROM app.device_event"
                + " WHERE device_id = '" + id + "' AND type <> 'activated';")).isEqualTo(
                "browsers_stopped: Other browsers stopped while website rules are active: brave.exe, opera.exe. | "
                + "policies_failed: The computer could not write the browser policies; it will try again. | "
                + "rules_refused: The computer refused new website rules: they are older than the rules applied.");
    }

    @Test
    void badChecksumsAndEventsAreRefusedAndTooManyEventsAreDropped() {
        DeviceKeyMaterial.Key key = keys.p256();
        UUID id = device(a, key, "active", "1 day");
        java.util.function.Function<DeviceHeartbeat.Beat, DeviceHeartbeat.Outcome> send = b -> heartbeat.beat(b,
                new X509Certificate[] {key.certificate()}, ADDRESS, "r-c6");
        assertThat(send.apply(new DeviceHeartbeat.Beat("0.1.0", null, null, null, "ABC", java.util.List.of())))
                .isEqualTo(new DeviceHeartbeat.Outcome.Invalid("policyChecksum"));
        for (DeviceHeartbeat.Event bad : new DeviceHeartbeat.Event[] {
            new DeviceHeartbeat.Event("anything", null, null),
            new DeviceHeartbeat.Event("browsers_stopped", java.util.List.of(), null),
            new DeviceHeartbeat.Event("browsers_stopped", java.util.List.of("evil\nline"), null),
            new DeviceHeartbeat.Event("rules_refused", null, "because"),
            null}) {
            assertThat(send.apply(new DeviceHeartbeat.Beat("0.1.0", null, null, null, null,
                    java.util.Arrays.asList(bad)))).as(String.valueOf(bad))
                    .isEqualTo(new DeviceHeartbeat.Outcome.Invalid("events[1]"));
        }
        java.util.List<DeviceHeartbeat.Event> eleven = java.util.Collections.nCopies(11,
                new DeviceHeartbeat.Event("policies_failed", null, null));
        assertThat(send.apply(new DeviceHeartbeat.Beat("0.1.0", null, null, null, null, eleven)))
                .isEqualTo(new DeviceHeartbeat.Outcome.Invalid("events"));
        // Without a rules module the answer never says policyChanged.
        assertThat(((DeviceHeartbeat.Outcome.Accepted) send.apply(new DeviceHeartbeat.Beat("0.1.0", null, null, null,
                null, java.util.List.of()))).policyChanged()).isFalse();

        sql("INSERT INTO app.device_event (organization_id, id, device_id, occurred_at, type, summary)"
                + " SELECT '" + a.value() + "', gen_random_uuid(), '" + id + "', now(), 'policies_failed', 'x'"
                + " FROM generate_series(1, " + (DeviceHeartbeat.MAX_EVENTS_PER_HOUR - 1) + ");");
        send.apply(new DeviceHeartbeat.Beat("0.1.0", null, null, null, null, java.util.Collections.nCopies(3,
                new DeviceHeartbeat.Event("policies_failed", null, null))));
        assertThat(sql("SELECT count(*) FROM app.device_event WHERE device_id = '" + id
                + "' AND type = 'policies_failed';")).isEqualTo(String.valueOf(DeviceHeartbeat.MAX_EVENTS_PER_HOUR));
    }

    private static DeviceHeartbeat.Outcome counted(DeviceKeyMaterial.Key key, long counter, String start) {
        return heartbeat.beat(new DeviceHeartbeat.Beat("0.1.0", null, null, null, null, java.util.List.of(), counter,
                start), new X509Certificate[] {key.certificate()}, ADDRESS, "r-copy");
    }

    @Test
    void aCounterThatGoesBackMarksTheDeviceAsASuspectedCopyOnce() {
        DeviceKeyMaterial.Key key = keys.p256();
        UUID id = device(a, key, "active", "1 minute");
        DeviceHeartbeat withRules = new DeviceHeartbeat(storage, audit, () -> false, (s, o, d) ->
                java.util.Optional.of("f".repeat(64)));

        // A rising counter, also across a restart (new start identifier): nothing is marked.
        counted(key, 1001, "start-a");
        counted(key, 1002, "start-a");
        assertThat(counted(key, 2001, "start-b")).isInstanceOf(DeviceHeartbeat.Outcome.Accepted.class);
        assertThat(sql("SELECT suspected_copy || '|' || heartbeat_counter || '|' || heartbeat_start_id"
                + " FROM app.device WHERE id = '" + id + "';")).isEqualTo("false|2001|start-b");

        // A second computer with the same disk state counts from the same place: marked, the heartbeat is accepted.
        DeviceHeartbeat.Outcome copy = withRules.beat(new DeviceHeartbeat.Beat("0.1.0", null, null, null, null,
                java.util.List.of(), 1003L, "start-c"), new X509Certificate[] {key.certificate()}, ADDRESS, "r-copy");
        assertThat(copy).isInstanceOf(DeviceHeartbeat.Outcome.Accepted.class);
        // A suspected copy never hears policyChanged, although its rules differ.
        assertThat(((DeviceHeartbeat.Outcome.Accepted) copy).policyChanged()).isFalse();
        assertThat(sql("SELECT suspected_copy || '|' || heartbeat_counter || '|' || revision FROM app.device"
                + " WHERE id = '" + id + "';")).isEqualTo("true|2001|2");
        assertThat(records(a, "device.suspected_copy")).isEqualTo(1);
        assertThat(sql("SELECT summary FROM app.device_event WHERE device_id = '" + id
                + "' AND type = 'suspected_copy';")).startsWith("Suspected copy: the heartbeat counter went back"
                + " (1003 after 2001).");

        // Further contradictions write nothing more.
        counted(key, 5, "start-c");
        assertThat(records(a, "device.suspected_copy")).isEqualTo(1);
        assertThat(sql("SELECT count(*) FROM app.device_event WHERE device_id = '" + id
                + "' AND type = 'suspected_copy';")).isEqualTo("1");
    }

    @Test
    void anOlderAgentWithoutACounterIsNotComparedAndHalfAPairIsRefused() {
        DeviceKeyMaterial.Key key = keys.p256();
        UUID id = device(a, key, "active", "1 minute");
        counted(key, 50, "s");
        beat(key, null, null);
        assertThat(sql("SELECT suspected_copy || '|' || heartbeat_counter FROM app.device WHERE id = '" + id + "';"))
                .isEqualTo("false|50");
        assertThat(heartbeat.beat(new DeviceHeartbeat.Beat("0.1.0", null, null, null, null, java.util.List.of(), 51L,
                null), new X509Certificate[] {key.certificate()}, ADDRESS, "r"))
                .isEqualTo(new DeviceHeartbeat.Outcome.Invalid("startId"));
        assertThat(heartbeat.beat(new DeviceHeartbeat.Beat("0.1.0", null, null, null, null, java.util.List.of(), 0L,
                "s"), new X509Certificate[] {key.certificate()}, ADDRESS, "r"))
                .isEqualTo(new DeviceHeartbeat.Outcome.Invalid("counter"));
        assertThat(heartbeat.beat(new DeviceHeartbeat.Beat("0.1.0", null, null, null, null, java.util.List.of(), 52L,
                "bad id!"), new X509Certificate[] {key.certificate()}, ADDRESS, "r"))
                .isEqualTo(new DeviceHeartbeat.Outcome.Invalid("startId"));
    }
}
