package uz.classguard.identity.internal.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ConfigurableApplicationContext;
import uz.classguard.ClassGuardApplication;
import uz.classguard.audit.internal.TestAuditLogs;
import uz.classguard.identity.internal.password.PasswordHashing;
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
 * {@code POST /api/v1/session} in the normal program over HTTPS (FR-IAM-001/2, /5, /6; SECURITY_ARCHITECTURE §2,
 * §2.2; AT-001 API part up to the password step, AT-004 build part, AT-084 API part).
 */
@ExtendWith(OutputCaptureExtension.class)
class SessionRouteTest {

    private static final String PASSWORD = "route test password";

    private static TestMaterial material;
    private static TestDatabase database;
    private static ConfigurableApplicationContext server;
    private static HttpClient client;
    private static int port;

    @BeforeAll
    static void start() {
        material = TestMaterial.create().withTls();
        database = TestDatabase.dedicated("localhost");
        try (TestStorage setup = new TestStorage(database, material)) {
            OrganizationId organization = ((CreationResult.Created) TestOrganizations
                    .creation(setup.storage(), TestAuditLogs.real())
                    .create(new NewOrganization("Route", "route-org", "owner@example.org", null),
                            new OperatorActor(UUID.randomUUID(), "Operator", null, "setup"))).organization();
            String hash = new PasswordHashing().hash(PASSWORD);
            setup.storage().inOrganization(organization, Access.READ_WRITE, s -> s.update(
                    "INSERT INTO app.user_account (organization_id, id, email, name, role, state, password_hash,"
                            + " created_at, revision) VALUES (?, ?, 'user@example.org', 'U', 'owner', 'active', ?,"
                            + " now(), 1)", organization, UUID.randomUUID(), hash));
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

    private static HttpResponse<String> post(String path, String origin, String type, String body) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("https://localhost:" + port + path))
                .timeout(Duration.ofSeconds(30)).POST(HttpRequest.BodyPublishers.ofString(body));
        if (origin != null) {
            request.header("Origin", origin);
        }
        if (type != null) {
            request.header("Content-Type", type);
        }
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> signIn(String name, String email, String password) throws Exception {
        return post("/api/v1/session", "https://localhost:" + port, "application/json",
                "{\"signInName\":\"" + name + "\",\"email\":\"" + email + "\",\"password\":\"" + password + "\"}");
    }

    private static String withoutRequestId(String body) {
        return body.replaceAll("\"requestId\":\"[^\"]*\"", "");
    }

    @Test
    void theCorrectPasswordGivesTheNextStepAndNoSession() throws Exception {
        HttpResponse<String> response = signIn("Route-Org", "User@Example.org", PASSWORD);
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("{\"nextStep\":\"register_factor\"}");
        // D-181: only the cookie of the pending second step, never a session cookie.
        assertThat(response.headers().allValues("Set-Cookie")).singleElement().asString()
                .startsWith("__Host-cg_signin_step=").contains("HttpOnly").contains("Max-Age=300");
        assertThat(database.admin("classguard", "SELECT count(*) FROM app.user_session;")).isEqualTo("0");
    }

    @Test
    void everyRefusalIsTheSame401WithoutWaitingTime() throws Exception {
        HttpResponse<String> wrong = signIn("route-org", "user@example.org", "wrong password");
        HttpResponse<String> unknownAccount = signIn("route-org", "nobody@example.org", PASSWORD);
        HttpResponse<String> unknownOrganization = signIn("no-such-org", "user@example.org", PASSWORD);
        HttpResponse<String> wrongForm = signIn("x", "not an address", "p");
        for (HttpResponse<String> response : List.of(wrong, unknownAccount, unknownOrganization, wrongForm)) {
            assertThat(response.statusCode()).isEqualTo(401);
            assertThat(withoutRequestId(response.body()))
                    .isEqualTo(withoutRequestId(wrong.body())).contains("\"code\":\"sign_in_refused\"");
            assertThat(response.headers().firstValue("Retry-After")).isEmpty();
            assertThat(response.headers().allValues("Set-Cookie")).isEmpty();
            assertThat(response.body()).contains("\"requestId\":\"" + response.headers().firstValue("X-Request-Id")
                    .orElseThrow() + "\"");
        }
    }

    @Test
    void changingRequestsNeedTheExactOriginAndJson() throws Exception {
        String body = "{\"signInName\":\"route-org\",\"email\":\"user@example.org\",\"password\":\"x\"}";
        HttpResponse<String> noOrigin = post("/api/v1/session", null, "application/json", body);
        HttpResponse<String> otherOrigin = post("/api/v1/session", "https://evil.example", "application/json", body);
        HttpResponse<String> otherPort = post("/api/v1/session", "https://localhost:1", "application/json", body);
        for (HttpResponse<String> response : List.of(noOrigin, otherOrigin, otherPort)) {
            assertThat(response.statusCode()).isEqualTo(403);
            assertThat(response.body()).contains("\"code\":\"origin_refused\"");
        }
        HttpResponse<String> text = post("/api/v1/session", "https://localhost:" + port, "text/plain", body);
        assertThat(text.statusCode()).isEqualTo(415);
        assertThat(text.body()).contains("\"code\":\"unsupported_type\"");
        HttpResponse<String> malformed = post("/api/v1/session", "https://localhost:" + port, "application/json",
                "{not json");
        assertThat(malformed.statusCode()).isEqualTo(400);
        assertThat(malformed.body()).contains("\"code\":\"malformed\"");
    }

    @Test
    void routesWithoutASessionAreRefusedAndHeadersAreSet() throws Exception {
        HttpResponse<String> me = client.send(HttpRequest.newBuilder(URI.create("https://localhost:" + port
                + "/api/v1/me")).timeout(Duration.ofSeconds(30)).GET().build(), HttpResponse.BodyHandlers.ofString());
        assertThat(me.statusCode()).isEqualTo(401);
        assertThat(me.body()).contains("\"code\":\"session_ended\"");
        HttpResponse<String> response = signIn("route-org", "user@example.org", "wrong");
        assertThat(response.headers().firstValue("Strict-Transport-Security")).hasValueSatisfying(
                v -> assertThat(v).contains("max-age=31536000"));
        assertThat(response.headers().firstValue("X-Content-Type-Options")).hasValue("nosniff");
        assertThat(response.headers().firstValue("X-Frame-Options")).hasValue("DENY");
        assertThat(response.headers().firstValue("Referrer-Policy")).hasValue("same-origin");
        assertThat(response.headers().firstValue("Cache-Control")).hasValueSatisfying(
                v -> assertThat(v).contains("no-store"));
        assertThat(response.headers().firstValue("Content-Security-Policy")).hasValueSatisfying(
                v -> assertThat(v).contains("default-src 'self'"));
    }

    @Test
    void theLogHasNoDefaultCredentialAndNoTypedValue(CapturedOutput output) throws Exception {
        signIn("route-org", "user@example.org", "typed-secret-value");
        assertThat(output.getAll()).doesNotContainIgnoringCase("generated security password")
                .doesNotContain("typed-secret-value").doesNotContain(PASSWORD);
    }
}
