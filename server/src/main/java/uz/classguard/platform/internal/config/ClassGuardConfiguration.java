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
        DatabaseAccount migrationDatabase,
        Path databaseCaCertificateFile) {

    /** Name of the SSL bundle of the server. */
    static final String SSL_BUNDLE = "classguard";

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
        // No SQL script of Spring Boot runs against the database (part 3; structure comes with part 4).
        properties.put("spring.sql.init.mode", "never");
        return properties;
    }
}
