package uz.classguard;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import uz.classguard.platform.internal.storage.StructureVersion;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestHttps;
import uz.classguard.support.TestMaterial;

/** Map 19.8 (D-230): the whole server answers GET /metrics with the monitoring token, and only with it. */
class MonitoringEndpointTest {

    private static final String TOKEN = "m0n1t0r-q2H1y9bW0cXnU4mJ7sPzA6kLrT3vE8dF";

    private static TestMaterial material;
    private static TestDatabase database;
    private static ConfigurableApplicationContext server;
    private static HttpClient client;
    private static int port;

    @BeforeAll
    static void start() {
        material = TestMaterial.create().withTls();
        database = TestDatabase.dedicated("localhost");
        List<String> arguments = new ArrayList<>(material.validArguments(0, database));
        arguments.add("--classguard.monitoring.token-file="
                + material.writePrivate(material.secretsDirectory().resolve("monitoring-token"), TOKEN + "\n"));
        server = new SpringApplicationBuilder(ClassGuardApplication.class).run(arguments.toArray(String[]::new));
        port = Integer.parseInt(server.getEnvironment().getProperty("local.server.port"));
        client = TestHttps.client(material.caCertificate());
    }

    @AfterAll
    static void stop() {
        server.close();
        database.close();
        material.close();
    }

    private static HttpResponse<String> get(String path, String authorization) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("https://localhost:" + port + path))
                .timeout(Duration.ofSeconds(30)).GET();
        if (authorization != null) {
            request.header("Authorization", authorization);
        }
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void metricsNeedTheTokenAndShowTotals() throws Exception {
        assertThat(get("/metrics", null).statusCode()).isEqualTo(401);
        assertThat(get("/metrics", "Bearer wrong-" + TOKEN).statusCode()).isEqualTo(401);
        HttpResponse<String> answer = get("/metrics", "Bearer " + TOKEN);
        assertThat(answer.statusCode()).isEqualTo(200);
        assertThat(answer.headers().firstValue("Content-Type")).get().asString()
                .matches("text/plain; ?version=0.0.4.*");
        assertThat(answer.headers().firstValue("Cache-Control")).contains("no-store");
        assertThat(answer.body()).contains("classguard_up 1\n", "classguard_database_up 1\n",
                "classguard_structure_version " + StructureVersion.EXPECTED + "\n",
                "classguard_job_state{job=\"integration_dispatch\",state=");
        assertThat(answer.body()).doesNotContain(TOKEN);
        assertThat(get("/health", null).statusCode()).isEqualTo(200);
    }
}
