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
 * Signed effective rules against PostgreSQL as the application account, with real device keys, rooms, website rules
 * and timetables (classroom track C-4). Nothing is mocked; the signature is checked with the public key.
 */
class EffectiveRulesDatabaseTest {

    private static final Set<String> ADMIN = Set.of("policy.read", "policy.manage");
    private static final Set<String> READER = Set.of("policy.read");
    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static AuditLog audit;
    private static SiteRules rules;
    private static Timetables timetables;
    private static EffectiveRules effective;
    private static TestKey signing;
    private static uz.classguard.support.DeviceKeyMaterial keys;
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
        signing = new TestKey();
        keys = new uz.classguard.support.DeviceKeyMaterial(material.root());
        effective = new EffectiveRules(storage, new DeviceRoomReach(), new uz.classguard.device.internal.DeviceGroupReach(),
                new uz.classguard.device.internal.DeviceAgentIdentity(storage), signing, Clock.systemUTC());
        a = organization("rules-a");
        b = organization("rules-b");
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

    /** A signing key held by the test, so the signature can be checked with its public key. */
    static class TestKey implements uz.classguard.platform.api.RulesSigningKey {
        final java.security.KeyPair pair;

        TestKey() {
            try {
                pair = java.security.KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
            } catch (java.security.GeneralSecurityException e) {
                throw new IllegalStateException(e);
            }
        }

        @Override
        public boolean available() {
            return true;
        }

        @Override
        public String keyId() {
            return "0123456789abcdef";
        }

        @Override
        public byte[] publicKey() {
            byte[] e = pair.getPublic().getEncoded();
            return java.util.Arrays.copyOfRange(e, 12, e.length);
        }

        @Override
        public byte[] sign(byte[] data) {
            try {
                java.security.Signature s = java.security.Signature.getInstance("Ed25519");
                s.initSign(pair.getPrivate());
                s.update(data);
                return s.sign();
            } catch (java.security.GeneralSecurityException e) {
                throw new IllegalStateException(e);
            }
        }

        boolean verifies(byte[] data, byte[] signature) throws Exception {
            java.security.Signature s = java.security.Signature.getInstance("Ed25519");
            s.initVerify(pair.getPublic());
            s.update(data);
            return s.verify(signature);
        }
    }

    private static UUID published(OrganizationId org, String name, List<String> domains) {
        SiteRules.Details d = create(org, name, "block");
        d = ((SiteRules.Result.Done) rules.change(user(org, ADMIN), d.id(), null, null, domains, null, d.revision(),
                "r", "192.0.2.1")).rules();
        rules.publish(user(org, ADMIN), d.id(), d.revision(), "r", "192.0.2.1");
        return d.id();
    }

    /** An active device of the organization with the key as its credential. */
    private static UUID device(OrganizationId org, uz.classguard.support.DeviceKeyMaterial.Key key, String state) {
        UUID id = UUID.randomUUID();
        String fingerprint = uz.classguard.platform.api.DeviceKeys.fingerprint(key.certificate().getPublicKey());
        String time = "active".equals(state) ? ", activated_at" : "revoked".equals(state) ? ", revoked_at" : "";
        sql("INSERT INTO app.device (organization_id, id, name, os, state, ownership, created_at, suspected_copy,"
                + " revision" + time + ") VALUES ('" + org.value() + "', '" + id + "', 'PC-" + id.toString().substring(0, 4)
                + "', 'windows', '" + state + "', 'corporate', now(), false, 1" + (time.isEmpty() ? "" : ", now()") + ");"
                + " INSERT INTO app.device_credential (organization_id, id, device_id, fingerprint, key_protection,"
                + " started_at) VALUES ('" + org.value() + "', gen_random_uuid(), '" + id + "', '" + fingerprint
                + "', 'file', now());");
        return id;
    }

    private static void inRoom(OrganizationId org, UUID device, UUID room) {
        sql("INSERT INTO app.room_device (organization_id, device_id, room_id, added_at) VALUES ('" + org.value()
                + "', '" + device + "', '" + room + "', now());");
    }

