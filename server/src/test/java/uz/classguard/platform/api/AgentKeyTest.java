package uz.classguard.platform.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.spec.ECGenParameterSpec;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;

/** ADR-008: the fingerprint is SHA-256 over the DER SubjectPublicKeyInfo of a P-256 key, 64 lower-case hex. */
class AgentKeyTest {

    private static byte[] key(String curve) throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(new ECGenParameterSpec(curve));
        return generator.generateKeyPair().getPublic().getEncoded();
    }

    @Test
    void theFingerprintIsSha256OverTheSubjectPublicKeyInfo() throws Exception {
        byte[] spki = key("secp256r1");
        AgentKey key = AgentKey.of(spki);
        assertThat(key.fingerprint()).matches("[0-9a-f]{64}")
                .isEqualTo(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(spki)));
        assertThat(key.publicKey()).isEqualTo(spki).isNotSameAs(key.publicKey());
        assertThat(key.toString()).contains(key.fingerprint());
    }

    @Test
    void onlyP256KeysAreAgentKeys() throws Exception {
        assertThat(AgentKey.isP256(key("secp256r1"))).isTrue();
        assertThat(AgentKey.isP256(key("secp384r1"))).isFalse();
        assertThat(AgentKey.isP256(null)).isFalse();
        byte[] rsa = KeyPairGenerator.getInstance("RSA").generateKeyPair().getPublic().getEncoded();
        assertThat(AgentKey.isP256(rsa)).isFalse();
        assertThatThrownBy(() -> AgentKey.of(rsa)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void twoKeysAreEqualByFingerprint() throws Exception {
        byte[] spki = key("secp256r1");
        assertThat(AgentKey.of(spki)).isEqualTo(AgentKey.of(spki.clone()))
                .isNotEqualTo(AgentKey.of(key("secp256r1")));
    }
}
