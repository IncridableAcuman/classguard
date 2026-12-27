package uz.classguard.device.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.internal.TestAuditLogs;
import uz.classguard.organization.api.CreationResult;
import uz.classguard.organization.api.NewOrganization;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.organization.internal.TestOrganizations;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.RulesSigningKey;
import uz.classguard.platform.api.Storage;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/**
 * Agent removal codes (map 6.15, D-267) against PostgreSQL as the application account with its row rules and the real
 * audit log: create once shown, stored only as a hash, replaced, cancelled, refused for retired devices and without a
 * key, never seen from another organization; the signed permit verifies with the public key.
 */
class DeviceRemovalCodesDatabaseTest {

    private static final Set<String> MANAGER = Set.of("device.read", "device.manage");
    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static AuditLog audit;
    private static KeyPair pair;
    private static DeviceRemovalCodes codes;
    private static OrganizationId a;
    private static OrganizationId b;

    @BeforeAll
    static void start() throws Exception {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        audit = TestAuditLogs.real();
        pair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        codes = new DeviceRemovalCodes(storage, audit, () -> false, key(), Clock.systemUTC());
        a = organization("removal-a");
        b = organization("removal-b");
    }

    @AfterAll
    static void stop() {
        testStorage.close();
        database.close();
        material.close();
    }

