package uz.classguard.identity.internal.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.ConfigurableApplicationContext;
import uz.classguard.audit.internal.TestAuditLogs;
import uz.classguard.identity.internal.password.PasswordHashing;
import uz.classguard.insecure.InsecureTestApplication;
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
 * Own sessions, own sign-in history and forced sign-out over HTTPS in the insecure-test build (D-184): a user sees
 * only own sessions with address and browser, ends one or all others, an owner ends another user's sessions, a foreign
 * or unknown id is 404, a read-only user may not force a sign-out, and the history shows failures and successes.
 */
class AccountSecurityRouteTest {

    private static final String PASSWORD = "account security password";
    private static final Pattern COOKIE = Pattern.compile("__Host-cg_user=([A-Za-z0-9_-]{43});");
    private static final String FIREFOX = "Mozilla/5.0 (X11; Linux x86_64; rv:140.0) Gecko/20100101 Firefox/140.0";
    private static final ObjectMapper JSON = new ObjectMapper();

    private static TestMaterial material;
    private static TestDatabase database;
    private static ConfigurableApplicationContext server;
    private static HttpClient client;
    private static int port;
    private static final UUID OWNER = UUID.randomUUID();
    private static final UUID ADMIN = UUID.randomUUID();
    private static final UUID READER = UUID.randomUUID();
    private static final UUID FOREIGN = UUID.randomUUID();

    @BeforeAll
    static void start() {
        material = TestMaterial.create().withTls();
        database = TestDatabase.dedicated("localhost");
        String hash = new PasswordHashing().hash(PASSWORD);
        try (TestStorage setup = new TestStorage(database, material)) {
            OrganizationId first = organization(setup, "security-org");
            user(setup, first, OWNER, "owner@example.org", "owner", hash);
            user(setup, first, ADMIN, "admin@example.org", "it_administrator", hash);
            user(setup, first, READER, "reader@example.org", "read_only", hash);
            OrganizationId second = organization(setup, "other-org");
            user(setup, second, FOREIGN, "owner@example.org", "owner", hash);
        }
        database.admin("classguard", "INSERT INTO mark.test_mark (singleton) VALUES (true);");
        server = InsecureTestApplication.builder()
                .run(material.validArguments(0, database).toArray(String[]::new));
        port = Integer.parseInt(server.getEnvironment().getProperty("local.server.port"));
        client = TestHttps.client(material.caCertificate());
    }

    private static OrganizationId organization(TestStorage setup, String name) {
        return ((CreationResult.Created) TestOrganizations.creation(setup.storage(), TestAuditLogs.real())
                .create(new NewOrganization("Org " + name, name, "first@example.org", null),
                        new OperatorActor(UUID.randomUUID(), "Operator", null, "setup"))).organization();
    }

    private static void user(TestStorage setup, OrganizationId organization, UUID id, String email, String role,
            String hash) {
        setup.storage().inOrganization(organization, Access.READ_WRITE, s -> s.update(
                "INSERT INTO app.user_account (organization_id, id, email, name, role, state, password_hash,"
                        + " created_at, revision) VALUES (?, ?, ?, 'User Name', ?, 'active', ?, now(), 1)",
                organization, id, email, role, hash));
    }

    @AfterAll
    static void stop() {
        server.close();
        database.close();
        material.close();
    }

