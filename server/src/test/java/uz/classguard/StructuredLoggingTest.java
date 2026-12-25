package uz.classguard;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.json.JsonParserFactory;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ConfigurableApplicationContext;
import uz.classguard.support.TestHttps;
import uz.classguard.support.TestMaterial;

/**
 * M1 part 6 (NFR-OBS-001, ADR-025, AT-071 part): the running server writes one JSON object per line with permitted
 * fields only; all lines of a request carry the request number the client gets in X-Request-Id; the route is the
 * pattern, never the path or query; a request number from the client is ignored; no secret appears.
 */
@ExtendWith(OutputCaptureExtension.class)
class StructuredLoggingTest {

    private static final Set<String> PERMITTED = Set.of("time", "level", "logger", "thread", "message", "request",
            "organization", "method", "route", "status", "duration_ms", "error");

    @Test
    void requestLinesAreStructuredConnectedAndFreeOfValues(CapturedOutput output) throws Exception {
        try (TestMaterial material = TestMaterial.create().withTls();
                ConfigurableApplicationContext server = new SpringApplicationBuilder(ClassGuardApplication.class)
                        .run(material.validArguments(0).toArray(String[]::new))) {
            int port = Integer.parseInt(server.getEnvironment().getProperty("local.server.port"));
            HttpClient client = TestHttps.client(material.caCertificate());
            int from = output.getOut().length();

            HttpResponse<String> health = client.send(HttpRequest.newBuilder(
                            URI.create("https://localhost:" + port + "/health?password=fake-query-value"))
                    .header("X-Request-Id", "injected-by-client").timeout(Duration.ofSeconds(30)).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            HttpResponse<String> missing = client.send(HttpRequest.newBuilder(
                            URI.create("https://localhost:" + port + "/organizations/fake-path-value"))
                    .timeout(Duration.ofSeconds(30)).GET().build(), HttpResponse.BodyHandlers.ofString());
            assertThat(health.statusCode()).isEqualTo(200);
            assertThat(missing.statusCode()).isEqualTo(401);
            String healthNumber = health.headers().firstValue("X-Request-Id").orElseThrow();
            String missingNumber = missing.headers().firstValue("X-Request-Id").orElseThrow();
            assertThat(healthNumber).matches("[0-9a-f-]{36}").isNotEqualTo(missingNumber);

            Thread.sleep(300);
            List<Map<String, Object>> lines = output.getOut().substring(from).lines().filter(l -> !l.isBlank())
                    .map(l -> JsonParserFactory.getJsonParser().parseMap(l)).toList();
            assertThat(lines).isNotEmpty().allSatisfy(l -> assertThat(PERMITTED).containsAll(l.keySet()));

            Map<String, Object> healthLine = requestLine(lines, healthNumber);
            assertThat(healthLine).containsEntry("method", "GET").containsEntry("route", "/health")
                    .containsEntry("message", "request");
            assertThat(((Number) healthLine.get("status")).intValue()).isEqualTo(200);
            assertThat(((Number) healthLine.get("duration_ms")).longValue()).isNotNegative();
            Map<String, Object> missingLine = requestLine(lines, missingNumber);
            // A pattern, never the path: "-" (no handler) or the pattern of Spring Boot's resource handler.
            assertThat(missingLine.get("route")).isIn("-", "/**");
            assertThat(((Number) missingLine.get("status")).intValue()).isEqualTo(401);

            String written = output.getAll();
            assertThat(written).doesNotContain("fake-query-value").doesNotContain("fake-path-value")
                    .doesNotContain("injected-by-client");
            for (String secret : material.secretValues()) {
                assertThat(written).doesNotContain(secret);
            }
        }
    }

    private static Map<String, Object> requestLine(List<Map<String, Object>> lines, String number) {
        return lines.stream().filter(l -> number.equals(l.get("request")) && "request".equals(l.get("message")))
                .findFirst().orElseThrow(() -> new AssertionError("no request line for " + number));
    }
}
