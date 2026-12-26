package uz.classguard.platform.internal.web;

import org.apache.catalina.connector.Connector;
import org.apache.tomcat.util.net.SSLHostConfig;
import org.apache.tomcat.util.net.SSLHostConfigCertificate;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.tomcat.TomcatConnectorCustomizer;
import org.springframework.boot.tomcat.servlet.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import uz.classguard.platform.internal.config.ClassGuardConfiguration;

/**
 * The agent TLS name of D-158 (ADR-009 agent part): one port, two TLS names. The console name keeps the server's own
 * TLS settings and never asks for a client certificate (D-156 condition 8). The agent name gets its own certificate
 * and asks for an optional client certificate, checked only by {@link DeviceKeyTrustManager} (conditions 1 to 3, 7);
 * {@code strictSni} makes Tomcat refuse a request whose Host differs from the TLS name (400), so a connection made to
 * one name can never reach the routes of the other. TLS 1.3 and 1.2 only (condition 9). Without an agent name nothing
 * changes. With a network address (D-179) the agent name also gets an own connector on that address and port, which
 * knows only the agent name; {@link AgentNameFilter} refuses there everything but agent routes on the agent name.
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

    /** D-179: the own network connector of the agent name, when configured. */
    @Bean
    WebServerFactoryCustomizer<TomcatServletWebServerFactory> agentNetworkConnector(
            ObjectProvider<ClassGuardConfiguration> configuration) {
        return factory -> {
            ClassGuardConfiguration c = configuration.getIfAvailable();
            if (c != null && c.agent() != null && c.agent().onNetwork()) {
                factory.addAdditionalConnectors(networkConnector(c.agent()));
            }
        };
    }

    /**
     * An HTTPS connector on the agent's network address and port with the agent name as its only and default TLS
     * name: a connection there never gets the console certificate.
     */
    static Connector networkConnector(ClassGuardConfiguration.AgentName agent) {
        Connector connector = new Connector("org.apache.coyote.http11.Http11NioProtocol");
        connector.setPort(agent.networkPort());
        connector.setScheme("https");
        connector.setSecure(true);
        if (!connector.setProperty("address", agent.networkAddress())
                || !connector.setProperty("SSLEnabled", "true")) {
            throw new IllegalStateException("agent network connector: properties not supported");
        }
        configure(connector, agent);
        connector.setProperty("defaultSSLHostConfigName", agent.serverName());
        return connector;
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
