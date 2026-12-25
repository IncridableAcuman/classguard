package uz.classguard;

import static org.assertj.core.api.Assertions.assertThat;

import fixture.web.StorageProbeController;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ConfigurableApplicationContext;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestHttps;
import uz.classguard.support.TestMaterial;

/**
 * Part 3 (AT-201 e): the database stops while the server runs. A request that needs the database gets
 * 503 with a fixed body, no internal detail; after the database is back, the same request works again
 * without a restart of the server. The route is a test fixture (the server's own route /health is tested in
 * HealthEndpointTest, part 5).
 */
@ExtendWith(OutputCaptureExtension.class)
class DatabaseOutageTest {

    @Test
    void answers503WhileTheDatabaseIsDownAndRecoversAfterItsRestart(CapturedOutput output) throws Exception {
        try (TestMaterial material = TestMaterial.create().withTls();
                TestDatabase database = TestDatabase.dedicated("localhost");
                ConfigurableApplicationContext context = new SpringApplicationBuilder(ClassGuardApplication.class,
                        StorageProbeController.class).run(material.validArguments(0, database).toArray(String[]::new))) {
            int port = Integer.parseInt(context.getEnvironment().getProperty("local.server.port"));
            HttpClient client = TestHttps.client(material.caCertificate());
            URI probe = URI.create("https://localhost:" + port + "/test/storage");

            HttpResponse<String> before = get(client, probe);
            assertThat(before.statusCode()).isEqualTo(200);
            assertThat(before.body()).isEqualTo("ok");

            database.stopContainer();
            HttpResponse<String> during = get(client, probe);
            assertThat(during.statusCode()).isEqualTo(503);
            assertThat(during.headers().firstValue("Retry-After")).contains("5");
            assertThat(during.body()).contains("Service Unavailable")
                    .doesNotContainIgnoringCase("sql").doesNotContainIgnoringCase("postgres")
                    .doesNotContain("classguard_app").doesNotContainIgnoringCase("exception")
                    .doesNotContainIgnoringCase("jdbc").doesNotContain("127.0.0.1");

            database.startContainer();
            Instant deadline = Instant.now().plus(Duration.ofSeconds(90));
            int status = 0;
            while (Instant.now().isBefore(deadline)) {
                status = get(client, probe).statusCode();
                if (status == 200) {
                    break;
                }
                Thread.sleep(1000);
            }
            assertThat(status).as("recovered without a server restart").isEqualTo(200);

            for (String secret : material.secretValues()) {
                assertThat(output.getAll()).doesNotContain(secret);
            }
        }
    }

    private static HttpResponse<String> get(HttpClient client, URI uri) throws Exception {
        return client.send(HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(30)).GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }
}
