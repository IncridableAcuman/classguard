package uz.classguard.platform.internal.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.Principal;
import java.security.PrivateKey;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.KeyManager;
import javax.net.ssl.SNIHostName;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509ExtendedKeyManager;
import org.apache.catalina.Context;
import org.apache.catalina.connector.Connector;
import org.apache.catalina.startup.Tomcat;
import org.apache.tomcat.util.net.SSLHostConfig;
import org.apache.tomcat.util.net.SSLHostConfigCertificate;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import uz.classguard.platform.api.DeviceKeys;
import uz.classguard.platform.internal.config.ClassGuardConfiguration;
import uz.classguard.support.DeviceKeyMaterial;
import uz.classguard.support.TestMaterial;

/**
 * D-158 and D-156 with real TLS on the server's Tomcat (the trial of ENROLLMENT_AND_AGENT_READINESS §2, repeated
 * with the product code {@link AgentTlsConfiguration} and {@link DeviceKeyTrustManager}). No database is needed: a
 * small servlet reports the key of the connection.
 */
class AgentTlsNameTest {

    private static final String AGENT = "agent.classguard.test";

    @TempDir
    static Path directory;
    private static TestMaterial console;
    private static TestMaterial agent;
    private static DeviceKeyMaterial keys;
    private static Tomcat tomcat;
    private static int port;
    private static int networkPort;

