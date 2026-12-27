package uz.classguard.device.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.security.cert.X509Certificate;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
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
import uz.classguard.platform.api.DeviceKeys;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Storage;
import uz.classguard.support.DeviceKeyMaterial;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/**
 * Screen sessions with consent (change file 0076, map 11.7 and 11.8, D-270): asking sends a signed screen task, the
 * person at the computer accepts or refuses, pictures reach only the viewer who asked, and every way of ending.
 */
class ScreenSessionsDatabaseTest {

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static AuditLog audit;
    private static DeviceTasks tasks;
    private static DeviceKeyMaterial keys;
    private static int counter;
    private static final MovingClock CLOCK = new MovingClock();

    /** A clock the test moves forward. */
    static final class MovingClock extends Clock {
        private volatile Instant now = Instant.now();

        void move(Duration d) {
            now = now.plus(d);
        }

        @Override
        public java.time.ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        audit = TestAuditLogs.real();
        tasks = new DeviceTasks(storage, audit, () -> false, new DeviceAgentIdentity(storage), Clock.systemUTC());
        keys = new DeviceKeyMaterial(material.root());
    }

    @AfterAll
    static void stop() {
        testStorage.close();
        database.close();
        material.close();
    }

    private record School(OrganizationId id, ConsolePrincipal admin, UUID room, UUID otherRoom) {
    }

    private static School school() {
        String name = "task-" + (++counter);
        OrganizationId org = ((CreationResult.Created) TestOrganizations.creation(storage, audit)
                .create(new NewOrganization("Org " + name, name, "owner@example.org", null),
                        new OperatorActor(UUID.randomUUID(), "Operator", null, "setup"))).organization();
        UUID user = UUID.randomUUID();
        UUID branch = UUID.randomUUID();
        UUID room = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        sql("INSERT INTO app.user_account (organization_id, id, email, name, role, scope, state, password_hash,"
                + " created_at, revision) VALUES ('" + org.value() + "', '" + user + "', 'it@" + name + ".test', 'IT',"
                + " 'it_administrator', 'organization', 'active', chr(36) || 'argon2id' || chr(36) || 'v=19', now(), 1);"
                + " INSERT INTO app.branch (organization_id, id, name, created_at, revision) VALUES ('" + org.value()
                + "', '" + branch + "', 'B', now(), 1);"
                + " INSERT INTO app.room (organization_id, id, branch_id, name, created_at, revision) VALUES ('"
                + org.value() + "', '" + room + "', '" + branch + "', '101', now(), 1), ('" + org.value() + "', '"
                + other + "', '" + branch + "', '102', now(), 1);");
        return new School(org, principal(org, user, AccessScope.ORGANIZATION), room, other);
    }

    private static ConsolePrincipal principal(OrganizationId org, UUID user, AccessScope scope) {
        return new ConsolePrincipal(org, user, "IT", UUID.randomUUID(), Set.of("device.read", "device.manage"),
                Instant.now().plusSeconds(600), Instant.now(), scope);
    }

    private static UUID device(School school, DeviceKeyMaterial.Key key, String state, boolean copy, UUID room) {
        UUID id = UUID.randomUUID();
        String fingerprint = DeviceKeys.fingerprint(key.certificate().getPublicKey());
        String lifecycle = "active".equals(state) ? ", activated_at" : "";
        sql("INSERT INTO app.device (organization_id, id, name, os, state, ownership, created_at, suspected_copy,"
                + " revision" + lifecycle + ") VALUES ('" + school.id().value() + "', '" + id + "', 'PC-" + (++counter)
                + "', 'windows', '" + state + "', 'corporate', now() - interval '1 hour', " + copy + ", 1"
                + (lifecycle.isEmpty() ? "" : ", now()") + ");"
                + " INSERT INTO app.device_credential (organization_id, id, device_id, fingerprint, key_protection,"
                + " started_at) VALUES ('" + school.id().value() + "', gen_random_uuid(), '" + id + "', '"
                + fingerprint + "', 'file', now() - interval '1 hour');"
                + (room == null ? "" : " INSERT INTO app.room_device (organization_id, device_id, room_id, added_at)"
                        + " VALUES ('" + school.id().value() + "', '" + id + "', '" + room + "', now());"));
        return id;
    }

    private static X509Certificate[] tls(DeviceKeyMaterial.Key key) {
        return new X509Certificate[] {key.certificate()};
    }

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    private static long records(OrganizationId org, String action) {
        return Long.parseLong(sql("SELECT count(*) FROM audit.organization_record WHERE organization_id = '"
                + org.value() + "' AND action = '" + action + "';"));
    }

