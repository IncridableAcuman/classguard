package uz.classguard.platform.internal.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.List;
import javax.net.ssl.SNIHostName;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;
import org.apache.catalina.connector.Connector;
import org.apache.catalina.startup.Tomcat;
import org.apache.tomcat.util.net.SSLHostConfig;
import org.apache.tomcat.util.net.SSLHostConfigCertificate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import uz.classguard.platform.internal.config.ClassGuardConfiguration;
import uz.classguard.support.TestMaterial;

/**
 * Map 13.14 (D-255) with real TLS: a running Tomcat serves the agent name's new certificate after the reload, on the
 * shared port and on the agent's own network connector, without a restart; the console name is untouched.
 */
class AgentTlsReloadTest {

    private static final String AGENT = "agent.classguard.test";

    @TempDir
    Path directory;
    private TestMaterial console;
    private TestMaterial first;
    private TestMaterial second;
    private Tomcat tomcat;
    private Connector shared;
    private Connector network;
    private Path certificate;
    private Path key;

    @BeforeEach
    void start() throws Exception {
        console = TestMaterial.create().withTls();
        first = TestMaterial.create().withTls(AGENT);
        second = TestMaterial.create().withTls(AGENT);
        certificate = Files.copy(first.serverCertificate(), directory.resolve("agent.crt"));
        key = first.writePrivate(first.secretsDirectory().resolve("agent.key"), Files.readString(first.serverKey()));
        tomcat = new Tomcat();
        tomcat.setBaseDir(Files.createDirectory(directory.resolve("tomcat")).toString());
        shared = new Connector("org.apache.coyote.http11.Http11NioProtocol");
        shared.setPort(0);
        shared.setSecure(true);
        shared.setScheme("https");
        shared.setProperty("SSLEnabled", "true");
        SSLHostConfig defaults = new SSLHostConfig();
        defaults.setProtocols(AgentTlsConfiguration.PROTOCOLS);
        SSLHostConfigCertificate c = new SSLHostConfigCertificate(defaults, SSLHostConfigCertificate.Type.UNDEFINED);
        c.setCertificateFile(console.serverCertificate().toString());
        c.setCertificateKeyFile(console.serverKey().toString());
        defaults.addCertificate(c);
        shared.addSslHostConfig(defaults);
        ClassGuardConfiguration.AgentName agent = new ClassGuardConfiguration.AgentName(AGENT, certificate, key,
                "127.0.0.1", 0);
        AgentTlsConfiguration.configure(shared, agent);
        tomcat.setConnector(shared);
        network = AgentTlsConfiguration.networkConnector(agent);
        tomcat.getService().addConnector(network);
        tomcat.addContext("", directory.toString());
        tomcat.start();
    }

    @AfterEach
    void stop() throws Exception {
        tomcat.stop();
        tomcat.destroy();
        console.close();
        first.close();
        second.close();
    }

    private static X509Certificate read(Path file) throws Exception {
        try (var in = Files.newInputStream(file)) {
            return (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(in);
        }
    }

    /** The certificate a connection to the port gets for the TLS name. */
    private static Certificate served(int port, String name) throws Exception {
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(null, new TrustManager[] {new X509TrustManager() {
            @Override
            public void checkClientTrusted(X509Certificate[] chain, String authType) {
            }

            @Override
            public void checkServerTrusted(X509Certificate[] chain, String authType) {
            }

            @Override
            public X509Certificate[] getAcceptedIssuers() {
                return new X509Certificate[0];
            }
        }}, null);
        try (SSLSocket socket = (SSLSocket) context.getSocketFactory().createSocket("127.0.0.1", port)) {
            SSLParameters parameters = socket.getSSLParameters();
            parameters.setServerNames(List.of(new SNIHostName(name)));
            socket.setSSLParameters(parameters);
            socket.startHandshake();
            return socket.getSession().getPeerCertificates()[0];
        }
    }

    @Test
    void theNewAgentCertificateIsServedWithoutRestartAndTheConsoleNameKeepsItsOwn() throws Exception {
        int port = shared.getLocalPort();
        int networkPort = network.getLocalPort();
        assertThat(served(port, AGENT)).isEqualTo(read(first.serverCertificate()));
        assertThat(served(networkPort, AGENT)).isEqualTo(read(first.serverCertificate()));

        TlsCertificateReload reload = TlsCertificateReload.forTest(
                new uz.classguard.platform.internal.secret.SecretFilePolicy(), java.time.Clock.systemUTC());
        reload.watch("agent", certificate, key, "classguard.agent.private-key-file", AGENT,
                TlsCertificateReload.agentLoader(AGENT, () -> List.of(tomcat.getService().findConnectors())));
        reload.markStartingPairs();
        Files.copy(second.serverCertificate(), certificate, StandardCopyOption.REPLACE_EXISTING);
        first.writePrivate(key, Files.readString(second.serverKey()));
        reload.checkNow();
        reload.close();

        assertThat(reload.status().get(0).refused()).isNull();
        assertThat(served(port, AGENT)).isEqualTo(read(second.serverCertificate()));
        assertThat(served(networkPort, AGENT)).isEqualTo(read(second.serverCertificate()));
        assertThat(served(port, "localhost")).isEqualTo(read(console.serverCertificate()));
    }
}
