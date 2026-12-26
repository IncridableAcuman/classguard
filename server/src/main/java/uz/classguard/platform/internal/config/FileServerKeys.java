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
        Secret secret = new SecretFilePolicy().read(ConfigurationValidator.RULES_SIGNING_KEY_FILE,
                configuration.rulesSigningKeyFile().toString());
        char[] value = secret.copyValue();
        try {
            return Ed25519RulesKey.fromPem(value);
        } finally {
            Arrays.fill(value, '\0');
            secret.destroy();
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
