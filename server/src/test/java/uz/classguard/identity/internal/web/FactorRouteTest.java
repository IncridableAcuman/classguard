package uz.classguard.identity.internal.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import uz.classguard.ClassGuardApplication;
import uz.classguard.audit.internal.TestAuditLogs;
import uz.classguard.identity.internal.password.PasswordHashing;
import uz.classguard.identity.internal.signin.Totp;
import uz.classguard.organization.api.CreationResult;
import uz.classguard.organization.api.NewOrganization;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.organization.internal.TestOrganizations;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestHttps;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/**
 * The second factor in the normal program over HTTPS (D-181, FR-IAM-002, FR-IAM-005, FR-IAM-006/1, AT-004, AT-005):
 * registration at the first sign-in, a code works once, recovery codes work once, the verification "V", and the owner
 * reset. Codes are computed from the secret that the registration shows.
 */
class FactorRouteTest {

    private static final String PASSWORD = "factor route password";
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Pattern STEP = Pattern.compile("__Host-cg_signin_step=([A-Za-z0-9_-]{43});");
    private static final Pattern USER = Pattern.compile("__Host-cg_user=([A-Za-z0-9_-]{43});");

    private static TestMaterial material;
    private static TestDatabase database;
    private static ConfigurableApplicationContext server;
    private static HttpClient client;
    private static int port;
    private static final UUID ADMIN = UUID.randomUUID();
    private static final UUID BOSS = UUID.randomUUID();

    @BeforeAll
    static void start() {
        material = TestMaterial.create().withTls();
        database = TestDatabase.dedicated("localhost");
        try (TestStorage setup = new TestStorage(database, material)) {
            OrganizationId organization = ((CreationResult.Created) TestOrganizations
                    .creation(setup.storage(), TestAuditLogs.real())
                    .create(new NewOrganization("Factor", "factor-org", "first@example.org", null),
                            new OperatorActor(UUID.randomUUID(), "Operator", null, "setup"))).organization();
            String hash = new PasswordHashing().hash(PASSWORD);
            for (Object[] user : new Object[][] {{UUID.randomUUID(), "owner@example.org", "owner"},
                    {ADMIN, "admin@example.org", "it_administrator"}, {UUID.randomUUID(), "reader@example.org",
                            "read_only"}, {BOSS, "boss@example.org", "owner"}}) {
                setup.storage().inOrganization(organization, Access.READ_WRITE, s -> s.update(
                        "INSERT INTO app.user_account (organization_id, id, email, name, role, state, password_hash,"
                                + " created_at, revision) VALUES (?, ?, ?, 'U', ?, 'active', ?, now(), 1)",
                        organization, user[0], user[1], user[2], hash));
            }
        }
        server = new SpringApplicationBuilder(ClassGuardApplication.class)
                .run(material.validArguments(0, database).toArray(String[]::new));
        port = Integer.parseInt(server.getEnvironment().getProperty("local.server.port"));
        client = TestHttps.client(material.caCertificate());
    }

    @AfterAll
    static void stop() {
        server.close();
        database.close();
        material.close();
    }

