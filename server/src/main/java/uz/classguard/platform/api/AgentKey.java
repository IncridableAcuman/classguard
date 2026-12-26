package uz.classguard.platform.api;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Objects;

/**
 * The device key that the agent presented in the TLS connection on the agent name (ADR-008, D-156). It proves only
 * that the client holds the private key of this public key; it never says who the device is. Identity and validity
 * come from the server's records, looked up by {@link #fingerprint()} (D-156 conditions 4 to 6).
 *
 * @param publicKey the DER SubjectPublicKeyInfo of an EC P-256 key (91 bytes)
 * @param fingerprint SHA-256 over {@code publicKey}, 64 lower-case hex characters
 */
public record AgentKey(byte[] publicKey, String fingerprint) {

    /** Request attribute under which the agent request filter puts the key of a request on the agent name. */
    public static final String ATTRIBUTE = "uz.classguard.agentKey";

    /** DER prefix of every SubjectPublicKeyInfo of an uncompressed EC P-256 key (id-ecPublicKey, prime256v1). */
    private static final byte[] P256_PREFIX = HexFormat.of().parseHex(
            "3059301306072a8648ce3d020106082a8648ce3d030107034200");
    private static final int P256_LENGTH = 91;

    public AgentKey {
        Objects.requireNonNull(publicKey, "publicKey");
        if (!isP256(publicKey)) {
            throw new IllegalArgumentException("agent key: not an EC P-256 key");
        }
        publicKey = publicKey.clone();
        fingerprint = fingerprintOf(publicKey);
    }

    /** The key of a DER SubjectPublicKeyInfo. */
    public static AgentKey of(byte[] subjectPublicKeyInfo) {
        return new AgentKey(subjectPublicKeyInfo, null);
    }

    @Override
    public byte[] publicKey() {
        return publicKey.clone();
    }

    /** True if the bytes are the DER SubjectPublicKeyInfo of an uncompressed EC P-256 key. */
    public static boolean isP256(byte[] subjectPublicKeyInfo) {
        return subjectPublicKeyInfo != null && subjectPublicKeyInfo.length == P256_LENGTH
                && Arrays.equals(subjectPublicKeyInfo, 0, P256_PREFIX.length, P256_PREFIX, 0, P256_PREFIX.length)
                && subjectPublicKeyInfo[P256_PREFIX.length] == 0x04;
    }

    /** SHA-256 hex over a DER SubjectPublicKeyInfo (the {@code pin-sha256} construction of RFC 7469 §2.4). */
    public static String fingerprintOf(byte[] subjectPublicKeyInfo) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(subjectPublicKeyInfo));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof AgentKey k && k.fingerprint.equals(fingerprint);
    }

    @Override
    public int hashCode() {
        return fingerprint.hashCode();
    }

    @Override
    public String toString() {
        return "AgentKey[" + fingerprint + "]";
    }
}