    private static ScreenSessions sessions() {
        return new ScreenSessions(storage, audit, () -> false, new DeviceAgentIdentity(storage), CLOCK);
    }

    private static final byte[] JPEG = {(byte) 0xff, (byte) 0xd8, (byte) 0xff, (byte) 0xe0, 1, 2, 3};

    @Test
    void aSessionIsAcceptedViewedOnlyByItsViewerAndEndedByThePersonAtTheComputer() {
        ScreenSessions screens = sessions();
        School school = school();
        DeviceKeyMaterial.Key key = keys.p256();
        UUID pc = device(school, key, "active", false, school.room());

        ScreenSessions.Session asked = ((ScreenSessions.Request.Created) screens.request(school.admin(), pc, "r",
                "192.0.2.1")).session();
        assertThat(asked.state()).isEqualTo("requested");
        assertThat(screens.request(school.admin(), pc, "r", null)).isEqualTo(new ScreenSessions.Request.Open());
        assertThat(records(school.id(), "screen.session_requested")).isEqualTo(1);

        // The signed task names the session and the viewer.
        DeviceTasks.Delivery task = ((DeviceTasks.AgentAnswer.Tasks) tasks.fetch(tls(key))).tasks().get(0);
        assertThat(task.kind()).isEqualTo("screen");

        // Another computer cannot answer it; no picture before the answer.
        DeviceKeyMaterial.Key other = keys.p256();
        device(school, other, "active", false, school.otherRoom());
        assertThat(screens.agentStart(tls(other), asked.id())).isEqualTo(new ScreenSessions.AgentAnswer.NotFound());
        assertThat(screens.agentFrame(tls(key), asked.id(), JPEG)).isEqualTo(new ScreenSessions.AgentAnswer.Gone());
        assertThat(screens.agentStart(tls(key), asked.id())).isEqualTo(new ScreenSessions.AgentAnswer.Go("IT",
                ScreenSessions.TIME_LIMIT.toSeconds(), false));
        assertThat(screens.agentAnswer(tls(key), asked.id(), true, null)).isEqualTo(new ScreenSessions.AgentAnswer.Ok());
        assertThat(records(school.id(), "screen.session_accepted")).isEqualTo(1);

        assertThat(screens.look(school.admin(), asked.id())).isInstanceOf(ScreenSessions.Look.Waiting.class);
        assertThat(screens.agentFrame(tls(key), asked.id(), new byte[] {1, 2, 3, 4}))
                .isEqualTo(new ScreenSessions.AgentAnswer.Invalid("frame"));
        assertThat(screens.agentFrame(tls(key), asked.id(), JPEG)).isEqualTo(new ScreenSessions.AgentAnswer.Ok());
        assertThat(((ScreenSessions.Look.Frame) screens.look(school.admin(), asked.id())).picture().jpeg())
                .isEqualTo(JPEG);
        // Another user of the organization, even with device.manage, sees neither the session nor the picture.
        ConsolePrincipal colleague = principal(school.id(), UUID.randomUUID(), AccessScope.ORGANIZATION);
        assertThat(screens.look(colleague, asked.id())).isEqualTo(new ScreenSessions.Look.NotFound());
        assertThat(screens.get(colleague, asked.id())).isEmpty();

        // The person at the computer stops it; the picture is gone and the agent is told to stop.
        assertThat(screens.agentEnd(tls(key), asked.id(), "user")).isEqualTo(new ScreenSessions.AgentAnswer.Ok());
        assertThat(screens.get(school.admin(), asked.id())).hasValueSatisfying(x -> {
            assertThat(x.state()).isEqualTo("ended");
            assertThat(x.endReason()).isEqualTo("user");
        });
        assertThat(screens.look(school.admin(), asked.id())).isInstanceOf(ScreenSessions.Look.Ended.class);
        assertThat(screens.agentFrame(tls(key), asked.id(), JPEG)).isEqualTo(new ScreenSessions.AgentAnswer.Gone());
        assertThat(records(school.id(), "screen.session_ended")).isEqualTo(1);
        assertThat(screens.history(school.admin(), pc)).hasSize(1);
        // Nothing of the picture is stored in the database.
        assertThat(sql("SELECT count(*) FROM information_schema.columns WHERE table_name = 'screen_session'"
                + " AND data_type = 'bytea';")).isEqualTo("0");
    }

