package uz.classguard;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ConfigurableApplicationContext;
import uz.classguard.platform.internal.storage.StructureVersion;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestHttps;
import uz.classguard.support.TestMaterial;

/**
 * M1 part 5: {@code GET /health} (SRS §6.4, NFR-OBS-002, D-91, D-96). AT-099: a stopped database is reported
 * within 30 seconds, without internal details; the route recovers without a restart. Only GET, only over TLS,
 * no sign-in, no other health route.
 */
@ExtendWith(OutputCaptureExtension.class)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class HealthEndpointTest {

    private static TestMaterial material;
    private static TestDatabase database;
    private static ConfigurableApplicationContext server;
    private static HttpClient client;
    private static int port;

    @BeforeAll
    static void start() {
        material = TestMaterial.create().withTls();
        database = TestDatabase.dedicated("localhost");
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

    private static HttpResponse<String> send(String method, String path) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create("https://localhost:" + port + path))
                        .timeout(Duration.ofSeconds(30)).method(method, HttpRequest.BodyPublishers.noBody()).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    /** Polls /health until it answers {@code status}, at most {@code limit}; returns the time it took. */
    private static Duration until(int status, Duration limit) throws Exception {
        Instant start = Instant.now();
        while (Duration.between(start, Instant.now()).compareTo(limit) < 0) {
            if (send("GET", "/health").statusCode() == status) {
                return Duration.between(start, Instant.now());
            }
            Thread.sleep(500);
        }
        throw new AssertionError("/health did not answer " + status + " within " + limit);
    }

    private static void assertNoDetail(String body) {
        assertThat(body).doesNotContainIgnoringCase("sql").doesNotContainIgnoringCase("postgres")
                .doesNotContainIgnoringCase("exception").doesNotContainIgnoringCase("jdbc")
                .doesNotContain("classguard_app").doesNotContain("127.0.0.1").doesNotContainIgnoringCase("version")
                .doesNotContainIgnoringCase("trace");
    }

    @Test
    @Order(1)
    void answersOkWithStatusOnlyWithoutSignIn() throws Exception {
        HttpResponse<String> answer = send("GET", "/health");
        assertThat(answer.statusCode()).isEqualTo(200);
        assertThat(answer.body()).isEqualTo("{\"status\":\"ok\"}");
        assertThat(answer.headers().firstValue("Content-Type")).get().asString().startsWith("application/json");
        assertThat(answer.headers().firstValue("Cache-Control")).contains("no-store");
        assertThat(answer.headers().firstValue("Server")).isEmpty();
        assertThat(answer.sslSession()).isPresent();
    }

    /** D-96: no /readiness, no /live, no Spring Boot health address; only GET on /health. */
    @Test
    @Order(2)
    void isTheOnlyHealthRouteAndOnlyForGet() throws Exception {
        for (String path : new String[] {"/readiness", "/live", "/actuator/health", "/actuator", "/health/db",
                "/healthz"}) {
            HttpResponse<String> answer = send("GET", path);
            // Part 8: every route other than /health and sign-in needs a session (default "refuse"), so an unknown
            // address gets 401 session_ended before any routing; no health answer either way.
            assertThat(answer.statusCode()).as(path).isEqualTo(401);
            assertThat(answer.body()).as(path).doesNotContain("status");
            assertNoDetail(answer.body());
        }
        for (String method : new String[] {"POST", "PUT", "DELETE", "PATCH"}) {
            HttpResponse<String> answer = send(method, "/health");
            assertThat(answer.statusCode()).as(method).isIn(401, 403, 405);
            assertThat(answer.body()).as(method).doesNotContain("\"status\"");
            assertNoDetail(answer.body());
        }
        assertThat(plainHttpAnswer(port)).as("no plain HTTP answer (D-91)")
                .doesNotContain("200").doesNotContain("status\":\"");
    }

    /** The structure of the database no longer matches the build: not healthy, without saying why. */
    @Test
    @Order(3)
    void reportsAWrongStructureVersionAsFailed() throws Exception {
        database.admin("classguard", "UPDATE app.structure_version SET version = " + (StructureVersion.EXPECTED + 1) + ";");
        try {
            until(503, Duration.ofSeconds(30));
            HttpResponse<String> answer = send("GET", "/health");
            assertThat(answer.body()).isEqualTo("{\"status\":\"failed\"}");
        } finally {
            database.admin("classguard", "UPDATE app.structure_version SET version = " + StructureVersion.EXPECTED + ";");
        }
        until(200, Duration.ofSeconds(30));
    }

    /** AT-099: stop the database; reported within 30 seconds, without internal details; recovers by itself. */
    @Test
    @Order(4)
    void reportsAStoppedDatabaseWithin30SecondsAndRecovers(CapturedOutput output) throws Exception {
        until(200, Duration.ofSeconds(30));
        database.stopContainer();
        Duration reported = until(503, Duration.ofSeconds(30));
        HttpResponse<String> answer = send("GET", "/health");
        assertThat(answer.statusCode()).isEqualTo(503);
        assertThat(answer.body()).isEqualTo("{\"status\":\"failed\"}");
        assertNoDetail(answer.body());
        System.out.println("AT-099: stopped database reported after " + reported.toMillis() + " ms");
        assertThat(reported).isLessThan(Duration.ofSeconds(30));

        database.startContainer();
        until(200, Duration.ofSeconds(90));
        for (String secret : material.secretValues()) {
            assertThat(output.getAll()).doesNotContain(secret);
        }
    }

    private static String plainHttpAnswer(int targetPort) throws IOException {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress("127.0.0.1", targetPort), 2000);
            socket.setSoTimeout(5000);
            OutputStream out = socket.getOutputStream();
            out.write("GET /health HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n"
                    .getBytes(StandardCharsets.US_ASCII));
            out.flush();
            return new String(socket.getInputStream().readAllBytes(), StandardCharsets.ISO_8859_1);
        } catch (java.net.SocketException | java.net.SocketTimeoutException e) {
            return "";
        }
    }
}