    private static HttpRequest.Builder request(String path, String cookie) {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("https://localhost:" + port + path))
                .timeout(Duration.ofSeconds(30)).header("Origin", "https://localhost:" + port);
        if (cookie != null) {
            request.header("Cookie", cookie);
        }
        return request;
    }

    private static HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> signIn(String organization, String email, String password)
            throws Exception {
        return send(request("/api/v1/session", null).header("User-Agent", FIREFOX)
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(
                        "{\"signInName\":\"" + organization + "\",\"email\":\"" + email + "\",\"password\":\""
                                + password + "\"}")));
    }

    private static String session(String organization, String email) throws Exception {
        HttpResponse<String> response = signIn(organization, email, PASSWORD);
        assertThat(response.statusCode()).isEqualTo(200);
        Matcher value = COOKIE.matcher(String.join(" ", response.headers().allValues("Set-Cookie")));
        assertThat(value.find()).isTrue();
        return "__Host-cg_user=" + value.group(1);
    }

    private static int me(String cookie) throws Exception {
        return send(request("/api/v1/me", cookie).GET()).statusCode();
    }

    private static JsonNode items(String path, String cookie) throws Exception {
        HttpResponse<String> response = send(request(path, cookie).GET());
        assertThat(response.statusCode()).isEqualTo(200);
        return JSON.readTree(response.body()).get("items");
    }

    @Test
    void aUserSeesAndEndsOwnSessions() throws Exception {
        String first = session("security-org", "owner@example.org");
        String second = session("security-org", "owner@example.org");
        String other = session("security-org", "admin@example.org");

        JsonNode sessions = items("/api/v1/me/sessions", second);
        assertThat(sessions.size()).isGreaterThanOrEqualTo(2);
        int current = 0;
        for (JsonNode s : sessions) {
            assertThat(s.get("browser").asText()).isEqualTo("Firefox on Linux");
            assertThat(s.get("networkAddress").asText()).isEqualTo("127.0.0.1");
            current += s.get("current").asBoolean() ? 1 : 0;
        }
        assertThat(current).isEqualTo(1);

        // A foreign or unknown id is 404; another user's session is not reachable.
        assertThat(send(request("/api/v1/me/sessions/" + UUID.randomUUID(), second).DELETE()).statusCode())
                .isEqualTo(404);
        assertThat(send(request("/api/v1/me/sessions/not-an-id", second).DELETE()).statusCode()).isEqualTo(404);
        String otherId = items("/api/v1/me/sessions", other).get(0).get("id").asText();
        assertThat(send(request("/api/v1/me/sessions/" + otherId, second).DELETE()).statusCode()).isEqualTo(404);
        assertThat(me(other)).isEqualTo(200);

        // End all others: the first session ends, the current stays.
        HttpResponse<String> others = send(request("/api/v1/me/sessions", second).DELETE());
        assertThat(others.statusCode()).isEqualTo(200);
        assertThat(JSON.readTree(others.body()).get("ended").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(me(first)).isEqualTo(401);
        assertThat(me(second)).isEqualTo(200);

        // Ending the current session clears the cookie.
        String currentId = items("/api/v1/me/sessions", second).get(0).get("id").asText();
        HttpResponse<String> ended = send(request("/api/v1/me/sessions/" + currentId, second).DELETE());
        assertThat(ended.statusCode()).isEqualTo(204);
        assertThat(String.join(" ", ended.headers().allValues("Set-Cookie"))).contains("__Host-cg_user=;");
        assertThat(me(second)).isEqualTo(401);
    }

    @Test
    void anOwnerEndsTheSessionsOfAnotherUser() throws Exception {
        String owner = session("security-org", "owner@example.org");
        String admin = session("security-org", "admin@example.org");
        String reader = session("security-org", "reader@example.org");

        assertThat(send(request("/api/v1/users/" + ADMIN + "/sessions", reader).DELETE()).statusCode())
                .isEqualTo(403);
        assertThat(me(admin)).isEqualTo(200);

        HttpResponse<String> forced = send(request("/api/v1/users/" + ADMIN + "/sessions", owner).DELETE());
        assertThat(forced.statusCode()).isEqualTo(200);
        assertThat(JSON.readTree(forced.body()).get("ended").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(me(admin)).isEqualTo(401);
        assertThat(me(owner)).isEqualTo(200);

        // A user of another organization and an unknown user look the same.
        assertThat(send(request("/api/v1/users/" + FOREIGN + "/sessions", owner).DELETE()).statusCode())
                .isEqualTo(404);
        assertThat(send(request("/api/v1/users/" + UUID.randomUUID() + "/sessions", owner).DELETE())
                .statusCode()).isEqualTo(404);

        // For the own account the current session stays.
        assertThat(send(request("/api/v1/users/" + OWNER + "/sessions", owner).DELETE()).statusCode())
                .isEqualTo(200);
        assertThat(me(owner)).isEqualTo(200);
    }

    @Test
    void theHistoryShowsOwnFailuresAndSuccesses() throws Exception {
        assertThat(signIn("security-org", "reader@example.org", "wrong password here").statusCode())
                .isEqualTo(401);
        String reader = session("security-org", "reader@example.org");
        JsonNode history = items("/api/v1/me/sign-ins", reader);
        List<String> actions = new ArrayList<>();
        for (JsonNode e : history) {
            actions.add(e.get("action").asText() + "/" + e.get("result").asText() + "/"
                    + (e.get("reason").isNull() ? "-" : e.get("reason").asText()));
        }
        assertThat(actions).contains("signin.succeeded/success/-", "signin.failed/refused/wrong_password");
        // Another user's history is not mixed in.
        JsonNode admin = items("/api/v1/me/sign-ins", session("security-org", "admin@example.org"));
        for (JsonNode e : admin) {
            assertThat(e.get("reason").isNull() || !"wrong_password".equals(e.get("reason").asText())).isTrue();
        }
    }
}