    @Test
    void aRefusalOrNoAnswerEndsTheRequestAndALostViewerOrAgentEndsTheSession() {
        ScreenSessions screens = sessions();
        School school = school();
        DeviceKeyMaterial.Key key = keys.p256();
        UUID pc = device(school, key, "active", false, school.room());

        UUID refused = ((ScreenSessions.Request.Created) screens.request(school.admin(), pc, "r", null)).session().id();
        assertThat(screens.agentAnswer(tls(key), refused, false, "maybe"))
                .isEqualTo(new ScreenSessions.AgentAnswer.Invalid("reason"));
        assertThat(screens.agentAnswer(tls(key), refused, false, "refused")).isEqualTo(new ScreenSessions.AgentAnswer.Ok());
        assertThat(screens.get(school.admin(), refused)).hasValueSatisfying(x -> assertThat(x.state()).isEqualTo("refused"));
        assertThat(records(school.id(), "screen.session_refused")).isEqualTo(1);

        // Nobody answers within the waiting time: expired, and a new request is possible.
        UUID unanswered = ((ScreenSessions.Request.Created) screens.request(school.admin(), pc, "r", null)).session().id();
        CLOCK.move(ScreenSessions.ANSWER_WAIT.plusSeconds(1));
        assertThat(screens.agentStart(tls(key), unanswered)).isEqualTo(new ScreenSessions.AgentAnswer.Gone());
        assertThat(screens.get(school.admin(), unanswered)).hasValueSatisfying(x -> {
            assertThat(x.state()).isEqualTo("expired");
            assertThat(x.endReason()).isEqualTo("no_answer");
        });

        // The viewer stops looking: ended as idle.
        UUID idle = ((ScreenSessions.Request.Created) screens.request(school.admin(), pc, "r", null)).session().id();
        screens.agentAnswer(tls(key), idle, true, null);
        for (int i = 0; i < 4; i++) {
            CLOCK.move(Duration.ofSeconds(20));
            assertThat(screens.agentFrame(tls(key), idle, JPEG)).isEqualTo(new ScreenSessions.AgentAnswer.Ok());
            if (i < 2) {
                screens.look(school.admin(), idle);
            }
        }
        CLOCK.move(Duration.ofSeconds(20));
        assertThat(screens.agentFrame(tls(key), idle, JPEG)).isEqualTo(new ScreenSessions.AgentAnswer.Gone());
        assertThat(screens.get(school.admin(), idle)).hasValueSatisfying(x -> assertThat(x.endReason()).isEqualTo("idle"));

        // The agent stops sending: ended as agent_lost. The viewer may also end it.
        UUID lost = ((ScreenSessions.Request.Created) screens.request(school.admin(), pc, "r", null)).session().id();
        screens.agentAnswer(tls(key), lost, true, null);
        CLOCK.move(ScreenSessions.AGENT_IDLE.minusSeconds(5));
        screens.look(school.admin(), lost);
        CLOCK.move(Duration.ofSeconds(10));
        assertThat(screens.look(school.admin(), lost)).isInstanceOf(ScreenSessions.Look.Ended.class);
        assertThat(screens.get(school.admin(), lost)).hasValueSatisfying(x -> assertThat(x.endReason()).isEqualTo("agent_lost"));
        UUID ended = ((ScreenSessions.Request.Created) screens.request(school.admin(), pc, "r", null)).session().id();
        assertThat(screens.end(school.admin(), ended, "r", null)).hasValueSatisfying(x -> {
            assertThat(x.state()).isEqualTo("expired");
            assertThat(x.endReason()).isEqualTo("viewer");
        });

        // A computer that is not active cannot be asked; a limited user only reaches its rooms.
        DeviceKeyMaterial.Key copyKey = keys.p256();
        UUID copy = device(school, copyKey, "active", true, school.room());
        assertThat(screens.request(school.admin(), copy, "r", null)).isEqualTo(new ScreenSessions.Request.NotActive());
        ConsolePrincipal limited = principal(school.id(), UUID.randomUUID(),
                AccessScope.limited(Set.of(), Set.of(school.otherRoom())));
        assertThat(screens.request(limited, pc, "r", null)).isEqualTo(new ScreenSessions.Request.NotFound());
    }

