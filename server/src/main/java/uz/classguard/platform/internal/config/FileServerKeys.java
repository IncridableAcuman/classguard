package uz.classguard.platform.internal.config;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import uz.classguard.platform.api.ServerKeys;
import uz.classguard.platform.internal.secret.Secret;
import uz.classguard.platform.internal.secret.SecretFilePolicy;

/** Reads the keys of {@link ServerKeys} once at the start; a key shorter than 32 bytes refuses the start. */
@Configuration(proxyBeanMethods = false)
class FileServerKeys {

    @Bean
    ServerKeys serverKeys(ClassGuardConfiguration configuration) {
        byte[] failureKey = read(ConfigurationValidator.SIGN_IN_FAILURE_KEY_FILE,
                configuration.signInFailureKeyFile().toString());
        if (failureKey.length < 32) {
            Arrays.fill(failureKey, (byte) 0);
            throw new ConfigurationException(java.util.List.of(ConfigurationValidator.SIGN_IN_FAILURE_KEY_FILE
                    + ": the key must have at least 32 bytes"));
        }
        return () -> failureKey.clone();
    }

    /** The rules signing key (C-4), or none when the optional setting is absent. */
    @Bean
    uz.classguard.platform.api.RulesSigningKey rulesSigningKey(ClassGuardConfiguration configuration) {
        if (configuration.rulesSigningKeyFile() == null) {
            return uz.classguard.platform.api.RulesSigningKey.NONE;
        }
        Ed25519RulesKey current = readRulesKey(ConfigurationValidator.RULES_SIGNING_KEY_FILE,
                configuration.rulesSigningKeyFile());
        if (configuration.rulesSigningNextKeyFile() == null) {
            return current;
        }
        // Map 7.17 (D-249): during a key change the current key signs and announces the next one.
        Ed25519RulesKey next = readRulesKey(ConfigurationValidator.RULES_SIGNING_NEXT_KEY_FILE,
                configuration.rulesSigningNextKeyFile());
        if (next.keyId().equals(current.keyId())) {
            throw new ConfigurationException(java.util.List.of(ConfigurationValidator.RULES_SIGNING_NEXT_KEY_FILE
                    + ": the same key as " + ConfigurationValidator.RULES_SIGNING_KEY_FILE));
        }
        return current.handingOverTo(next);
    }

    private static Ed25519RulesKey readRulesKey(String setting, java.nio.file.Path file) {
        Secret secret = new SecretFilePolicy().read(setting, file.toString());
        char[] value = secret.copyValue();
        try {
            return Ed25519RulesKey.fromPem(value, setting);
        } finally {
            Arrays.fill(value, '\0');
            secret.destroy();
        }
    }

    /** Map 19.8 (D-230): the token of {@code GET /metrics}, or none when the optional setting is absent. */
    @Bean
    uz.classguard.platform.api.MonitoringToken monitoringToken(org.springframework.core.env.Environment environment) {
        String path = environment.getProperty(MONITORING_TOKEN_FILE);
        if (path == null || path.isBlank()) {
            return uz.classguard.platform.api.MonitoringToken.NONE;
        }
        byte[] token = read(MONITORING_TOKEN_FILE, path);
        try {
            if (token.length < 32) {
                throw new ConfigurationException(java.util.List.of(MONITORING_TOKEN_FILE
                        + ": the token must have at least 32 characters"));
            }
            byte[] hash = sha256(token);
            return new uz.classguard.platform.api.MonitoringToken() {
                @Override
                public boolean configured() {
                    return true;
                }

                @Override
                public boolean matches(String presented) {
                    return presented != null && java.security.MessageDigest.isEqual(hash,
                            sha256(presented.getBytes(StandardCharsets.UTF_8)));
                }
            };
        } finally {
            Arrays.fill(token, (byte) 0);
        }
    }

    static final String MONITORING_TOKEN_FILE = "classguard.monitoring.token-file";

    static byte[] sha256(byte[] value) {
        try {
            return java.security.MessageDigest.getInstance("SHA-256").digest(value);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    private static byte[] read(String key, String path) {
        Secret secret = new SecretFilePolicy().read(key, path);
        char[] value = secret.copyValue();
        try {
            ByteBuffer bytes = StandardCharsets.UTF_8.encode(CharBuffer.wrap(value));
            byte[] out = new byte[bytes.remaining()];
            bytes.get(out);
            Arrays.fill(bytes.array(), (byte) 0);
            return out;
        } finally {
            Arrays.fill(value, '\0');
            secret.destroy();
        }
    }
}
