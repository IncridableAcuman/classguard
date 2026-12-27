package uz.classguard.device.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.Signature;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.internal.TestAuditLogs;
import uz.classguard.device.internal.AgentReleases.AgentAnswer;
import uz.classguard.device.internal.AgentReleases.Change;
import uz.classguard.organization.api.CreationResult;
import uz.classguard.organization.api.NewOrganization;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.organization.internal.TestOrganizations;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Storage;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/**
 * Agent releases against PostgreSQL as the application account with the row rules of change file 0065 (map 6.10,
 * 6.11; FR-AGENT-008, FR-AGENT-009).
 */
class AgentReleasesDatabaseTest {

    /** A clock the test moves. */
    static final class MovingClock extends Clock {
        Instant now = Instant.now().minus(Duration.ofDays(3));

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private static final OperatorActor OPERATOR = new OperatorActor(UUID.randomUUID(), "Operator", "127.0.0.1", "r");

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static AuditLog audit;
    private static MovingClock clock;
    private static AgentReleases releases;
    private static OrganizationId org;
    private static KeyPair primary;

    @BeforeAll
    static void start() throws Exception {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        audit = TestAuditLogs.real();
        clock = new MovingClock();
        releases = new AgentReleases(storage, new DeviceAgentIdentity(storage), audit, () -> false, clock, 2);
        org = ((CreationResult.Created) TestOrganizations.creation(storage, audit)
                .create(new NewOrganization("Org releases", "releases", "owner@example.org", null),
                        new OperatorActor(UUID.randomUUID(), "Operator", null, "setup"))).organization();
        primary = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        assertThat(releases.setKey("primary", raw(primary), OPERATOR)).isInstanceOf(Change.Done.class);
    }

    @AfterAll
    static void stop() {
        testStorage.close();
        database.close();
        material.close();
    }

    private static String raw(KeyPair pair) {
        byte[] encoded = pair.getPublic().getEncoded();
        return Base64.getEncoder().encodeToString(Arrays.copyOfRange(encoded, encoded.length - 32, encoded.length));
    }

    private static String sign(PrivateKey key, byte[] data) throws Exception {
        Signature s = Signature.getInstance("Ed25519");
        s.initSign(key);
        s.update(data);
        return Base64.getEncoder().encodeToString(s.sign());
    }

    private static byte[] program(int size) {
        byte[] p = new byte[size];
        for (int i = 0; i < size; i++) {
            p[i] = (byte) (i * 31);
        }
        return p;
    }

    private static String description(String version, byte[] program) throws Exception {
        String sum = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(program));
        return "{\"format\":1,\"version\":\"" + version + "\",\"os\":\"windows\",\"arch\":\"amd64\",\"size\":"
                + program.length + ",\"sha256\":\"" + sum + "\"}";
    }

    private static UUID registered(String version, byte[] program) throws Exception {
        byte[] d = description(version, program).getBytes(StandardCharsets.UTF_8);
        Change c = releases.register("primary", Base64.getEncoder().encodeToString(d), sign(primary.getPrivate(), d),
                "Test " + version, OPERATOR);
        UUID id = ((Change.Done) c).release().id();
        int parts = AgentReleases.parts(program.length);
        for (int i = 0; i < parts; i++) {
            byte[] part = Arrays.copyOfRange(program, i * AgentReleases.PART_SIZE,
                    Math.min(program.length, (i + 1) * AgentReleases.PART_SIZE));
            assertThat(releases.storePart(id, i, Base64.getEncoder().encodeToString(part)))
                    .isInstanceOf(Change.Done.class);
        }
        assertThat(((Change.Done) releases.complete(id, OPERATOR)).release().state()).isEqualTo("registered");
        return id;
    }

    private static UUID device(String version) {
        UUID id = UUID.randomUUID();
        database.admin("classguard", "INSERT INTO app.device (organization_id, id, name, os, state, ownership,"
                + " created_at, activated_at, agent_version, suspected_copy, revision) VALUES ('" + org.value() + "', '" + id
                + "', 'PC', 'windows', 'active', 'corporate', now(), now(), '" + version + "', false, 1)");
        return id;
    }

    /** A device whose bucket of the release is at least the given stage, so only "at least one" can take it. */
    private static UUID deviceOutside(UUID release, int stage) {
        UUID id;
        do {
            id = UUID.randomUUID();
        } while (AgentReleases.bucket(release, id) < stage);
        database.admin("classguard", "INSERT INTO app.device (organization_id, id, name, os, state, ownership,"
                + " created_at, activated_at, agent_version, suspected_copy, revision) VALUES ('" + org.value() + "', '" + id
                + "', 'PC', 'windows', 'active', 'corporate', now(), now(), '0.1.0', false, 1)");
        return id;
    }

    private static long revision(UUID id) {
        return releases.get(id).orElseThrow().revision();
    }