    @BeforeAll
    static void start() throws Exception {
        console = TestMaterial.create().withTls();
        agent = TestMaterial.create().withTls(AGENT);
        keys = new DeviceKeyMaterial(directory);
        tomcat = new Tomcat();
        tomcat.setBaseDir(Files.createDirectory(directory.resolve("tomcat")).toString());
        Connector connector = new Connector("org.apache.coyote.http11.Http11NioProtocol");
        connector.setPort(0);
        connector.setSecure(true);
        connector.setScheme("https");
        connector.setProperty("SSLEnabled", "true");
        // The console name as Spring Boot sets it up: the server certificate, no client certificate.
        SSLHostConfig defaults = new SSLHostConfig();
        defaults.setProtocols(AgentTlsConfiguration.PROTOCOLS);
        SSLHostConfigCertificate certificate = new SSLHostConfigCertificate(defaults,
                SSLHostConfigCertificate.Type.UNDEFINED);
        certificate.setCertificateFile(console.serverCertificate().toString());
        certificate.setCertificateKeyFile(console.serverKey().toString());
        defaults.addCertificate(certificate);
        connector.addSslHostConfig(defaults);
        AgentTlsConfiguration.configure(connector, new ClassGuardConfiguration.AgentName(AGENT,
                agent.serverCertificate(), agent.serverKey()));
        tomcat.setConnector(connector);
        // D-179: the agent's own network connector (here on loopback, port chosen by the system).
        Connector network = AgentTlsConfiguration.networkConnector(new ClassGuardConfiguration.AgentName(AGENT,
                agent.serverCertificate(), agent.serverKey(), "127.0.0.1", 0));
        tomcat.getService().addConnector(network);
        Context context = tomcat.addContext("", directory.toString());
        org.apache.catalina.Wrapper echo = Tomcat.addServlet(context, "echo", new HttpServlet() {
            @Override
            protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
                String key = DeviceKeys.fromConnection(request.getAttribute(DeviceKeys.CERTIFICATE_ATTRIBUTE))
                        .map(DeviceKeys::fingerprint).orElse("none");
                response.setContentType("text/plain");
                response.getWriter().write("key=" + key + " host=" + request.getServerName());
            }
        });
        echo.addMapping("/*");
        tomcat.start();
        port = connector.getLocalPort();
        networkPort = network.getLocalPort();
    }

    @AfterAll
    static void stop() throws Exception {
        if (tomcat != null) {
            tomcat.stop();
            tomcat.destroy();
        }
        console.close();
        agent.close();
    }

    /** A key manager that offers one device key and remembers which authorities the server named. */
    private static final class DeviceKeyManager extends X509ExtendedKeyManager {
        final DeviceKeyMaterial.Key key;
        final List<Principal[]> named = new ArrayList<>();
        int asked;

        DeviceKeyManager(DeviceKeyMaterial.Key key) {
            this.key = key;
        }

        @Override
        public String chooseEngineClientAlias(String[] keyType, Principal[] issuers, SSLEngine engine) {
            return chooseClientAlias(keyType, issuers, null);
        }

        @Override
        public String chooseClientAlias(String[] keyType, Principal[] issuers, Socket socket) {
            asked++;
            named.add(issuers);
            return "device";
        }

        @Override
        public String[] getClientAliases(String keyType, Principal[] issuers) {
            return new String[] {"device"};
        }

        @Override
        public X509Certificate[] getCertificateChain(String alias) {
            return key.chain();
        }

        @Override
        public PrivateKey getPrivateKey(String alias) {
            return key.privateKey();
        }

        @Override
        public String[] getServerAliases(String keyType, Principal[] issuers) {
            return null;
        }

        @Override
        public String chooseServerAlias(String keyType, Principal[] issuers, Socket socket) {
            return null;
        }
    }

    /** Sends one GET over TLS with the given TLS name and Host and returns the whole answer. */
    private static String get(String tlsName, String host, String protocol, KeyManager keyManager) throws Exception {
        return getAt(port, tlsName, host, protocol, keyManager);
    }

    private static String getAt(int port, String tlsName, String host, String protocol, KeyManager keyManager)
            throws Exception {
        KeyStore trust = KeyStore.getInstance("PKCS12");
        trust.load(null, null);
        CertificateFactory factory = CertificateFactory.getInstance("X.509");
        for (TestMaterial m : List.of(console, agent)) {
            try (InputStream in = Files.newInputStream(m.caCertificate())) {
                trust.setCertificateEntry(m.root().getFileName().toString(), factory.generateCertificate(in));
            }
        }
        TrustManagerFactory trustFactory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        trustFactory.init(trust);
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(keyManager == null ? null : new KeyManager[] {keyManager}, trustFactory.getTrustManagers(), null);
        Socket plain = new Socket();
        plain.connect(new InetSocketAddress("127.0.0.1", port), 5000);
        try (SSLSocket socket = (SSLSocket) context.getSocketFactory().createSocket(plain, tlsName, port, true)) {
            socket.setSoTimeout(10_000);
            SSLParameters parameters = socket.getSSLParameters();
            parameters.setServerNames(List.of(new SNIHostName(tlsName)));
            parameters.setEndpointIdentificationAlgorithm("HTTPS");
            parameters.setProtocols(new String[] {protocol});
            socket.setSSLParameters(parameters);
            socket.startHandshake();
            OutputStream out = socket.getOutputStream();
            out.write(("GET /probe HTTP/1.1\r\nHost: " + host + ":" + port + "\r\nConnection: close\r\n\r\n")
                    .getBytes(StandardCharsets.US_ASCII));
            out.flush();
            return new String(socket.getInputStream().readAllBytes(), StandardCharsets.ISO_8859_1);
        }
    }

    /**
     * D-179: the agent's network connector knows only the agent name. With the console name as TLS name it still
     * shows the agent certificate, so a client checking the console name refuses the connection; with the agent name
     * it reads the device key.
     */
    @Test
    void theNetworkConnectorNeverShowsTheConsoleCertificate() throws Exception {
        DeviceKeyMaterial.Key device = keys.p256();
        assertThat(getAt(networkPort, AGENT, AGENT, "TLSv1.3", new DeviceKeyManager(device)))
                .startsWith("HTTP/1.1 200")
                .contains("key=" + DeviceKeys.fingerprint(device.certificate().getPublicKey()));
        org.assertj.core.api.Assertions.assertThatThrownBy(
                () -> getAt(networkPort, "localhost", "localhost", "TLSv1.3", null))
                .isInstanceOf(javax.net.ssl.SSLHandshakeException.class);
    }

    @Test
    void theAgentNameReadsTheSelfSignedDeviceKeyOverTls13And12() throws Exception {
        DeviceKeyMaterial.Key device = keys.p256();
        String fingerprint = DeviceKeys.fingerprint(device.certificate().getPublicKey());
        for (String protocol : List.of("TLSv1.3", "TLSv1.2")) {
            DeviceKeyManager manager = new DeviceKeyManager(device);
            String answer = get(AGENT, AGENT, protocol, manager);
            assertThat(answer).as(protocol).startsWith("HTTP/1.1 200").contains("key=" + fingerprint)
                    .contains("host=" + AGENT);
            // Condition 3: no certificate authority is named to the client.
            assertThat(manager.asked).isEqualTo(1);
            assertThat(manager.named.get(0) == null ? new Principal[0] : manager.named.get(0)).isEmpty();
        }
    }

    @Test
    void theConsoleNameNeverAsksForAClientCertificate() throws Exception {
        DeviceKeyManager manager = new DeviceKeyManager(keys.p256());
        String answer = get("localhost", "localhost", "TLSv1.3", manager);
        assertThat(answer).startsWith("HTTP/1.1 200").contains("key=none");
        assertThat(manager.asked).isZero();
    }

    @Test
    void withoutAKeyTheAgentNameGivesNoIdentity() throws Exception {
        // Trial D: the connection works without identity, so every agent route must decide on its own.
        assertThat(get(AGENT, AGENT, "TLSv1.3", null)).startsWith("HTTP/1.1 200").contains("key=none");
    }

    @Test
    void otherKeysAndAuthorityChainsAreRefusedInTheHandshake() {
        for (DeviceKeyMaterial.Key wrong : List.of(keys.rsa(), keys.p384(), keys.p256SignedByAuthority())) {
            assertThatThrownBy(() -> get(AGENT, AGENT, "TLSv1.3", new DeviceKeyManager(wrong)))
                    .isInstanceOf(IOException.class);
        }
    }

    @Test
    void aHostThatDiffersFromTheTlsNameIsRefused() throws Exception {
        // strictSni (D-158): one name cannot be used to reach the routes of the other.
        assertThat(get(AGENT, "localhost", "TLSv1.3", new DeviceKeyManager(keys.p256())))
                .startsWith("HTTP/1.1 400");
        assertThat(get("localhost", AGENT, "TLSv1.3", null)).startsWith("HTTP/1.1 400");
    }

    @Test
    void tls11IsRefusedOnTheAgentNameWhileTls12Works() throws Exception {
        assertThat(openssl("-tls1_2")).as("control with TLS 1.2").isTrue();
        assertThat(openssl("-tls1_1")).as("TLS 1.1 must be refused").isFalse();
    }

    private static boolean openssl(String protocol) throws Exception {
        List<String> command = new ArrayList<>(List.of("openssl", "s_client", "-connect", "127.0.0.1:" + port,
                "-servername", AGENT, protocol, "-CAfile", agent.caCertificate().toString(), "-verify_return_error"));
        if (protocol.equals("-tls1_1")) {
            command.add("-cipher");
            command.add("DEFAULT:@SECLEVEL=0");
        }
        Process client = new ProcessBuilder(command).redirectErrorStream(true).start();
        client.getOutputStream().close();
        String output = new String(client.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (!client.waitFor(20, TimeUnit.SECONDS)) {
            client.destroyForcibly();
            return false;
        }
        return output.contains("Verify return code: 0 (ok)") && !output.contains("Cipher is (NONE)")
                && client.exitValue() == 0;
    }
}