    private static EffectiveRules.Delivery deliver(uz.classguard.support.DeviceKeyMaterial.Key key, String known) {
        return effective.deliver(new java.security.cert.X509Certificate[] {key.certificate()}, known);
    }

    @Test
    void aDeviceGetsSignedRulesOfItsRoomTimetableAndRuleSets() throws Exception {
        UUID breaks = published(a, "Breaks " + UUID.randomUUID(), List.of("games.example"));
        UUID lessons = published(a, "Lessons " + UUID.randomUUID(), List.of("kundalik.com"));
        UUID room = room(a, "Room 21");
        rules.assign(user(a, ADMIN), breaks, List.of(room), "r", "192.0.2.1");
        timetables.replace(user(a, ADMIN), room, List.of(new Timetables.NewLesson(1, "08:30", "09:15", lessons)), 0L,
                "r", "192.0.2.1");
        var key = keys.p256();
        UUID device = device(a, key, "active");
        inRoom(a, device, room);

        EffectiveRules.Delivery.Signed signed = (EffectiveRules.Delivery.Signed) deliver(key, null);
        assertThat(signing.verifies(signed.document(), signed.signature())).isTrue();
        String json = new String(signed.document(), java.nio.charset.StandardCharsets.UTF_8);
        assertThat(json).startsWith("{\"checksum\":\"" + signed.checksum() + "\",\"deviceId\":\"" + device + "\"")
                .contains("\"lessons\":[{\"end\":\"09:15\",\"ruleSet\":\"" + lessons + "/1\",\"start\":\"08:30\",\"weekday\":1}]")
                .contains("\"outsideLessons\":\"" + breaks + "/1\"")
                .contains("\"domains\":[\"kundalik.com\"]", "\"domains\":[\"games.example\"]", "\"timeZone\":\"Asia/Tashkent\"",
                        "\"issuedAt\":");
        // Changing one byte breaks the signature.
        byte[] forged = signed.document().clone();
        forged[forged.length - 3] ^= 1;
        assertThat(signing.verifies(forged, signed.signature())).isFalse();

        // Unchanged rules: 304 with the same checksum; the console preview agrees.
        assertThat(deliver(key, signed.checksum())).isEqualTo(new EffectiveRules.Delivery.NotModified(signed.checksum()));
        EffectiveRules.Preview preview = effective.preview(user(a, READER), device).orElseThrow();
        assertThat(preview.checksum()).isEqualTo(signed.checksum());
        assertThat(preview.keyId()).isEqualTo("0123456789abcdef");

        // A new version of the lesson rule set changes the checksum.
        SiteRules.Details d = rules.details(user(a, READER), lessons).orElseThrow();
        d = ((SiteRules.Result.Done) rules.change(user(a, ADMIN), lessons, null, null, List.of("kundalik.com",
                "edu.uz"), null, d.revision(), "r", "192.0.2.1")).rules();
        rules.publish(user(a, ADMIN), lessons, d.revision(), "r", "192.0.2.1");
        EffectiveRules.Delivery.Signed next = (EffectiveRules.Delivery.Signed) deliver(key, signed.checksum());
        assertThat(next.checksum()).isNotEqualTo(signed.checksum());
        assertThat(new String(next.document(), java.nio.charset.StandardCharsets.UTF_8)).contains(lessons + "/2",
                "\"edu.uz\"").doesNotContain("appMode", "\"apps\"");

        // D-257: program rules of a set travel with it, signed; only sets that have them carry the fields.
        d = rules.details(user(a, READER), lessons).orElseThrow();
        d = ((SiteRules.Result.Done) rules.change(user(a, ADMIN), lessons, null, null, null, null, "block",
                List.of("Steam.exe", "C:\\Games\\"), d.revision(), "r", "192.0.2.1")).rules();
        rules.publish(user(a, ADMIN), lessons, d.revision(), "r", "192.0.2.1");
        EffectiveRules.Delivery.Signed apps = (EffectiveRules.Delivery.Signed) deliver(key, next.checksum());
        assertThat(signing.verifies(apps.document(), apps.signature())).isTrue();
        String withApps = new String(apps.document(), java.nio.charset.StandardCharsets.UTF_8);
        assertThat(withApps).contains(lessons + "/3", "\"appMode\":\"block\"",
                "\"apps\":[\"steam.exe\",\"c:\\\\games\\\\\"]");
        assertThat(withApps.indexOf("appMode")).isEqualTo(withApps.lastIndexOf("appMode"));
    }