    @Test
    void registrationChecksSignatureDescriptionAndFile() throws Exception {
        byte[] program = program(100);
        byte[] d = description("0.5.0", program).getBytes(StandardCharsets.UTF_8);
        String b64 = Base64.getEncoder().encodeToString(d);
        KeyPair stranger = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        assertThat(releases.register("primary", b64, sign(stranger.getPrivate(), d), null, OPERATOR))
                .isEqualTo(new Change.Invalid("signature"));
        assertThat(releases.register("reserve", b64, sign(primary.getPrivate(), d), null, OPERATOR))
                .isEqualTo(new Change.Conflict("key_missing", null));
        byte[] unknown = description("0.5.0", program).replace("}", ",\"channel\":\"beta\"}")
                .getBytes(StandardCharsets.UTF_8);
        assertThat(releases.register("primary", Base64.getEncoder().encodeToString(unknown),
                sign(primary.getPrivate(), unknown), null, OPERATOR)).isEqualTo(new Change.Invalid("description"));
        byte[] optional = description("0.5.1", program)
                .replace("}", ",\"channel\":\"beta\",\"optional\":[\"channel\"]}").getBytes(StandardCharsets.UTF_8);
        assertThat(releases.register("primary", Base64.getEncoder().encodeToString(optional),
                sign(primary.getPrivate(), optional), null, OPERATOR)).isInstanceOf(Change.Done.class);

        Change c = releases.register("primary", b64, sign(primary.getPrivate(), d), null, OPERATOR);
        UUID id = ((Change.Done) c).release().id();
        assertThat(releases.register("primary", b64, sign(primary.getPrivate(), d), null, OPERATOR))
                .isEqualTo(new Change.Conflict("version_exists", null));
        assertThat(releases.complete(id, OPERATOR)).isEqualTo(new Change.Conflict("parts_missing", 1L));
        assertThat(releases.storePart(id, 0, Base64.getEncoder().encodeToString(new byte[99])))
                .isEqualTo(new Change.Invalid("data"));
        byte[] changed = program(100);
        changed[5]++;
        releases.storePart(id, 0, Base64.getEncoder().encodeToString(changed));
        assertThat(releases.complete(id, OPERATOR)).isEqualTo(new Change.Conflict("package_mismatch", null));
        releases.storePart(id, 0, Base64.getEncoder().encodeToString(program));
        assertThat(((Change.Done) releases.complete(id, OPERATOR)).release().state()).isEqualTo("registered");
        assertThat(releases.delete(id, OPERATOR)).isInstanceOf(Change.Done.class);
        assertThat(releases.get(id)).isEmpty();
    }

