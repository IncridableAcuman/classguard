package uz.classguard.platform.internal.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;

/** The rules signing key from a PEM file (classroom track C-4). */
class Ed25519RulesKeyTest {

    private static String pem(byte[] der) {
        return "-----BEGIN PRIVATE KEY-----\n" + Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII))
                .encodeToString(der) + "\n-----END PRIVATE KEY-----\n";
    }

    @Test
    void signsWithThePrivateKeyAndDerivesTheSamePublicKey() throws Exception {
        KeyPair pair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        Ed25519RulesKey key = Ed25519RulesKey.fromPem(pem(pair.getPrivate().getEncoded()).toCharArray());
        byte[] encoded = pair.getPublic().getEncoded();
        assertThat(HexFormat.of().formatHex(key.publicKey()))
                .isEqualTo(HexFormat.of().formatHex(java.util.Arrays.copyOfRange(encoded, 12, encoded.length)));
        assertThat(key.keyId()).hasSize(16).matches("[0-9a-f]+");
        byte[] data = "{\"format\":1}".getBytes(StandardCharsets.UTF_8);
        Signature verify = Signature.getInstance("Ed25519");
        verify.initVerify(KeyFactory.getInstance("Ed25519").generatePublic(new X509EncodedKeySpec(encoded)));
        verify.update(data);
        assertThat(verify.verify(key.sign(data))).isTrue();
    }

    @Test
    void refusesAnythingButAnEd25519PrivateKey() throws Exception {
        KeyPair ec = KeyPairGenerator.getInstance("EC").generateKeyPair();
        for (String bad : new String[] {"", "secret", pem(ec.getPrivate().getEncoded()),
                "-----BEGIN PRIVATE KEY-----\n!!!\n-----END PRIVATE KEY-----"}) {
            assertThatThrownBy(() -> Ed25519RulesKey.fromPem(bad.toCharArray())).as(bad)
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessageContaining(ConfigurationValidator.RULES_SIGNING_KEY_FILE);
        }
    }

    @Test
    void duringAKeyChangeTheCurrentKeySignsAndNamesTheNextOne() throws Exception {
        Ed25519RulesKey current = Ed25519RulesKey.fromPem(pem(KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
                .getPrivate().getEncoded()).toCharArray());
        Ed25519RulesKey next = Ed25519RulesKey.fromPem(pem(KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
                .getPrivate().getEncoded()).toCharArray(), ConfigurationValidator.RULES_SIGNING_NEXT_KEY_FILE);
        assertThat(current.nextKeyId()).isNull();
        Ed25519RulesKey handing = current.handingOverTo(next);
        assertThat(handing.keyId()).isEqualTo(current.keyId());
        assertThat(handing.nextKeyId()).isEqualTo(next.keyId());
        assertThat(handing.nextPublicKey()).isEqualTo(next.publicKey());
        byte[] data = "{}".getBytes(StandardCharsets.UTF_8);
        assertThat(handing.sign(data)).isEqualTo(current.sign(data));
        // A bad next key names its own setting.
        assertThatThrownBy(() -> Ed25519RulesKey.fromPem("secret".toCharArray(),
                ConfigurationValidator.RULES_SIGNING_NEXT_KEY_FILE))
                .hasMessageContaining(ConfigurationValidator.RULES_SIGNING_NEXT_KEY_FILE);
    }
}
