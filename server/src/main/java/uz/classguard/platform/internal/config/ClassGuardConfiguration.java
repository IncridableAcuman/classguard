package uz.classguard.platform.internal.config;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/** Configuration checked at the start. It contains paths of secret files, never secrets. */
public record ClassGuardConfiguration(
        String serverAddress,
        int serverPort,
        Path tlsCertificateFile,
        Path tlsPrivateKeyFile,
        DatabaseAccount applicationDatabase,
        Path databaseCaCertificateFile,
        Path signInFailureKeyFile,
        AgentName agent,
        Path rulesSigningKeyFile,
        Path rulesSigningNextKeyFile) {

    /** Without a key change of the rules signing key (map 7.17, D-249). */
    public ClassGuardConfiguration(String serverAddress, int serverPort, Path tlsCertificateFile, Path tlsPrivateKeyFile,
            DatabaseAccount applicationDatabase, Path databaseCaCertificateFile, Path signInFailureKeyFile,
            AgentName agent, Path rulesSigningKeyFile) {
        this(serverAddress, serverPort, tlsCertificateFile, tlsPrivateKeyFile, applicationDatabase,
                databaseCaCertificateFile, signInFailureKeyFile, agent, rulesSigningKeyFile, null);
    }

    /** Without the rules signing key (C-4), as before it existed. */
    public ClassGuardConfiguration(String serverAddress, int serverPort, Path tlsCertificateFile, Path tlsPrivateKeyFile,
            DatabaseAccount applicationDatabase, Path databaseCaCertificateFile, Path signInFailureKeyFile,
            AgentName agent) {
        this(serverAddress, serverPort, tlsCertificateFile, tlsPrivateKeyFile, applicationDatabase,
                databaseCaCertificateFile, signInFailureKeyFile, agent, null, null);
    }

    /**
     * The agent TLS name of D-158 (one port, two names) with its own certificate and key files; {@code null} when no
     * agent name is configured, and then no agent route answers (404).
     */
    public record AgentName(String serverName, Path certificateFile, Path privateKeyFile, String networkAddress,
            Integer networkPort, java.util.Set<String> signedAudiences) {

        public AgentName {
            signedAudiences = signedAudiences == null ? java.util.Set.of() : java.util.Set.copyOf(signedAudiences);
        }

        /** Without signed requests (D-289). */
        public AgentName(String serverName, Path certificateFile, Path privateKeyFile, String networkAddress,
                Integer networkPort) {
            this(serverName, certificateFile, privateKeyFile, networkAddress, networkPort, java.util.Set.of());
        }

        /** Only on the server's own (loopback) port. */
        public AgentName(String serverName, Path certificateFile, Path privateKeyFile) {
            this(serverName, certificateFile, privateKeyFile, null, null, java.util.Set.of());
        }

        /**
         * Whether the agent name also listens on its own network port (D-179): an IPv4 address of the local network
         * that answers only the agent name and only agent routes; the console stays on the loopback address.
         */
        public boolean onNetwork() {
            return networkAddress != null;
        }
    }

    /** The agent name, if configured. */
    public java.util.Optional<String> agentServerName() {
        return agent == null ? java.util.Optional.empty() : java.util.Optional.of(agent.serverName());
    }

    /** Name of the SSL bundle of the server. */
    public static final String SSL_BUNDLE = "classguard";

    /**
     * Spring properties derived from the checked values. They are put before every other source, so that
     * TLS cannot be switched off and no plain port can be opened by configuration (D-91).
     */
    Map<String, Object> springProperties() {
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("server.address", serverAddress);
        properties.put("server.port", serverPort);
        properties.put("server.ssl.enabled", true);
        properties.put("server.ssl.bundle", SSL_BUNDLE);
        properties.put("server.ssl.enabled-protocols", "TLSv1.3,TLSv1.2");
        properties.put("server.ssl.client-auth", "none");
        properties.put("spring.ssl.bundle.pem." + SSL_BUNDLE + ".keystore.certificate",
                "file:" + tlsCertificateFile);
        properties.put("spring.ssl.bundle.pem." + SSL_BUNDLE + ".keystore.private-key",
                "file:" + tlsPrivateKeyFile);
        // With a named bundle Spring Boot takes the protocols from the bundle, not from server.ssl (D-255).
        properties.put("spring.ssl.bundle.pem." + SSL_BUNDLE + ".options.enabled-protocols", "TLSv1.3,TLSv1.2");
        // No SQL script of Spring Boot runs against the database (part 3; structure comes with part 4).
        properties.put("spring.sql.init.mode", "never");
        return properties;
    }
}
