package uz.classguard;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import uz.classguard.support.TestMaterial;

/**
 * AT-080 (NFR-SEC-001, D-91) with a real outside client: openssl. A control run first proves that this
 * openssl can still speak TLS 1.0 and 1.1 at all, so a refusal by the server is a real refusal.
 */
class TlsProtocolTest {

    private static final String OLD_CIPHERS = "DEFAULT:@SECLEVEL=0";

    private static TestMaterial material;
    private static ConfigurableApplicationContext server;
    private static int port;

    @BeforeAll
    static void start() {
        material = TestMaterial.create().withTls();
        server = new SpringApplicationBuilder(ClassGuardApplication.class)
                .run(material.validArguments(0).toArray(String[]::new));
        port = Integer.parseInt(server.getEnvironment().getProperty("local.server.port"));
    }

    @AfterAll
    static void stop() {
        if (server != null) {
            server.close();
        }
        material.close();
    }

    /** Control: openssl as server and client agree on the old protocol, so the client can offer it. */
    @ParameterizedTest
    @ValueSource(strings = {"-tls1", "-tls1_1"})
    void controlOpensslCanStillSpeakOldProtocols(String protocol) throws Exception {
        int controlPort;
        try (ServerSocket free = new ServerSocket(0)) {
            controlPort = free.getLocalPort();
        }
        Process control = new ProcessBuilder("openssl", "s_server", "-accept", "127.0.0.1:" + controlPort,
                "-cert", material.serverCertificate().toString(), "-key", material.serverKey().toString(),
                protocol, "-cipher", OLD_CIPHERS, "-naccept", "2", "-quiet")
                .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        try {
            waitForPort(controlPort);
            assertThat(handshake(controlPort, protocol)).as("control %s", protocol).isTrue();
        } finally {
            control.destroy();
            control.waitFor(10, TimeUnit.SECONDS);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"-tls1", "-tls1_1"})
    void oldProtocolsAreRefused(String protocol) throws Exception {
        assertThat(handshake(port, protocol)).as("%s must be refused", protocol).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"-tls1_2", "-tls1_3"})
    void currentProtocolsWork(String protocol) throws Exception {
        assertThat(handshake(port, protocol)).as("%s must work", protocol).isTrue();
    }

    @Test
    void serverItselfEnablesOnlyTls12And13() {
        // Second layer next to the JDK default list: the server's own setting (D-91).
        assertThat(server.getEnvironment().getProperty("server.ssl.enabled-protocols")).isEqualTo("TLSv1.3,TLSv1.2");
        assertThat(server.getEnvironment().getProperty("server.ssl.enabled")).isEqualTo("true");
    }

    /**
     * Plain HTTP on the HTTPS port: the request is never served. Tomcat answers with its fixed message
     * "400 ... requires TLS" or closes the connection. No content and no redirect is sent.
     */
    @Test
    void plainHttpIsNeverServed() throws IOException {
        String answer = plainHttpAnswer(port);
        System.out.println("plain HTTP answer, first line: "
                + (answer.isEmpty() ? "<connection closed, no answer>" : answer.lines().findFirst().orElse("")));
        assertThat(answer).doesNotContain("HTTP/1.1 200").doesNotContain("HTTP/1.1 3").doesNotContain("404")
                .doesNotContainIgnoringCase("location:");
        if (!answer.isEmpty()) {
            assertThat(answer).matches("(?s)HTTP/1\\.[01] 400.*");
        }
    }

    private static boolean handshake(int targetPort, String protocol) throws Exception {
        List<String> command = new ArrayList<>(List.of("openssl", "s_client", "-connect", "127.0.0.1:" + targetPort,
                "-servername", "localhost", protocol, "-CAfile", material.caCertificate().toString(),
                "-verify_return_error"));
        if (protocol.equals("-tls1") || protocol.equals("-tls1_1")) {
            command.add("-cipher");
            command.add(OLD_CIPHERS);
        }
        Process client = new ProcessBuilder(command).redirectErrorStream(true).start();
        client.getOutputStream().close();
        String output = new String(client.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (!client.waitFor(20, TimeUnit.SECONDS)) {
            client.destroyForcibly();
            return false;
        }
        boolean established = output.contains("Verify return code: 0 (ok)")
                && !output.contains("Cipher is (NONE)") && client.exitValue() == 0;
        return established;
    }

    private static void waitForPort(int targetPort) throws InterruptedException {
        for (int i = 0; i < 50; i++) {
            try (Socket socket = new Socket()) {
                socket.connect(new InetSocketAddress("127.0.0.1", targetPort), 200);
                return;
            } catch (IOException e) {
                Thread.sleep(100);
            }
        }
        throw new IllegalStateException("control server did not start");
    }

    private static String plainHttpAnswer(int targetPort) throws IOException {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress("127.0.0.1", targetPort), 2000);
            socket.setSoTimeout(5000);
            OutputStream out = socket.getOutputStream();
            out.write("GET / HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n"
                    .getBytes(StandardCharsets.US_ASCII));
            out.flush();
            return new String(socket.getInputStream().readAllBytes(), StandardCharsets.ISO_8859_1);
        } catch (java.net.SocketException | java.net.SocketTimeoutException e) {
            return "";
        }
    }
}