    @Test
    void controlIsSignedAskedAndCountedButNoInputIsStored() throws Exception {
        java.security.KeyPair pair = java.security.KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        DeviceTasks tasks = new DeviceTasks(storage, audit, () -> false, new DeviceAgentIdentity(storage),
                Clock.systemUTC(), new uz.classguard.platform.api.RulesSigningKey() {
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
                });
        ScreenSessions screens = sessions();
        School school = school();
        DeviceKeyMaterial.Key key = keys.p256();
        UUID pc = device(school, key, "active", false, school.room());

        // A session without control takes no input.
        UUID view = ((ScreenSessions.Request.Created) screens.request(school.admin(), pc, "r", null)).session().id();
        screens.agentAnswer(tls(key), view, true, null);
        List<Map<String, Object>> click = List.of(Map.of("type", "click", "x", 0.5, "y", 0.5));
        assertThat(screens.input(school.admin(), view, click)).isEqualTo(new ScreenSessions.Input.NoControl());
        assertThat(screens.agentInput(tls(key), view, Duration.ZERO)).isEqualTo(new ScreenSessions.AgentAnswer.Gone());
        screens.end(school.admin(), view, "r", null);
        tasks.fetch(tls(key)); // the first screen task is delivered

        // With control the signed task says so and the agent hears it at the start.
        UUID id = ((ScreenSessions.Request.Created) screens.request(school.admin(), pc, true, "r", null)).session().id();
        DeviceTasks.Delivery task = ((DeviceTasks.AgentAnswer.Tasks) tasks.fetch(tls(key))).tasks().stream()
                .filter(t -> new String(t.document(), java.nio.charset.StandardCharsets.UTF_8).contains(id.toString()))
                .findFirst().orElseThrow();
        assertThat(new String(task.document(), java.nio.charset.StandardCharsets.UTF_8)).contains("\"control\":true");
        assertThat(screens.agentStart(tls(key), id)).isEqualTo(new ScreenSessions.AgentAnswer.Go("IT",
                ScreenSessions.TIME_LIMIT.toSeconds(), true));
        // Before the answer no input is taken.
        assertThat(screens.input(school.admin(), id, click)).isEqualTo(new ScreenSessions.Input.Ended());
        screens.agentAnswer(tls(key), id, true, null);

        // Only the listed inputs pass; a key outside the list refuses the whole batch.
        assertThat(screens.input(school.admin(), id, List.of(Map.of("type", "key", "key", "win+r"))))
                .isEqualTo(new ScreenSessions.Input.Invalid("events"));
        assertThat(screens.input(school.admin(), id, List.of(Map.of("type", "text", "text", "a\nb"))))
                .isEqualTo(new ScreenSessions.Input.Invalid("events"));
        assertThat(screens.input(school.admin(), id, List.of(Map.of("type", "click", "x", 2, "y", 0.5))))
                .isEqualTo(new ScreenSessions.Input.Invalid("events"));
        ConsolePrincipal colleague = principal(school.id(), UUID.randomUUID(), AccessScope.ORGANIZATION);
        assertThat(screens.input(colleague, id, click)).isEqualTo(new ScreenSessions.Input.NotFound());
        assertThat(screens.input(school.admin(), id, List.of(Map.of("type", "click", "x", 0.25, "y", 0.75,
                "button", "right", "count", 2), Map.of("type", "text", "text", "parol123"),
                Map.of("type", "key", "key", "ctrl+s")))).isEqualTo(new ScreenSessions.Input.Sent(3));

        // The agent of the device gets them in order; another computer does not.
        DeviceKeyMaterial.Key other = keys.p256();
        device(school, other, "active", false, school.otherRoom());
        assertThat(screens.agentInput(tls(other), id, Duration.ZERO)).isEqualTo(new ScreenSessions.AgentAnswer.NotFound());
        ScreenSessions.AgentAnswer.Inputs got = (ScreenSessions.AgentAnswer.Inputs) screens.agentInput(tls(key), id,
                Duration.ofMillis(100));
        assertThat(got.events()).containsExactly(
                Map.of("type", "click", "x", 0.25, "y", 0.75, "button", "right", "count", 2),
                Map.of("type", "text", "text", "parol123"), Map.of("type", "key", "key", "ctrl+s"));
        assertThat(((ScreenSessions.AgentAnswer.Inputs) screens.agentInput(tls(key), id, Duration.ofMillis(50)))
                .events()).isEmpty();

        // The end records how many inputs were sent, never what was typed.
        assertThat(screens.end(school.admin(), id, "r", null)).hasValueSatisfying(x -> {
            assertThat(x.control()).isTrue();
            assertThat(x.inputs()).isEqualTo(3);
        });
        assertThat(sql("SELECT count(*) FROM audit.organization_record WHERE organization_id = '"
                + school.id().value() + "' AND details::text LIKE '%parol123%';")).isEqualTo("0");
        assertThat(sql("SELECT details->>'inputs' FROM audit.organization_record WHERE organization_id = '"
                + school.id().value() + "' AND action = 'screen.session_ended' AND details->>'session' = '" + id
                + "';")).isEqualTo("3");
        assertThat(screens.agentInput(tls(key), id, Duration.ZERO)).isEqualTo(new ScreenSessions.AgentAnswer.Gone());
    }
}
