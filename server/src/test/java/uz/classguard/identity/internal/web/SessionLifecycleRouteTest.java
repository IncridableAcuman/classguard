package uz.classguard.identity.internal.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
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
 * Sessions over HTTPS in the separate insecure-test build on a database with the test mark (SECURITY_ARCHITECTURE
 * §2, §2.2):
 * AT-001 API part (ends with {@code GET /api/v1/me}), AT-007 parts without the controlled clock and the operator
 * (the time limits are covered by {@code ConsoleSessionsTest}), FR-IAM-004/1, /4.
 */
@ExtendWith(OutputCaptureExtension.class)
class SessionLifecycleRouteTest {

    private static final String PASSWORD = "lifecycle test password";
    private static final Pattern COOKIE = Pattern.compile("__Host-cg_user=([A-Za-z0-9_-]{43});");
    private static final Pattern OPERATOR_COOKIE = Pattern.compile("__Host-cg_operator=([A-Za-z0-9_-]{43});");

    private static TestMaterial material;
    private static TestDatabase database;
    private static ConfigurableApplicationContext server;
    private static HttpClient client;
    private static int port;
    private static OrganizationId first;

    @BeforeAll
    static void start() {
        material = TestMaterial.create().withTls();
        database = TestDatabase.dedicated("localhost");
        String hash = new PasswordHashing().hash(PASSWORD);
        try (TestStorage setup = new TestStorage(database, material)) {
            first = organization(setup, "first-org", "owner", hash);
            organization(setup, "second-org", "read_only", hash);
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

    private static OrganizationId organization(TestStorage setup, String name, String role, String hash) {
        OrganizationId organization = ((CreationResult.Created) TestOrganizations
                .creation(setup.storage(), TestAuditLogs.real())
                .create(new NewOrganization("Org " + name, name, "owner@example.org", null),
                        new OperatorActor(UUID.randomUUID(), "Operator", null, "setup"))).organization();
        setup.storage().inOrganization(organization, Access.READ_WRITE, s -> s.update(
                "INSERT INTO app.user_account (organization_id, id, email, name, role, state, password_hash,"
                        + " created_at, revision) VALUES (?, ?, 'user@example.org', 'User Name', ?, 'active', ?,"
                        + " now(), 1)", organization, UUID.randomUUID(), role, hash));
        return organization;
    }

    @AfterAll
    static void stop() {
        server.close();
        database.close();
        material.close();
    }

    private static HttpRequest.Builder request(String path, String cookie) {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("https://localhost:" + port + path))
                .timeout(Duration.ofSeconds(30));
        if (cookie != null) {
            request.header("Cookie", cookie);
        }
        return request;
    }

    private static HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> signIn(String organization, String password, String cookie)
            throws Exception {
        return send(request("/api/v1/session", cookie).header("Origin", "https://localhost:" + port)
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(
                        "{\"signInName\":\"" + organization + "\",\"email\":\"user@example.org\",\"password\":\""
                                + password + "\"}")));
    }

    /** Signs in and returns the cookie header for the new session. */
    private static String session(String organization, String earlierCookie) throws Exception {
        HttpResponse<String> response = signIn(organization, PASSWORD, earlierCookie);
        assertThat(response.statusCode()).isEqualTo(200);
        Matcher value = COOKIE.matcher(String.join(" ", response.headers().allValues("Set-Cookie")));
        assertThat(value.find()).isTrue();
        return "__Host-cg_user=" + value.group(1);
    }

