package uz.classguard.platform.internal.web;

import org.apache.catalina.connector.Connector;
import org.apache.tomcat.util.net.SSLHostConfig;
import org.apache.tomcat.util.net.SSLHostConfigCertificate;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.tomcat.TomcatConnectorCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import uz.classguard.platform.internal.config.ClassGuardConfiguration;

/**
 * The agent TLS name of D-158 (ADR-009 agent part): one port, two TLS names. The console name keeps the server's own
 * TLS settings and never asks for a client certificate (D-156 condition 8). The agent name gets its own certificate
 * and asks for an optional client certificate, checked only by {@link DeviceKeyTrustManager} (conditions 1 to 3, 7);
 * {@code strictSni} makes Tomcat refuse a request whose Host differs from the TLS name (400), so a connection made to
 * one name can never reach the routes of the other. TLS 1.3 and 1.2 only (condition 9). Without an agent name nothing
 * changes.
 */
@Configuration(proxyBeanMethods = false)
class AgentTlsConfiguration {

    static final String PROTOCOLS = "TLSv1.3,TLSv1.2";

    @Bean
    TomcatConnectorCustomizer agentTlsName(ObjectProvider<ClassGuardConfiguration> configuration) {
        return connector -> {
            ClassGuardConfiguration c = configuration.getIfAvailable();
            if (c != null && c.agent() != null) {
                configure(connector, c.agent());
            }
        };
    }

    /** Adds the agent host configuration to the HTTPS connector. */
    static void configure(Connector connector, ClassGuardConfiguration.AgentName agent) {
        if (!connector.getSecure()) {
            throw new IllegalStateException("agent TLS name: the connector is not an HTTPS connector");
        }
        SSLHostConfig host = new SSLHostConfig();
        host.setHostName(agent.serverName());
        host.setSslProtocol("TLS");
        host.setProtocols(PROTOCOLS);
        host.setCertificateVerification("optional_no_ca");
        host.setTrustManagerClassName(DeviceKeyTrustManager.class.getName());
        SSLHostConfigCertificate certificate = new SSLHostConfigCertificate(host,
                SSLHostConfigCertificate.Type.UNDEFINED);
        certificate.setCertificateFile(agent.certificateFile().toString());
        certificate.setCertificateKeyFile(agent.privateKeyFile().toString());
        host.addCertificate(certificate);
        connector.addSslHostConfig(host);
        if (!connector.setProperty("strictSni", "true")) {
            throw new IllegalStateException("agent TLS name: strictSni is not supported by the connector");
        }
    }
}
