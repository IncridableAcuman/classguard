package uz.classguard.contract;

import static org.assertj.core.api.Assertions.assertThat;

import com.atlassian.oai.validator.OpenApiInteractionValidator;
import com.atlassian.oai.validator.model.Request;
import com.atlassian.oai.validator.model.SimpleRequest;
import com.atlassian.oai.validator.model.SimpleResponse;
import com.atlassian.oai.validator.report.ValidationReport;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.parser.OpenAPIV3Parser;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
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
 * Contract test of the server (ADR-024, D-134): every console route of the server is described in
 * {@code api/openapi.yaml}, every described route exists, and real HTTPS requests and answers of the insecure-test
 * build (the only build that completes a sign-in in M1) agree with the file. Permissions are not part of the file
 * and are tested elsewhere.
 */
class OpenApiContractTest {

    private static final Path FILE = Path.of("..", "api", "openapi.yaml").toAbsolutePath().normalize();
    private static final String PASSWORD = "contract test password";
    private static final Pattern USER_COOKIE = Pattern.compile("__Host-cg_user=([A-Za-z0-9_-]{43});");
    private static final Pattern OPERATOR_COOKIE = Pattern.compile("__Host-cg_operator=([A-Za-z0-9_-]{43});");

    private static TestMaterial material;
    private static TestDatabase database;
    private static ConfigurableApplicationContext server;
    private static HttpClient client;
    private static int port;
    private static OpenApiInteractionValidator validator;