    @Test
    void aDeviceInNoRoomGetsNoRulesAndOnlyLiveDevicesWithACredentialGetAnything() {
        var key = keys.p256();
        UUID device = device(a, key, "pending");
        EffectiveRules.Delivery.Signed signed = (EffectiveRules.Delivery.Signed) deliver(key, null);
        assertThat(new String(signed.document(), java.nio.charset.StandardCharsets.UTF_8))
                .contains("\"lessons\":[]", "\"outsideLessons\":null", "\"room\":null", "\"ruleSets\":{}");
        sql("UPDATE app.device SET state = 'revoked', revoked_at = now() WHERE id = '" + device + "';");
        assertThat(deliver(key, null)).isInstanceOf(EffectiveRules.Delivery.Refused.class);
        // A key without a credential, and no key at all.
        assertThat(deliver(keys.p256(), null)).isInstanceOf(EffectiveRules.Delivery.Refused.class);
        assertThat(effective.deliver(null, null)).isInstanceOf(EffectiveRules.Delivery.Refused.class);
    }

    /** A key change (map 7.17, D-249): the test key signs and announces a second key. */
    static final class HandoverKey extends TestKey {
        final TestKey next = new TestKey();

        @Override
        public String nextKeyId() {
            return "fedcba9876543210";
        }

        @Override
        public byte[] nextPublicKey() {
            return next.publicKey();
        }
    }

    @Test
    void duringAKeyChangeTheCurrentKeyAnnouncesTheNextOneAndTheOperatorSeesWhoTrustsIt() throws Exception {
        var key = keys.p256();
        UUID device = device(a, key, "active");
        var older = keys.p256();
        device(a, older, "active");
        HandoverKey handover = new HandoverKey();
        EffectiveRules changing = new EffectiveRules(storage, new DeviceRoomReach(),
                new uz.classguard.device.internal.DeviceGroupReach(),
                new uz.classguard.device.internal.DeviceAgentIdentity(storage), handover, Clock.systemUTC());
        RulesKeyChange change = new RulesKeyChange(storage, handover);
        RulesKeyChange.Status before = change.status();
        assertThat(before.nextKeyId()).isEqualTo("fedcba9876543210");

        EffectiveRules.Delivery.Signed plain = (EffectiveRules.Delivery.Signed) deliver(key, null);
        EffectiveRules.Delivery.Signed signed = (EffectiveRules.Delivery.Signed) changing.deliver(
                new java.security.cert.X509Certificate[] {key.certificate()}, null, "0123456789abcdef");
        String json = new String(signed.document(), java.nio.charset.StandardCharsets.UTF_8);
        assertThat(handover.verifies(signed.document(), signed.signature())).isTrue();
        assertThat(json).contains("\"nextKey\":{\"keyId\":\"fedcba9876543210\",\"publicKey\":\""
                + java.util.Base64.getEncoder().encodeToString(handover.next.publicKey()) + "\"}");
        // The announcement is part of the checksum, so every agent fetches it once; the heartbeat agrees.
        assertThat(signed.checksum()).isNotEqualTo(plain.checksum());
        java.util.Optional<String> heartbeat = storage.inOrganization(a, uz.classguard.platform.api.Access.READ_ONLY,
                st -> changing.current(st, a, device));
        assertThat(heartbeat).hasValue(signed.checksum());

        RulesKeyChange.Status learning = change.status();
        assertThat(learning.computers() - before.computers()).isEqualTo(1);
        assertThat(learning.trustCurrent() - before.trustCurrent()).isEqualTo(1);
        assertThat(learning.trustNext() - before.trustNext()).isZero();
        // The other active computer never named its keys (an older agent).
        assertThat(learning.notReporting()).isGreaterThanOrEqualTo(1);

        // The agent learnt the next key and says so; a malformed header keeps nothing.
        changing.deliver(new java.security.cert.X509Certificate[] {key.certificate()}, signed.checksum(),
                "0123456789abcdef,FEDCBA9876543210");
        changing.deliver(new java.security.cert.X509Certificate[] {older.certificate()}, null, "not-a-key;drop");
        RulesKeyChange.Status learnt = change.status();
        assertThat(learnt.computers() - before.computers()).isEqualTo(1);
        assertThat(learnt.trustNext() - before.trustNext()).isEqualTo(1);
        assertThat(sql("SELECT key_ids FROM app.device_rules_key WHERE device_id = '" + device + "';"))
                .isEqualTo("0123456789abcdef,fedcba9876543210");
    }

