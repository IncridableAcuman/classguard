package uz.classguard.measurement;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;
import java.util.TreeMap;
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
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.audit.internal.TestAuditLogs;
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
 * Readiness plan §1 part 9: the sizes named in D-60/K-4 and D-68 are measured and reported. Bytes per row, with
 * indexes, of the audit records of a failed sign-in (organization and platform log), of the counting table, and of
 * the hourly telemetry, on PostgreSQL 18.7; and bytes of server log per refused sign-in. The numbers go to
 * {@code build/measurements/sizes.json}; the limits only catch a large regression. Values are not limits (D-68 OPEN).
 */
@ExtendWith(OutputCaptureExtension.class)
class SizeMeasurementTest {

    private static final int ROWS = 2_000;
    private static final Map<String, Object> RESULTS = new TreeMap<>();

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static OrganizationId organization;

    @BeforeAll
    static void start() {
        material = TestMaterial.create().withTls();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        organization = ((CreationResult.Created) TestOrganizations.creation(testStorage.storage(), TestAuditLogs.real())
                .create(new NewOrganization("Measured Organization", "measured-org", "owner@example.org", null),
                        new OperatorActor(UUID.randomUUID(), "Operator", null, "setup"))).organization();
    }

    @AfterAll
    static void stop() throws Exception {
        testStorage.close();
        database.close();
        material.close();
        Path file = Path.of("build", "measurements", "sizes.json");
        Files.createDirectories(file.getParent());
        StringBuilder json = new StringBuilder("{\n  \"postgres\": \"18.7\",\n  \"rows\": " + ROWS);
        RESULTS.forEach((key, value) -> json.append(",\n  \"").append(key).append("\": ").append(value));
        Files.writeString(file, json.append("\n}\n"), StandardCharsets.UTF_8);
    }

    private static long sql(String query) {
        return Long.parseLong(database.admin("classguard", query).trim());
    }

    /** Heap, indexes and TOAST of a table, or of every part of a divided table. */
    private static long bytes(String table) {
        return sql("SELECT coalesce((SELECT sum(pg_total_relation_size(relid)) FROM pg_partition_tree('" + table
                + "')), pg_total_relation_size('" + table + "'));");
    }

    private static void measure(String name, String table, Runnable rows) {
        database.admin("classguard", "VACUUM ANALYZE " + table + ";");
        long before = bytes(table);
        rows.run();
        database.admin("classguard", "VACUUM ANALYZE " + table + ";");
        long after = bytes(table);
        long perRow = (after - before) / ROWS;
        RESULTS.put(name + "_bytes_per_row", perRow);
        assertThat(perRow).as(name).isBetween(1L, 4_096L);
    }

    private static AuditRecord failure(String reason, boolean existing) {
        TreeMap<String, String> details = new TreeMap<>();
        details.put("reason", reason);
        return new AuditRecord(UUID.randomUUID().toString(), ActorKind.USER, null, null, "203.0.113.45",
                "signin.failed", AuditResult.REFUSED, existing ? "user" : null, existing ? UUID.randomUUID() : null,
                null, details);
    }

    @Test
    void auditRecordsOfFailedSignIns() {
        AuditLog audit = TestAuditLogs.real();
        measure("organization_record", "audit.organization_record", () -> {
            for (int batch = 0; batch < ROWS / 500; batch++) {
                testStorage.storage().inOrganization(organization, Access.READ_WRITE, s -> {
                    for (int i = 0; i < 500; i++) {
                        audit.recordInOrganization(s, failure("wrong_password", true));
                    }
                    return null;
                });
            }
        });
        measure("platform_record", "audit.platform_record", () -> {
            for (int batch = 0; batch < ROWS / 500; batch++) {
                testStorage.storage().inPlatform(Access.READ_WRITE, s -> {
                    for (int i = 0; i < 500; i++) {
                        audit.recordInPlatform(s, failure("unknown_organization", false));
                    }
                    return null;
                });
            }
        });
    }

    @Test
    void countingTableAndTelemetry() {
        measure("sign_in_failure", "app.sign_in_failure", () -> database.admin("classguard",
                "INSERT INTO app.sign_in_failure (id, key_hash, network, occurred_at, kind, request_id, state)"
                        + " SELECT gen_random_uuid(), encode(sha256(i::text::bytea), 'hex'),"
                        + " '203.0.113.' || (i % 250), now() - (i || ' seconds')::interval, 'password',"
                        + " gen_random_uuid()::text, 'failure' FROM generate_series(1, " + ROWS + ") i;"));
        measure("telemetry_hour", "app.telemetry_hour", () -> database.admin("classguard",
                "INSERT INTO app.telemetry_hour (kind, hour_start, hour_end, count) SELECT 'storage', h,"
                        + " h + interval '1 hour', 123456 FROM generate_series(date_trunc('hour', now())"
                        + " - interval '" + (ROWS - 1) + " hours', date_trunc('hour', now()), interval '1 hour') h;"));
    }

    /** Server log per refused sign-in over HTTPS with the normal program (D-68: size limit of the server log). */
    @Test
    void serverLogPerRefusedSignIn(CapturedOutput output) throws Exception {
        ConfigurableApplicationContext server = new SpringApplicationBuilder(ClassGuardApplication.class)
                .run(material.validArguments(0, database).toArray(String[]::new));
        try {
            int port = Integer.parseInt(server.getEnvironment().getProperty("local.server.port"));
            HttpClient client = TestHttps.client(material.caCertificate());
            int requests = 200;
            int before = output.getOut().getBytes(StandardCharsets.UTF_8).length;
            for (int i = 0; i < requests; i++) {
                HttpResponse<String> answer = client.send(HttpRequest.newBuilder(
                        URI.create("https://localhost:" + port + "/api/v1/session"))
                        .timeout(Duration.ofSeconds(30)).header("Origin", "https://localhost:" + port)
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString("{\"signInName\":\"measured-org\",\"email\":\"u"
                                + i + "@example.org\",\"password\":\"wrong\"}")).build(),
                        HttpResponse.BodyHandlers.ofString());
                assertThat(answer.statusCode()).isEqualTo(401);
            }
            long perRequest = (output.getOut().getBytes(StandardCharsets.UTF_8).length - before) / requests;
            RESULTS.put("server_log_bytes_per_refused_sign_in", perRequest);
            assertThat(perRequest).isBetween(0L, 4_096L);
        } finally {
            server.close();
        }
    }
}
