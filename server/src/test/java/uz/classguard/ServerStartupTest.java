package uz.classguard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ConnectException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLHandshakeException;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.TrustManagerFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ConfigurableApplicationContext;
import uz.classguard.platform.internal.config.ConfigurationException;
import uz.classguard.support.TestMaterial;

/**
 * M1 part 1: the server starts and stops cleanly, only over TLS with a test authority made for this run
 * (D-90, D-91; AT-080, part). M1 part 2: a refused start shows no secret (AT-198).
 */
@ExtendWith(OutputCaptureExtension.class)
class ServerStartupTest {

    private TestMaterial material;

    @BeforeEach
    void setUp() {
        material = TestMaterial.create().withTls();
    }

    @AfterEach
    void tearDown() {
        material.close();
    }

    @Test
    void startsOnlyWithTlsAndStopsCleanly(CapturedOutput output) throws Exception {
        int port;
        try (ConfigurableApplicationContext context = start(material.validArguments(0))) {
            port = Integer.parseInt(context.getEnvironment().getProperty("local.server.port"));
            assertThat(context.isRunning()).isTrue();

            for (String protocol : List.of("TLSv1.3", "TLSv1.2")) {
                HttpResponse<String> response = client(protocol, true).send(
                        HttpRequest.newBuilder(URI.create("https://localhost:" + port + "/no-such-route")).GET().build(),
                        HttpResponse.BodyHandlers.ofString());
                // No route at this path (part 8: refused without a session; "/" is the console page since ADR-003
                // was applied); the answer proves a working TLS connection with a checked name.
                assertThat(response.statusCode()).as(protocol).isEqualTo(401);
                assertThat(response.sslSession()).get().satisfies(s -> assertThat(s.getProtocol()).isEqualTo(protocol));
                // Map 18.9 (D-266): the console log of the running server has this request's line.
                String number = response.headers().firstValue("X-Request-Id").orElseThrow();
                assertThat(context.getBean(uz.classguard.platform.api.ServerLog.class)
                        .read(new uz.classguard.platform.api.ServerLog.Query(null, null, number, null, 10)).lines())
                        .as("request line in the console log").isNotEmpty();
            }

            assertThatThrownBy(() -> client("TLSv1.3", false).send(
                    HttpRequest.newBuilder(URI.create("https://localhost:" + port + "/")).GET().build(),
                    HttpResponse.BodyHandlers.ofString()))
                    .as("a client that does not trust the test authority is refused")
                    .isInstanceOf(SSLHandshakeException.class);

            assertThat(plainHttpAnswer(port)).as("no plain HTTP answer on the port (D-91)")
                    .satisfiesAnyOf(answer -> assertThat(answer).isEmpty(),
                            answer -> assertThat(answer).matches("(?s)HTTP/1\\.[01] 400.*"));
        }
        assertThatThrownBy(() -> {
            try (Socket socket = new Socket()) {
                socket.connect(new InetSocketAddress("127.0.0.1", port), 2000);
            }
        }).as("port closed after stop").isInstanceOf(ConnectException.class);
        assertNoSecret(output);
    }

    @Test
    void refusesToStartWithAnUnsafeKeyFileAndShowsNoSecret(CapturedOutput output) throws Exception {
        Files.setPosixFilePermissions(material.serverKey(), PosixFilePermissions.fromString("rw-r--r--"));
        assertThatThrownBy(() -> start(material.validArguments(0)).close())
                .satisfies(e -> assertThat(rootOf(e)).isInstanceOf(ConfigurationException.class)
                        .hasMessageContaining("classguard.tls.private-key-file: file permissions give rights"));
        assertNoSecret(output);
    }

    @Test
    void refusesASecretGivenAsCommandArgumentAndShowsNoSecret(CapturedOutput output) {
        List<String> arguments = new ArrayList<>(material.validArguments(0));
        String fake = material.secretValues().get(0);
        arguments.add("--spring.datasource.password=" + fake);
        assertThatThrownBy(() -> start(arguments).close())
                .satisfies(e -> assertThat(rootOf(e)).isInstanceOf(ConfigurationException.class)
                        .hasMessageContaining("spring.datasource.password"));
        assertNoSecret(output);
    }

    @Test
    void refusesAMissingValueAndNamesOnlyTheKey(CapturedOutput output) {
        List<String> arguments = new ArrayList<>(material.validArguments(0));
        arguments.removeIf(argument -> argument.startsWith("--classguard.database.application.password-file="));
        assertThatThrownBy(() -> start(arguments).close())
                .satisfies(e -> assertThat(rootOf(e)).isInstanceOf(ConfigurationException.class)
                        .hasMessage("ClassGuard configuration refused: "
                                + "classguard.database.application.password-file: missing"));
        assertNoSecret(output);
    }

    /** P3-3 M-3, C2 (K-3): an old migration key refuses the whole start; the server never reads that file. */
    @Test
    void refusesAMigrationKeyAtTheStartAndShowsNoValue(CapturedOutput output) {
        List<String> arguments = new ArrayList<>(material.validArguments(0));
        String migrationFile = material.secretFile("migration-db").toString();
        arguments.add("--classguard.database.migration.password-file=" + migrationFile);
        assertThatThrownBy(() -> start(arguments).close())
                .satisfies(e -> assertThat(rootOf(e)).isInstanceOf(ConfigurationException.class)
                        .hasMessageContaining("classguard.database.migration.password-file: the server has no"
                                + " migration account")
                        .hasMessageNotContaining(migrationFile));
        assertNoSecret(output);
    }

    private static Throwable rootOf(Throwable error) {
        Throwable root = error;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        return root;
    }

    private static ConfigurableApplicationContext start(List<String> arguments) {
        return new SpringApplicationBuilder(ClassGuardApplication.class).run(arguments.toArray(String[]::new));
    }

    private void assertNoSecret(CapturedOutput output) {
        for (String secret : material.secretValues()) {
            assertThat(output.getAll()).doesNotContain(secret);
        }
    }

    private HttpClient client(String protocol, boolean trustTestAuthority) throws Exception {
        KeyStore trust = KeyStore.getInstance(KeyStore.getDefaultType());
        trust.load(null, null);
        if (trustTestAuthority) {
            try (InputStream in = Files.newInputStream(material.caCertificate())) {
                trust.setCertificateEntry("test-ca", CertificateFactory.getInstance("X.509").generateCertificate(in));
            }
        }
        TrustManagerFactory factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        factory.init(trust);
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(null, factory.getTrustManagers(), null);
        SSLParameters parameters = new SSLParameters();
        parameters.setProtocols(new String[] {protocol});
        return HttpClient.newBuilder().sslContext(context).sslParameters(parameters)
                .connectTimeout(Duration.ofSeconds(5)).build();
    }

    private static String plainHttpAnswer(int port) throws IOException {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress("127.0.0.1", port), 2000);
            socket.setSoTimeout(5000);
            OutputStream out = socket.getOutputStream();
            out.write("GET / HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
            out.flush();
            byte[] buffer = socket.getInputStream().readNBytes(64);
            return new String(buffer, StandardCharsets.ISO_8859_1);
        } catch (java.net.SocketException | java.net.SocketTimeoutException e) {
            return "";
        }
    }
}