    @Test
    void withoutASigningKeyNothingIsDeliveredButThePreviewWorks() {
        var key = keys.p256();
        UUID device = device(a, key, "active");
        EffectiveRules unsigned = new EffectiveRules(storage, new DeviceRoomReach(), new uz.classguard.device.internal.DeviceGroupReach(),
                new uz.classguard.device.internal.DeviceAgentIdentity(storage),
                uz.classguard.platform.api.RulesSigningKey.NONE, Clock.systemUTC());
        assertThat(unsigned.deliver(new java.security.cert.X509Certificate[] {key.certificate()}, null))
                .isInstanceOf(EffectiveRules.Delivery.Unavailable.class);
        EffectiveRules.Preview preview = unsigned.preview(user(a, READER), device).orElseThrow();
        assertThat(preview.keyId()).isNull();
        assertThat(preview.checksum()).hasSize(64);
    }

    @Test
    void anotherOrganizationDoesNotSeeTheDevice() {
        var key = keys.p256();
        UUID device = device(a, key, "active");
        assertThat(effective.preview(user(b, READER), device)).isEmpty();
        assertThat(effective.preview(user(a, READER), UUID.randomUUID())).isEmpty();
    }

    private static final Set<String> DEVICES = Set.of("device.read");

    /** C-6: a room's computers with online, account and whether their applied rules are current. */
    @Test
    void theLiveViewComparesTheAppliedRulesWithTheCurrentOnes() {
        UUID set = published(a, "Live " + UUID.randomUUID(), List.of("games.example"));
        UUID room = room(a, "Room live");
        rules.assign(user(a, ADMIN), set, List.of(room), "r", "192.0.2.1");
        UUID seen = device(a, keys.p256(), "active");
        UUID never = device(a, keys.p256(), "pending");
        inRoom(a, seen, room);
        inRoom(a, never, room);
        String checksum = storage.inOrganization(a, uz.classguard.platform.api.Access.READ_ONLY,
                s -> effective.current(s, a, seen)).orElseThrow();
        assertThat(checksum).hasSize(64).isEqualTo(effective.preview(user(a, READER), seen).orElseThrow().checksum());
        sql("UPDATE app.device SET last_seen_at = now(), session_account = 'PC\\student', session_account_admin = false,"
                + " applied_rules_checksum = '" + checksum + "', applied_rules_at = now() WHERE id = '" + seen + "';");

        EffectiveRules.Live live = effective.live(user(a, DEVICES), room).orElseThrow();
        assertThat(live.devices()).extracting(EffectiveRules.LiveDevice::device).containsExactlyInAnyOrder(seen, never);
        EffectiveRules.LiveDevice first = live.devices().stream().filter(d -> d.device().equals(seen)).findFirst()
                .orElseThrow();
        assertThat(first.online()).isTrue();
        assertThat(first.sessionAccount()).isEqualTo("PC\\student");
        assertThat(first.rules()).isEqualTo(EffectiveRules.RulesState.CURRENT);
        EffectiveRules.LiveDevice second = live.devices().stream().filter(d -> d.device().equals(never)).findFirst()
                .orElseThrow();
        assertThat(second.online()).isFalse();
        assertThat(second.rules()).isEqualTo(EffectiveRules.RulesState.WAITING);
        assertThat(effective.preview(user(a, READER), seen).orElseThrow().appliedChecksum()).isEqualTo(checksum);

        // A new version: the applied rules are outdated, and the heartbeat's checksum moves.
        SiteRules.Details d = rules.details(user(a, READER), set).orElseThrow();
        d = ((SiteRules.Result.Done) rules.change(user(a, ADMIN), set, null, null, List.of("games.example", "x.example"),
                null, d.revision(), "r", "192.0.2.1")).rules();
        rules.publish(user(a, ADMIN), set, d.revision(), "r", "192.0.2.1");
        assertThat(effective.live(user(a, DEVICES), room).orElseThrow().devices()).filteredOn(x -> x.device().equals(seen))
                .extracting(EffectiveRules.LiveDevice::rules).containsExactly(EffectiveRules.RulesState.OUTDATED);
        assertThat(storage.inOrganization(a, uz.classguard.platform.api.Access.READ_ONLY,
                s -> effective.current(s, a, seen)).orElseThrow()).isNotEqualTo(checksum);
        sql("UPDATE app.device SET last_seen_at = now() - interval '91 seconds' WHERE id = '" + seen + "';");
        assertThat(effective.live(user(a, DEVICES), room).orElseThrow().devices()).filteredOn(x -> x.device().equals(seen))
                .extracting(EffectiveRules.LiveDevice::online).containsExactly(false);
    }