    @Test
    void stagedRolloutOffersDownloadsReportsAndStops() throws Exception {
        byte[] program = program(AgentReleases.PART_SIZE + 10);
        UUID id = registered("1.2.0", program);
        UUID first = deviceOutside(id, 5);
        UUID second = deviceOutside(id, 5);
        assertThat(releases.offer(first, "windows-amd64", "0.1.0")).isEmpty(); // not rolling yet

        assertThat(releases.startStage(id, 5, null, revision(id), OPERATOR)).isInstanceOf(Change.Done.class);
        // Stage 5 takes at least one device: the first that asks.
        assertThat(releases.offer(first, "windows-amd64", "0.1.0"))
                .contains(new AgentReleases.Offer(id, "1.2.0"));
        assertThat(releases.offer(first, "linux-amd64", "0.1.0")).isEmpty();
        assertThat(releases.offer(first, "windows-amd64", "1.2.0")).isEmpty();
        assertThat(releases.description(first, id)).isInstanceOf(AgentAnswer.Description.class);
        // Now the stage has a device: one outside the 5 % bucket gets nothing.
        assertThat(releases.offer(second, "windows-amd64", "0.1.0")).isEmpty();
        assertThat(releases.description(second, id)).isInstanceOf(AgentAnswer.NotFound.class);
        assertThat(releases.packageSize(second, id)).isEmpty();

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        releases.writePackage(id, releases.packageSize(first, id).orElseThrow(), out);
        assertThat(out.toByteArray()).isEqualTo(program);

        assertThat(releases.result(org, first, id, "installing", null, "1.2.0")).isInstanceOf(AgentAnswer.Saved.class);
        assertThat(releases.result(org, first, id, "confirmed", null, "1.2.0")).isInstanceOf(AgentAnswer.Saved.class);
        assertThat(releases.result(org, first, id, "nonsense", null, null)).isEqualTo(new AgentAnswer.Invalid("result"));
        assertThat(releases.result(org, second, id, "confirmed", null, null)).isInstanceOf(AgentAnswer.NotFound.class);
        assertThat(database.admin("classguard", "SELECT string_agg(type, ',' ORDER BY occurred_at, type) FROM"
                + " app.device_event WHERE device_id = '" + first + "'"))
                .contains("agent_update_installing").contains("agent_update_confirmed");
        assertThat(releases.offer(first, "windows-amd64", "1.2.0")).isEmpty();

        // 25 % only 24 hours after 5 %.
        assertThat(releases.startStage(id, 25, null, revision(id), OPERATOR))
                .isEqualTo(new Change.Conflict("too_early", null));
        clock.now = clock.now.plus(Duration.ofHours(25));
        assertThat(releases.startStage(id, 25, null, revision(id), OPERATOR)).isInstanceOf(Change.Done.class);
        AgentReleases.Release r = releases.get(id).orElseThrow();
        assertThat(r.stage()).isEqualTo(25);
        assertThat(r.totalCounts().confirmed()).isEqualTo(1);

        // A device of stage 25 that downloads and never answers is counted as "no answer" after an hour.
        UUID quiet;
        do {
            quiet = UUID.randomUUID();
        } while (AgentReleases.bucket(id, quiet) >= 25);
        database.admin("classguard", "INSERT INTO app.device (organization_id, id, name, os, state, ownership,"
                + " created_at, activated_at, agent_version, suspected_copy, revision) VALUES ('" + org.value() + "', '" + quiet
                + "', 'PC', 'windows', 'active', 'corporate', now(), now(), '0.1.0', false, 1)");
        assertThat(releases.description(quiet, id)).isInstanceOf(AgentAnswer.Description.class);
        clock.now = clock.now.plus(Duration.ofMinutes(61));
        assertThat(releases.startStage(id, 100, null, revision(id), OPERATOR))
                .isEqualTo(new Change.Conflict("no_answer_unconfirmed", 1L));
        assertThat(releases.startStage(id, 100, 1L, revision(id), OPERATOR)).isInstanceOf(Change.Done.class);

        // A return to the earlier version in a small stage stops the release at once.
        UUID failing = device("0.1.0");
        assertThat(releases.description(failing, id)).isInstanceOf(AgentAnswer.Description.class);
        releases.result(org, failing, id, "rolled_back", "no_heartbeat", "1.2.0");
        r = releases.get(id).orElseThrow();
        assertThat(r.state()).isEqualTo("stopped");
        assertThat(r.stopReason()).startsWith("Stopped by the server: 1 of 1");
        assertThat(releases.offer(device("0.1.0"), "windows-amd64", "0.1.0")).isEmpty();
        assertThat(releases.offer(failing, "windows-amd64", "0.1.0")).isEmpty();

        assertThat(releases.repeat(id, " ", revision(id), OPERATOR)).isEqualTo(new Change.Invalid("reason"));
        assertThat(releases.repeat(id, "Fixed the test computer", revision(id), OPERATOR))
                .isInstanceOf(Change.Done.class);
        assertThat(releases.stop(id, "Operator stop", revision(id), OPERATOR)).isInstanceOf(Change.Done.class);
        assertThat(releases.repeat(id, "Again", revision(id), OPERATOR))
                .isEqualTo(new Change.Conflict("repeat_used", null));
        assertThat(releases.startStage(id, 100, null, 1, OPERATOR)).isInstanceOf(Change.Stale.class);
        assertThat(releases.delete(id, OPERATOR)).isEqualTo(new Change.Conflict("state_conflict", null));

        assertThat(releases.versionsInUse()).anySatisfy(v -> {
            assertThat(v.version()).isEqualTo("0.1.0");
            assertThat(v.devices()).isGreaterThanOrEqualTo(3);
        });
        assertThat(database.admin("classguard", "SELECT string_agg(DISTINCT action, ',' ORDER BY action) FROM"
                + " audit.platform_record WHERE action LIKE 'agent.%'"))
                .contains("agent.release_registered", "agent.release_stage_started", "agent.release_stopped",
                        "agent.release_stage_repeated", "agent.update_key_set");
    }

    @Test
    void theHighestRollingReleaseIsOfferedAndADowngradeOnlyWhenSigned() throws Exception {
        UUID older = registered("2.0.0", program(50));
        UUID newer = registered("2.1.0", program(60));
        releases.startStage(older, 5, null, revision(older), OPERATOR);
        releases.startStage(newer, 5, null, revision(newer), OPERATOR);
        UUID device = device("1.0.0");
        assertThat(releases.offer(device, "windows-amd64", "1.0.0").map(AgentReleases.Offer::version))
                .contains("2.1.0");
        assertThat(releases.offer(device, "windows-amd64", "3.0.0")).isEmpty();
        // The other tests use the same system: no release of this test stays rolling.
        releases.stop(older, "Test finished", revision(older), OPERATOR);
        releases.stop(newer, "Test finished", revision(newer), OPERATOR);
    }

    @Test
    void summariesAreWrittenByTheServer() {
        assertThat(AgentReleases.summary("1.2.0", "rolled_back", "crashed")).contains("returned to the earlier");
        assertThat(AgentReleases.summary("1.2.0", "refused", "checksum")).contains("not the signed one");
        assertThat(AgentReleases.compare("1.10.0", "1.9.0")).isPositive();
        assertThat(AgentReleases.compare("dev", "0.0.1")).isNegative();
    }
}
