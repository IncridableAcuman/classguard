package uz.classguard.platform.internal.tls;

import org.apache.catalina.connector.Connector;
import org.apache.coyote.http11.AbstractHttp11Protocol;
import org.apache.tomcat.util.net.SSLHostConfig;
import org.apache.tomcat.util.net.SSLHostConfigCertificate;
import org.springframework.boot.tomcat.servlet.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import uz.classguard.platform.internal.config.ClassGuardConfiguration;

/**
 * The agent TLS name (D-158 A, ADR-009, D-156): one port, two TLS names. The console name keeps the settings of
 * {@link ClassGuardConfiguration#springProperties()} (no client certificate is ever requested, so browsers are never
 * asked, D-156 condition 8). The agent name, if configured, gets its own certificate, TLS 1.3 and 1.2 only (condition
 * 9), an optional client certificate checked by {@link DeviceKeyTrustManager} (no authority, conditions 2 and 3).
 * {@code strictSni} makes Tomcat refuse a request whose Host selects another TLS name than the connection (400). Each
 * route checks the kind of sign-in as well, because a resumed connection can avoid the name check (ADR-009).
 */
@Configuration(proxyBeanMethods = false)
class AgentTlsConfiguration {

    static final String PROTOCOLS = "+TLSv1.2+TLSv1.3";

    @Bean
    WebServerFactoryCustomizer<TomcatServletWebServerFactory> agentTlsName(ClassGuardConfiguration configuration) {
        return factory -> factory.addConnectorCustomizers(connector -> customize(connector, configuration));
    }

    static void customize(Connector connector, ClassGuardConfiguration configuration) {
        if (!(connector.getProtocolHandler() instanceof AbstractHttp11Protocol<?> protocol)) {
            throw new IllegalStateException("agent TLS: unexpected protocol handler");
        }
        if (!connector.setProperty("strictSni", "true")) {
            throw new IllegalStateException("agent TLS: strictSni not accepted by the connector");
        }
        ClassGuardConfiguration.AgentTls agent = configuration.agentTls();
        if (agent == null) {
            return;
        }
        SSLHostConfig host = new SSLHostConfig();
        host.setHostName(agent.serverName());
        host.setProtocols(PROTOCOLS);
        host.setCertificateVerification("optional_no_ca");
        host.setTrustManagerClassName(DeviceKeyTrustManager.class.getName());
        SSLHostConfigCertificate certificate = new SSLHostConfigCertificate(host,
                SSLHostConfigCertificate.Type.UNDEFINED);
        certificate.setCertificateFile(agent.certificateFile().toString());
        certificate.setCertificateKeyFile(agent.privateKeyFile().toString());
        host.addCertificate(certificate);
        protocol.addSslHostConfig(host);
    }
}