    @BeforeAll
    static void start() {
        validator = OpenApiInteractionValidator.createForSpecificationUrl(FILE.toUri().toString()).build();
        material = TestMaterial.create().withTls();
        database = TestDatabase.dedicated("localhost");
        String hash = new PasswordHashing().hash(PASSWORD);
        try (TestStorage setup = new TestStorage(database, material)) {
            OrganizationId organization = ((CreationResult.Created) TestOrganizations
                    .creation(setup.storage(), TestAuditLogs.real())
                    .create(new NewOrganization("Contract Org", "contract-org", "owner@example.org", null),
                            new OperatorActor(UUID.randomUUID(), "Operator", null, "setup"))).organization();
            setup.storage().inOrganization(organization, Access.READ_WRITE, s -> s.update(
                    "INSERT INTO app.user_account (organization_id, id, email, name, role, state, password_hash,"
                            + " created_at, revision) VALUES (?, ?, 'user@example.org', 'User Name', 'owner',"
                            + " 'active', ?, now(), 1)", organization, UUID.randomUUID(), hash));
        }
        database.admin("classguard", "INSERT INTO app.operator_account (id, email, name, state, password_hash,"
                + " created_at, completed_at, revision) VALUES (gen_random_uuid(), 'operator@example.org',"
                + " 'Operator Name', 'active', '" + hash + "', now(), now(), 1);");
        database.admin("classguard", "INSERT INTO mark.test_mark (singleton) VALUES (true);");
        server = InsecureTestApplication.builder()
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

    /** The routes of the server under /api and /agent and the routes of the file are the same, with the same methods. */
    @Test
    void theFileDescribesExactlyTheRoutesOfTheServer() {
        Set<String> served = new TreeSet<>();
        server.getBean("requestMappingHandlerMapping", RequestMappingHandlerMapping.class).getHandlerMethods()
                .keySet().forEach(info -> info.getPatternValues().stream().filter(p -> p.startsWith("/api/") || p.startsWith("/agent/")
                        || p.startsWith("/room-devices/"))
                        .forEach(p -> info.getMethodsCondition().getMethods()
                                .forEach(m -> served.add(m.name() + " " + p))));
        OpenAPI file = new OpenAPIV3Parser().read(FILE.toString());
        Set<String> described = new TreeSet<>();
        file.getPaths().forEach((path, item) -> item.readOperationsMap().keySet()
                .forEach(method -> described.add(method.name() + " " + path)));
        assertThat(described).isNotEmpty().containsExactlyElementsOf(served);
    }

    @Test
    void userSignInMeAndSignOutAgreeWithTheFile() throws Exception {
        String origin = "https://localhost:" + port;
        String body = "{\"signInName\":\"contract-org\",\"email\":\"user@example.org\",\"password\":\"" + PASSWORD
                + "\"}";
        HttpResponse<String> signIn = exchange("POST", "/api/v1/session", body, origin, null, true);
        assertThat(signIn.statusCode()).isEqualTo(200);
        Matcher value = USER_COOKIE.matcher(String.join(" ", signIn.headers().allValues("Set-Cookie")));
        assertThat(value.find()).isTrue();
        String cookie = "__Host-cg_user=" + value.group(1);

        assertThat(exchange("GET", "/api/v1/me", null, null, cookie, true).statusCode()).isEqualTo(200);
        assertThat(exchange("DELETE", "/api/v1/session", null, origin, cookie, true).statusCode()).isEqualTo(204);
        assertThat(exchange("GET", "/api/v1/me", null, null, cookie, false).statusCode()).isEqualTo(401);
    }

    @Test
    void operatorSignInAndMeAgreeWithTheFile() throws Exception {
        String origin = "https://localhost:" + port;
        HttpResponse<String> signIn = exchange("POST", "/api/v1/operator-session",
                "{\"email\":\"operator@example.org\",\"password\":\"" + PASSWORD + "\"}", origin, null, true);
        assertThat(signIn.statusCode()).isEqualTo(200);
        Matcher value = OPERATOR_COOKIE.matcher(String.join(" ", signIn.headers().allValues("Set-Cookie")));
        assertThat(value.find()).isTrue();
        String cookie = "__Host-cg_operator=" + value.group(1);
        HttpResponse<String> me = exchange("GET", "/api/v1/me", null, null, cookie, true);
        assertThat(me.statusCode()).isEqualTo(200);
        assertThat(me.body()).contains("\"organization\":null").contains("platform_operator");
        exchange("DELETE", "/api/v1/session", null, origin, cookie, true);
    }

    /** The error answers of the routes have the error body of the file. */
    @Test
    void errorAnswersAgreeWithTheFile() throws Exception {
        String origin = "https://localhost:" + port;
        assertThat(exchange("POST", "/api/v1/session",
                "{\"signInName\":\"contract-org\",\"email\":\"user@example.org\",\"password\":\"wrong password\"}",
                origin, null, true).statusCode()).isEqualTo(401);
        assertThat(exchange("POST", "/api/v1/operator-session",
                "{\"email\":\"nobody@example.org\",\"password\":\"wrong password\"}", origin, null, true)
                .statusCode()).isEqualTo(401);
        assertThat(exchange("POST", "/api/v1/session", "{\"signInName\":", origin, null, false).statusCode())
                .isEqualTo(400);
        assertThat(exchange("POST", "/api/v1/session", "{}", "https://other.example", null, false).statusCode())
                .isEqualTo(403);
        assertThat(exchange("POST", "/api/v1/session", "{\"signInName\":\"contract-org\",\"email\":"
                + "\"user@example.org\",\"password\":\"" + PASSWORD + "\",\"role\":\"owner\"}", origin, null, false)
                .statusCode()).as("AT-084: an unknown field is refused, even with the correct password").isEqualTo(400);
        assertThat(exchange("POST", "/api/v1/operator-session", "{\"email\":1,\"password\":true}", origin, null,
                false).statusCode()).as("AT-084: a value of the wrong type is refused").isEqualTo(400);
        assertThat(exchange("GET", "/api/v1/me", null, null, null, false).statusCode()).isEqualTo(401);
        assertThat(exchange("DELETE", "/api/v1/session", null, origin, null, false).statusCode()).isEqualTo(401);
    }

    /**
     * Sends one request and checks the answer against the file; with {@code validRequest} also the request itself
     * (requests that are wrong on purpose are checked only by their answer).
     */
    private static HttpResponse<String> exchange(String method, String path, String body, String origin,
            String cookie, boolean validRequest) throws Exception {
        HttpRequest.Builder http = HttpRequest.newBuilder(URI.create("https://localhost:" + port + path))
                .timeout(Duration.ofSeconds(30))
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(body));
        SimpleRequest.Builder request = new SimpleRequest.Builder(method, path);
        if (body != null) {
            http.header("Content-Type", "application/json");
            request.withHeader("Content-Type", "application/json").withBody(body);
        }
        if (origin != null) {
            http.header("Origin", origin);
            request.withHeader("Origin", origin);
        }
        if (cookie != null) {
            http.header("Cookie", cookie);
            request.withHeader("Cookie", cookie);
        }
        HttpResponse<String> answer = client.send(http.build(), HttpResponse.BodyHandlers.ofString());
        SimpleResponse.Builder response = SimpleResponse.Builder.status(answer.statusCode());
        answer.headers().firstValue("Content-Type").ifPresent(response::withContentType);
        if (!answer.body().isEmpty()) {
            response.withBody(answer.body());
        }
        ValidationReport report = validRequest ? validator.validate(request.build(), response.build())
                : validator.validateResponse(path, Request.Method.valueOf(method.toUpperCase(Locale.ROOT)),
                        response.build());
        assertThat(report.getMessages()).as(method + " " + path + " " + answer.statusCode()).isEmpty();
        return answer;
    }
}