    private static RulesSigningKey key() {
        return new RulesSigningKey() {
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
                    Signature sig = Signature.getInstance("Ed25519");
                    sig.initSign(pair.getPrivate());
                    sig.update(data);
                    return sig.sign();
                } catch (java.security.GeneralSecurityException e) {
                    throw new IllegalStateException(e);
                }
            }
        };
    }

    private static OrganizationId organization(String name) {
        return ((CreationResult.Created) TestOrganizations.creation(storage, audit)
                .create(new NewOrganization("Org " + name, name, "owner@example.org", null),
                        new OperatorActor(UUID.randomUUID(), "Operator", null, "setup"))).organization();
    }

    private static ConsolePrincipal user(OrganizationId org) {
        return new ConsolePrincipal(org, UUID.randomUUID(), "Ilhom IT", UUID.randomUUID(), MANAGER,
                Instant.now().plusSeconds(600), Instant.now());
    }

    private static UUID device(OrganizationId org, String state) {
        UUID id = UUID.randomUUID();
        String columns = "retired".equals(state) ? ", revoked_at, retired_at, removal_confirmed" : ", activated_at";
        String values = "retired".equals(state) ? ", now(), now(), true" : ", now()";
        sql("INSERT INTO app.device (organization_id, id, name, os, state, ownership, created_at, suspected_copy,"
                + " revision" + columns + ") VALUES ('" + org.value() + "', '" + id + "', 'PC', 'linux', '" + state
                + "', 'corporate', now(), false, 1" + values + ");");
        return id;
    }

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    @Test
    void aCodeIsShownOnceStoredAsItsHashReplacedAndCancelled() {
        UUID pc = device(a, "active");
        assertThat(codes.status(user(a), pc).orElseThrow().open()).isFalse();
        var first = (DeviceRemovalCodes.Change.Done) codes.create(user(a), pc, "r1", "192.0.2.1");
        assertThat(first.code()).matches("[A-Z2-7]{4}-[A-Z2-7]{4}-[A-Z2-7]{4}");
        assertThat(Duration.between(Instant.now(), first.expiresAt())).isBetween(Duration.ofHours(23),
                Duration.ofHours(24));
        assertThat(sql("SELECT removal_code_hash FROM app.device WHERE id = '" + pc + "'"))
                .isEqualTo(DeviceRemovalCodes.hash(pc, first.code()))
                .isEqualTo(DeviceRemovalCodes.hash(pc, first.code().toLowerCase().replace("-", " ")))
                .doesNotContain(first.code().replace("-", ""));
        var status = codes.status(user(a), pc).orElseThrow();
        assertThat(status.open()).isTrue();
        assertThat(status.createdByName()).isEqualTo("Ilhom IT");

        var second = (DeviceRemovalCodes.Change.Done) codes.create(user(a), pc, "r2", "192.0.2.1");
        assertThat(second.code()).isNotEqualTo(first.code());
        assertThat(sql("SELECT removal_code_hash FROM app.device WHERE id = '" + pc + "'"))
                .isEqualTo(DeviceRemovalCodes.hash(pc, second.code()));

        assertThat(codes.cancel(user(a), pc, "r3", "192.0.2.1")).isEqualTo(new DeviceRemovalCodes.Change.Done(null,
                null));
        assertThat(codes.status(user(a), pc).orElseThrow().open()).isFalse();
        assertThat(sql("SELECT count(*) FROM app.device WHERE id = '" + pc + "' AND removal_code_hash IS NULL"))
                .isEqualTo("1");
        assertThat(sql("SELECT string_agg(action, ',' ORDER BY position) FROM audit.organization_record WHERE"
                + " target_id = '" + pc + "'"))
                .isEqualTo("device.removal_code_created,device.removal_code_created,device.removal_code_cancelled");
        assertThat(sql("SELECT string_agg(type, ',' ORDER BY occurred_at) FROM app.device_event WHERE device_id = '"
                + pc + "'")).isEqualTo("removal_code_created,removal_code_created,removal_code_cancelled");
    }

    @Test
    void retiredDevicesOtherOrganizationsAndAServerWithoutKeyGetNoCode() {
        assertThat(codes.create(user(a), device(a, "retired"), "r", null))
                .isEqualTo(new DeviceRemovalCodes.Change.StateConflict("retired"));
        UUID pc = device(a, "active");
        assertThat(codes.create(user(b), pc, "r", null)).isEqualTo(new DeviceRemovalCodes.Change.NotFound());
        assertThat(codes.status(user(b), pc)).isEmpty();
        DeviceRemovalCodes keyless = new DeviceRemovalCodes(storage, audit, () -> false, RulesSigningKey.NONE,
                Clock.systemUTC());
        assertThat(keyless.create(user(a), pc, "r", null)).isEqualTo(new DeviceRemovalCodes.Change.NoKey());
    }

    @Test
    void thePermitIsSignedForTheDeviceWithTheHashAndExpiry() throws Exception {
        UUID pc = UUID.randomUUID();
        Instant ends = Instant.parse("2027-01-01T10:00:00Z");
        Map<String, Object> permit = codes.permit(pc, new DeviceRemovalCodes.Open("a".repeat(64), ends))
                .orElseThrow();
        byte[] document = Base64.getDecoder().decode((String) permit.get("document"));
        Signature verify = Signature.getInstance("Ed25519");
        verify.initVerify(pair.getPublic());
        verify.update(document);
        assertThat(verify.verify(Base64.getDecoder().decode((String) permit.get("signature")))).isTrue();
        assertThat(permit.get("keyId")).isEqualTo("0123456789abcdef");
        JsonNode doc = JsonMapper.builder().build().readTree(new String(document, StandardCharsets.UTF_8));
        assertThat(doc.get("purpose").asString()).isEqualTo("removal-permit");
        assertThat(doc.get("format").asInt()).isEqualTo(1);
        assertThat(doc.get("deviceId").asString()).isEqualTo(pc.toString());
        assertThat(doc.get("codeHash").asString()).isEqualTo("a".repeat(64));
        assertThat(doc.get("expiresAt").asString()).isEqualTo("2027-01-01T10:00:00Z");
    }

    @Test
    void theHashIsTheOneTheAgentComputes() {
        // agent/internal/removal: sha256("<device id>:<normalized code>")
        UUID pc = UUID.fromString("7a252bef-7c8f-441b-83a0-d2e5e1cbc7b7");
        assertThat(DeviceRemovalCodes.hash(pc, "abcd-efgh-2345"))
                .isEqualTo("ff93bf6054a9e6a9409a3ba227d6d671f8cfbc4661237952ebca50e8c099d7a7");
    }
}
