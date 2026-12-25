package uz.classguard;

import static org.assertj.core.api.Assertions.assertThat;

import fixture.web.UnexpectedFailureController;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ConfigurableApplicationContext;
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
 * NFR-SEC-006, AT-084, SRS §6.1 error codes: hostile and oversized input gives 4xx, never 5xx, and is never executed
 * or echoed; an unexpected failure gives 500 {@code unexpected} with a request number and no internal detail.
 * Normal program over HTTPS with the real database.
 */
@ExtendWith(OutputCaptureExtension.class)
class ErrorResponseTest {

    private static final String PASSWORD = "error test password";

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
                    .create(new NewOrganization("Error Org", "error-org", "owner@example.org", null),
                            new OperatorActor(UUID.randomUUID(), "Operator", null, "setup"))).organization();
            String hash = new PasswordHashing().hash(PASSWORD);
            setup.storage().inOrganization(organization, Access.READ_WRITE, s -> s.update(
                    "INSERT INTO app.user_account (organization_id, id, email, name, role, state, password_hash,"
                            + " created_at, revision) VALUES (?, ?, 'user@example.org', 'U', 'owner', 'active', ?,"
                            + " now(), 1)", organization, UUID.randomUUID(), hash));
        }
        server = new SpringApplicationBuilder(ClassGuardApplication.class, UnexpectedFailureController.class)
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

    private static HttpResponse<String> signIn(String body) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create("https://localhost:" + port + "/api/v1/session"))
                .timeout(Duration.ofSeconds(30)).header("Origin", "https://localhost:" + port)
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body)).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private static String body(String name, String email, String password) {
        return "{\"signInName\":\"" + name + "\",\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
    }

    /** SQL text in every field is data: the same neutral 401, nothing echoed, nothing changed. */
    @Test
    void sqlAndScriptTextIsOnlyData() throws Exception {
        String[] hostile = {"x' OR '1'='1", "a@example.org'; DROP TABLE app.user_account; --",
                "<script>alert(1)</script>", "error-org\\u0000", "' UNION SELECT password_hash FROM app.user_account --"};
        for (String value : hostile) {
            for (HttpResponse<String> answer : java.util.List.of(signIn(body(value, "user@example.org", PASSWORD)),
                    signIn(body("error-org", value, PASSWORD)), signIn(body("error-org", "user@example.org", value)))) {
                assertThat(answer.statusCode()).as(value).isEqualTo(401);
                assertThat(answer.body()).contains("\"code\":\"sign_in_refused\"").doesNotContain("script")
                        .doesNotContain("SELECT").doesNotContain("DROP");
            }
        }
        assertThat(database.admin("classguard", "SELECT count(*) FROM app.user_account;")).as("nothing executed")
                .isEqualTo("1");
    }

    /** Long values within the request limit are refused like any wrong value, never with 5xx. */
    @Test
    void longValuesGiveTheNeutral401() throws Exception {
        String longText = "a".repeat(100_000);
        for (String body : new String[] {body(longText, "user@example.org", PASSWORD),
                body("error-org", longText + "@example.org", PASSWORD), body("error-org", "user@example.org", longText)}) {
            HttpResponse<String> answer = signIn(body);
            assertThat(answer.statusCode()).isEqualTo(401);
        }
    }

    /** NFR-SEC-006: the largest request is 1 MB; a larger one gets 413 too_large, also without a length. */
    @Test
    void aRequestAboveOneMegabyteGets413() throws Exception {
        String large = body("error-org", "user@example.org", "a".repeat(1_100_000));
        HttpResponse<String> answer = signIn(large);
        assertThat(answer.statusCode()).isEqualTo(413);
        assertThat(answer.body()).contains("\"code\":\"too_large\"").contains("\"requestId\"");

        byte[] bytes = large.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        HttpResponse<String> chunked = client.send(HttpRequest.newBuilder(
                URI.create("https://localhost:" + port + "/api/v1/session")).timeout(Duration.ofSeconds(30))
                .header("Origin", "https://localhost:" + port).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofInputStream(() -> new java.io.ByteArrayInputStream(bytes)))
                .build(), HttpResponse.BodyHandlers.ofString());
        assertThat(chunked.statusCode()).as("without Content-Length").isEqualTo(413);

        String small = body("error-org", "user@example.org", "wrong");
        HttpResponse<String> smallChunked = client.send(HttpRequest.newBuilder(
                URI.create("https://localhost:" + port + "/api/v1/session")).timeout(Duration.ofSeconds(30))
                .header("Origin", "https://localhost:" + port).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofInputStream(() -> new java.io.ByteArrayInputStream(
                        small.getBytes(java.nio.charset.StandardCharsets.UTF_8)))).build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(smallChunked.statusCode()).as("a small body without length is still read").isEqualTo(401);
    }

    /** SRS §6.1: an unexpected failure gives 500 unexpected with the request number and no internal detail. */
    @Test
    void anUnexpectedFailureShowsNoInternalDetail(CapturedOutput output) throws Exception {
        HttpResponse<String> answer = client.send(HttpRequest.newBuilder(
                URI.create("https://localhost:" + port + "/test/failure")).timeout(Duration.ofSeconds(30)).GET()
                .build(), HttpResponse.BodyHandlers.ofString());
        assertThat(answer.statusCode()).isEqualTo(500);
        assertThat(answer.body()).contains("\"code\":\"unexpected\"").contains("\"requestId\"")
                .doesNotContain("internal-detail").doesNotContainIgnoringCase("exception")
                .doesNotContain("jdbc").doesNotContain("classguard_app").doesNotContain("at uz.");
    }

    /**
     * A known route with a method it does not have, without a session: the route rules answer first with 401
     * {@code session_ended} (part 8: everything but the sign-in routes needs a session), no framework detail.
     */
    @Test
    void aWrongMethodGivesA4xxWithoutFrameworkDetail() throws Exception {
        HttpResponse<String> answer = client.send(HttpRequest.newBuilder(
                URI.create("https://localhost:" + port + "/api/v1/session")).timeout(Duration.ofSeconds(30))
                .header("Origin", "https://localhost:" + port).header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString("{}")).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(answer.statusCode()).isEqualTo(401);
        assertThat(answer.body()).contains("\"code\":\"session_ended\"").doesNotContainIgnoringCase("exception")
                .doesNotContain("Spring")
                .doesNotContain("at org.");
    }
}