    private static HttpResponse<String> operatorSignIn(String password, String cookie) throws Exception {
        return send(request("/api/v1/operator-session", cookie).header("Origin", "https://localhost:" + port)
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(
                        "{\"email\":\"Operator@Example.org\",\"password\":\"" + password + "\"}")));
    }

    /** Signs in as operator and returns the cookie header for the new session. */
    private static String operatorSession(String earlierCookie) throws Exception {
        HttpResponse<String> response = operatorSignIn(PASSWORD, earlierCookie);
        assertThat(response.statusCode()).isEqualTo(200);
        Matcher value = OPERATOR_COOKIE.matcher(String.join(" ", response.headers().allValues("Set-Cookie")));
        assertThat(value.find()).isTrue();
        return "__Host-cg_operator=" + value.group(1);
    }

    private static HttpResponse<String> me(String cookie) throws Exception {
        return send(request("/api/v1/me", cookie).GET());
    }

    private static HttpResponse<String> signOut(String cookie, boolean origin) throws Exception {
        HttpRequest.Builder request = request("/api/v1/session", cookie).DELETE();
        if (origin) {
            request.header("Origin", "https://localhost:" + port);
        }
        return send(request);
    }

    @Test
    void aCompleteSignInSetsTheCookieAndMeShowsTheUser() throws Exception {
        HttpResponse<String> response = signIn("First-Org", PASSWORD, null);
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("{\"nextStep\":\"none\"}");
        assertThat(response.headers().firstValue(InsecureTestApplication.WARNING_HEADER)).hasValue("insecure-test");
        String setCookie = response.headers().firstValue("Set-Cookie").orElseThrow();
        assertThat(setCookie).matches("__Host-cg_user=[A-Za-z0-9_-]{43}; Max-Age=43200; Path=/; Secure; HttpOnly;"
                + " SameSite=Strict");
        assertThat(setCookie).doesNotContainIgnoringCase("domain");
        assertThat(response.headers().allValues("Set-Cookie")).anySatisfy(c -> assertThat(c).matches(
                "__Host-cg_browser=[A-Za-z0-9_-]{43}; Max-Age=7776000; Path=/; Secure; HttpOnly; SameSite=Strict"));

        HttpResponse<String> me = me(setCookie.substring(0, setCookie.indexOf(';')));
        assertThat(me.statusCode()).isEqualTo(200);
        assertThat(me.body()).contains("\"organization\":{\"id\":\"" + first.value()
                + "\",\"name\":\"Org first-org\",\"signInName\":\"first-org\",\"kind\":\"school\"}")
                .contains("\"name\":\"User Name\",\"email\":\"user@example.org\"")
                .contains("\"role\":\"owner\"")
                .contains("\"permissions\":[\"audit.read\",\"data.export\",\"device.enroll\",\"device.manage\","
                        + "\"device.read\",\"group.manage\",\"organization.manage\",\"policy.manage\",\"policy.read\",\"user.manage\"]")
                .contains("\"sessionEndsAt\":\"").contains("\"notices\":[]");
    }

    @Test
    void theRoleOfAReadOnlyOperatorHasOnlyReadingPermissions() throws Exception {
        HttpResponse<String> me = me(session("second-org", null));
        assertThat(me.body()).contains("\"role\":\"read_only_operator\"")
                .contains("\"permissions\":[\"device.read\",\"policy.read\"]");
    }

    /** FR-IAM-004/1: after sign-out the old session is refused; the cookie is removed. */
    @Test
    void signOutEndsTheSession() throws Exception {
        String cookie = session("first-org", null);
        HttpResponse<String> forged = signOut(cookie, false);
        assertThat(forged.statusCode()).isEqualTo(403);
        assertThat(me(cookie).statusCode()).isEqualTo(200);

        HttpResponse<String> out = signOut(cookie, true);
        assertThat(out.statusCode()).isEqualTo(204);
        assertThat(out.headers().firstValue("Set-Cookie")).hasValue(
                "__Host-cg_user=; Max-Age=0; Path=/; Secure; HttpOnly; SameSite=Strict");
        HttpResponse<String> after = me(cookie);
        assertThat(after.statusCode()).isEqualTo(401);
        assertThat(after.body()).contains("\"code\":\"session_ended\"");
        assertThat(signOut(cookie, true).statusCode()).isEqualTo(401);
    }

    /**
     * FR-IAM-004/4, AT-007: each complete sign-in in a browser ends its earlier session, also of another
     * organization; a refused sign-in ends nothing; another browser stays signed in.
     */
    @Test
    void aCompleteSignInEndsTheEarlierSessionOfThisBrowserOnly() throws Exception {
        String otherBrowser = session("first-org", null);
        String a = session("first-org", null);
        String b = session("first-org", a);
        assertThat(me(a).statusCode()).isEqualTo(401);
        assertThat(me(b).statusCode()).isEqualTo(200);

        String c = session("second-org", b);
        assertThat(me(b).statusCode()).isEqualTo(401);
        assertThat(me(c).body()).contains("\"signInName\":\"second-org\"");

        HttpResponse<String> refused = signIn("first-org", "wrong password", c);
        assertThat(refused.statusCode()).isEqualTo(401);
        assertThat(refused.headers().allValues("Set-Cookie")).isEmpty();
        assertThat(me(c).statusCode()).isEqualTo(200);
        assertThat(me(otherBrowser).statusCode()).isEqualTo(200);
    }

    /** SECURITY_ARCHITECTURE §2: with both session cookies, the session ends, both cookies are removed, 401. */
    @Test
    void bothSessionCookiesEndTheSession() throws Exception {
        String cookie = session("first-org", null);
        HttpResponse<String> both = me(cookie + "; __Host-cg_operator=" + "A".repeat(43));
        assertThat(both.statusCode()).isEqualTo(401);
        assertThat(both.body()).contains("\"code\":\"session_ended\"");
        assertThat(both.headers().allValues("Set-Cookie")).containsExactlyInAnyOrder(
                "__Host-cg_user=; Max-Age=0; Path=/; Secure; HttpOnly; SameSite=Strict",
                "__Host-cg_operator=; Max-Age=0; Path=/; Secure; HttpOnly; SameSite=Strict");
        assertThat(me(cookie).statusCode()).isEqualTo(401);
    }

    /** AT-007: the known-browser cookie alone or an invented value opens no session. */
    @Test
    void otherCookiesOpenNoSession() throws Exception {
        assertThat(me("__Host-cg_browser=" + "B".repeat(43)).statusCode()).isEqualTo(401);
        assertThat(me("__Host-cg_user=" + "C".repeat(43)).statusCode()).isEqualTo(401);
        assertThat(me("__Host-cg_operator=" + "D".repeat(43)).statusCode()).isEqualTo(401);
        assertThat(me(null).statusCode()).isEqualTo(401);
    }

    /** FR-IAM-004, security: the session value is in no log line. */
    @Test
    void theSessionValueIsInNoLogLine(CapturedOutput output) throws Exception {
        String cookie = session("first-org", null);
        me(cookie);
        signOut(cookie, true);
        assertThat(output.getAll()).doesNotContain(cookie.substring("__Host-cg_user=".length()));
    }

    @Test
    void anOperatorSignsInSeesMeAndSignsOut() throws Exception {
        HttpResponse<String> wrong = operatorSignIn("wrong password", null);
        HttpResponse<String> userWrong = signIn("first-org", "wrong password", null);
        assertThat(wrong.statusCode()).isEqualTo(401);
        assertThat(wrong.body().replaceAll("\"requestId\":\"[^\"]*\"", ""))
                .isEqualTo(userWrong.body().replaceAll("\"requestId\":\"[^\"]*\"", ""));

        String cookie = operatorSession(null);
        HttpResponse<String> me = me(cookie);
        assertThat(me.statusCode()).isEqualTo(200);
        assertThat(me.body()).contains("\"name\":\"Operator Name\",\"email\":\"operator@example.org\"")
                .contains("\"organization\":null").contains("\"role\":\"platform_operator\"")
                .contains("\"permissions\":[\"org.manage\",\"release.manage\",\"service.view\"]");

        HttpResponse<String> out = signOut(cookie, true);
        assertThat(out.statusCode()).isEqualTo(204);
        assertThat(out.headers().firstValue("Set-Cookie")).hasValue(
                "__Host-cg_operator=; Max-Age=0; Path=/; Secure; HttpOnly; SameSite=Strict");
        assertThat(me(cookie).statusCode()).isEqualTo(401);
    }

    /** D-55, FR-IAM-004/4: a complete sign-in of either kind ends the earlier session of the other kind. */
    @Test
    void aSignInOfOneKindEndsTheEarlierSessionOfTheOtherKind() throws Exception {
        String user = session("first-org", null);
        HttpResponse<String> asOperator = operatorSignIn(PASSWORD, user);
        assertThat(asOperator.headers().allValues("Set-Cookie"))
                .contains("__Host-cg_user=; Max-Age=0; Path=/; Secure; HttpOnly; SameSite=Strict");
        assertThat(me(user).statusCode()).isEqualTo(401);

        String operator = operatorSession(null);
        String again = session("first-org", operator);
        assertThat(me(operator).statusCode()).isEqualTo(401);
        assertThat(me(again).statusCode()).isEqualTo(200);

        HttpResponse<String> refused = operatorSignIn("wrong password", again);
        assertThat(refused.statusCode()).isEqualTo(401);
        assertThat(me(again).statusCode()).as("a refused sign-in ends nothing").isEqualTo(200);
    }

    /** SECURITY_ARCHITECTURE §2: with two valid session cookies, both sessions end. */
    @Test
    void twoValidSessionCookiesEndBothSessions() throws Exception {
        String user = session("first-org", null);
        String operator = operatorSession(null);
        assertThat(me(user + "; " + operator).statusCode()).isEqualTo(401);
        assertThat(me(user).statusCode()).isEqualTo(401);
        assertThat(me(operator).statusCode()).isEqualTo(401);
    }
}