    @Test
    void theLiveViewIsLimitedToRoomsTheReaderReachesAndUnsignedWithoutAKey() {
        UUID room = room(a, "Room scope");
        UUID other = room(a, "Room other");
        UUID device = device(a, keys.p256(), "active");
        inRoom(a, device, room);
        ConsolePrincipal limited = new ConsolePrincipal(a, UUID.randomUUID(), "Teacher", UUID.randomUUID(), DEVICES,
                Instant.now().plusSeconds(600), Instant.now(),
                uz.classguard.platform.api.AccessScope.limited(Set.of(), Set.of(room)));
        assertThat(effective.live(limited, room)).isPresent();
        assertThat(effective.live(limited, other)).isEmpty();
        assertThat(effective.live(user(b, DEVICES), room)).isEmpty();
        assertThat(effective.live(user(a, DEVICES), UUID.randomUUID())).isEmpty();
        EffectiveRules unsigned = new EffectiveRules(storage, new DeviceRoomReach(), new uz.classguard.device.internal.DeviceGroupReach(),
                new uz.classguard.device.internal.DeviceAgentIdentity(storage),
                uz.classguard.platform.api.RulesSigningKey.NONE, Clock.systemUTC());
        assertThat(unsigned.live(user(a, DEVICES), room).orElseThrow().devices())
                .extracting(EffectiveRules.LiveDevice::rules).containsExactly(EffectiveRules.RulesState.UNSIGNED);
        java.util.Optional<String> none = storage.inOrganization(a, uz.classguard.platform.api.Access.READ_ONLY,
                s -> unsigned.current(s, a, device));
        assertThat(none).isEmpty();
    }

    @Test
    void aSuspectedCopyGetsNoRules() {
        var key = keys.p256();
        UUID device = device(a, key, "active");
        assertThat(deliver(key, null)).isInstanceOf(EffectiveRules.Delivery.Signed.class);
        sql("UPDATE app.device SET suspected_copy = true WHERE id = '" + device + "';");
        assertThat(deliver(key, null)).isInstanceOf(EffectiveRules.Delivery.Withheld.class);
    }
}