    private static HttpResponse<String> post(String path, String cookie, String body) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("https://localhost:" + port + path))
                .timeout(Duration.ofSeconds(30)).header("Origin", "https://localhost:" + port)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body == null ? "" : body));
        if (cookie != null) {
            request.header("Cookie", cookie);
        }
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> get(String path, String cookie) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create("https://localhost:" + port + path))
                .timeout(Duration.ofSeconds(30)).header("Cookie", cookie).GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private static String cookie(HttpResponse<String> response, Pattern pattern, String name) {
        Matcher m = pattern.matcher(String.join(" ", response.headers().allValues("Set-Cookie")));
        assertThat(m.find()).as(name + " cookie").isTrue();
        return name + "=" + m.group(1);
    }

    /** The password step; returns the step cookie and asserts the next step. */
    private static String password(String email, String expectedStep) throws Exception {
        HttpResponse<String> response = post("/api/v1/session", null, "{\"signInName\":\"factor-org\",\"email\":\""
                + email + "\",\"password\":\"" + PASSWORD + "\"}");
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(JSON.readTree(response.body()).get("nextStep").asText()).isEqualTo(expectedStep);
        return cookie(response, STEP, "__Host-cg_signin_step");
    }

    private record Registered(byte[] secret, String session, JsonNode recoveryCodes) {
    }

    private static Registered register(String email) throws Exception {
        String step = password(email, "register_factor");
        HttpResponse<String> registration = post("/api/v1/session/factor/registration", step, null);
        assertThat(registration.statusCode()).isEqualTo(200);
        JsonNode r = JSON.readTree(registration.body());
        assertThat(r.get("otpauthUri").asText()).startsWith("otpauth://totp/ClassGuard:").contains("digits=6");
        byte[] secret = base32(r.get("secret").asText());
        HttpResponse<String> done = post("/api/v1/session/factor", step,
                "{\"code\":\"" + Totp.code(secret, Totp.step(Instant.now())) + "\"}");
        assertThat(done.statusCode()).isEqualTo(200);
        JsonNode body = JSON.readTree(done.body());
        assertThat(body.get("nextStep").asText()).isEqualTo("none");
        assertThat(body.get("recoveryCodes").size()).isEqualTo(10);
        assertThat(String.join(" ", done.headers().allValues("Set-Cookie"))).contains("__Host-cg_signin_step=;");
        return new Registered(secret, cookie(done, USER, "__Host-cg_user"), body.get("recoveryCodes"));
    }

    @Test
    void registrationCodesRecoveryCodesAndVerification() throws Exception {
        // No pending step: refused.
        assertThat(post("/api/v1/session/factor", null, "{\"code\":\"123456\"}").statusCode()).isEqualTo(401);

        // A wrong code during the registration is refused; the step stays usable.
        String step = password("owner@example.org", "register_factor");
        HttpResponse<String> registration = post("/api/v1/session/factor/registration", step, null);
        byte[] secret = base32(JSON.readTree(registration.body()).get("secret").asText());
        String wrong = Totp.code(secret, Totp.step(Instant.now()) - 5);
        HttpResponse<String> refused = post("/api/v1/session/factor", step, "{\"code\":\"" + wrong + "\"}");
        assertThat(refused.statusCode()).isEqualTo(401);
        assertThat(JSON.readTree(refused.body()).get("code").asText()).isEqualTo("code_refused");
        long now = Totp.step(Instant.now());
        HttpResponse<String> done = post("/api/v1/session/factor", step,
                "{\"code\":\"" + Totp.code(secret, now) + "\"}");
        assertThat(done.statusCode()).isEqualTo(200);
        JsonNode recovery = JSON.readTree(done.body()).get("recoveryCodes");
        String session = cookie(done, USER, "__Host-cg_user");
        assertThat(get("/api/v1/me", session).statusCode()).isEqualTo(200);
        JsonNode state = JSON.readTree(get("/api/v1/me/factor", session).body());
        assertThat(state.get("registered").asBoolean()).isTrue();
        assertThat(state.get("recoveryCodesLeft").asInt()).isEqualTo(10);
        // The used step does not work again (FR-IAM-002/2); the next one does.
        assertThat(post("/api/v1/session/verify", session, "{\"code\":\"" + Totp.code(secret, now) + "\"}")
                .statusCode()).isEqualTo(401);
        assertThat(post("/api/v1/session/verify", session, "{\"code\":\"" + Totp.code(secret, now + 1) + "\"}")
                .statusCode()).isEqualTo(204);
        // The step of a completed sign-in is ended.
        assertThat(post("/api/v1/session/factor", step, "{\"code\":\"" + Totp.code(secret, now + 1) + "\"}")
                .statusCode()).isEqualTo(401);

        // Later sign-in: check, not registration; a recovery code works once and gives no verification.
        String verify = password("owner@example.org", "verify_factor");
        assertThat(post("/api/v1/session/factor/registration", verify, null).statusCode()).isEqualTo(401);
        String code = recovery.get(0).asText();
        HttpResponse<String> withRecovery = post("/api/v1/session/factor", verify, "{\"code\":\"" + code + "\"}");
        assertThat(withRecovery.statusCode()).isEqualTo(200);
        String recovered = cookie(withRecovery, USER, "__Host-cg_user");
        assertThat(JSON.readTree(get("/api/v1/me/factor", recovered).body()).get("recoveryCodesLeft").asInt())
                .isEqualTo(9);
        // V-routes need a TOTP check after a recovery-code sign-in.
        assertThat(post("/api/v1/me/factor/recovery-codes", recovered, null).statusCode()).isEqualTo(403);
        String again = password("owner@example.org", "verify_factor");
        assertThat(post("/api/v1/session/factor", again, "{\"code\":\"" + code + "\"}").statusCode())
                .isEqualTo(401);

        // New recovery codes need V; the session of a TOTP sign-in has it.
        HttpResponse<String> codes = post("/api/v1/me/factor/recovery-codes", session, null);
        assertThat(codes.statusCode()).isEqualTo(200);
        assertThat(JSON.readTree(codes.body()).get("recoveryCodes").size()).isEqualTo(10);
    }

    @Test
    void anOwnerResetsTheFactorOfAnotherUser() throws Exception {
        Registered admin = register("admin@example.org");
        Registered boss = register("boss@example.org");
        // The own factor cannot be reset here; an unknown user is 404.
        assertThat(post("/api/v1/users/" + BOSS + "/factor-reset", boss.session(), "{}").statusCode())
                .isEqualTo(409);
        assertThat(post("/api/v1/users/" + UUID.randomUUID() + "/factor-reset", boss.session(), "{}").statusCode())
                .isEqualTo(404);
        // A read-only user may not reset.
        Registered reader = register("reader@example.org");
        assertThat(post("/api/v1/users/" + ADMIN + "/factor-reset", reader.session(), "{}").statusCode())
                .isEqualTo(403);
        // The reset ends the admin's sessions; the next sign-in registers again.
        assertThat(post("/api/v1/users/" + ADMIN + "/factor-reset", boss.session(), "{\"reason\":\"lost phone\"}")
                .statusCode()).isEqualTo(204);
        assertThat(get("/api/v1/me", admin.session()).statusCode()).isEqualTo(401);
        // D-182: after registering again the admin sees the notice of the reset, and marks it read.
        Registered again = register("admin@example.org");
        JsonNode notices = JSON.readTree(get("/api/v1/me/notices", again.session()).body());
        assertThat(notices.get("unread").asInt()).isEqualTo(1);
        assertThat(notices.get("items").get(0).get("kind").asText()).isEqualTo("factor_reset");
        assertThat(notices.toString()).doesNotContain("secret");
        HttpResponse<String> read = post("/api/v1/me/notices/read", again.session(), "{}");
        assertThat(read.body()).isEqualTo("{\"marked\":1}");
        assertThat(JSON.readTree(get("/api/v1/me/notices", again.session()).body()).get("unread").asInt())
                .isEqualTo(0);
    }

    private static byte[] base32(String text) {
        String alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int buffer = 0;
        int bits = 0;
        for (char c : text.toCharArray()) {
            buffer = (buffer << 5) | alphabet.indexOf(c);
            bits += 5;
            if (bits >= 8) {
                out.write((buffer >> (bits - 8)) & 0xff);
                bits -= 8;
            }
        }
        return out.toByteArray();
    }
}
