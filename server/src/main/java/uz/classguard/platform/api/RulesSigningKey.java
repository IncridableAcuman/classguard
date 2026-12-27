package uz.classguard.platform.api;

/**
 * The key that signs the effective rules of the devices (classroom track C-4): Ed25519. The agent knows the public key
 * from its installation and refuses rules with another signature, so a student cannot change them (Guardo "signed
 * rules"). The private key never leaves this object.
 */
public interface RulesSigningKey {

    /** Whether a key is configured; without one, rules are not signed and not delivered to agents. */
    boolean available();

    /** First 16 hexadecimal characters of SHA-256 of the raw 32-byte public key; names the key to the agent. */
    String keyId();

    /** The raw 32-byte Ed25519 public key. */
    byte[] publicKey();

    /** The Ed25519 signature (64 bytes) of the bytes. */
    byte[] sign(byte[] data);

    /**
     * Map 7.17 (D-249): the id of the key the server hands over to, announced to the agents inside the signed rules;
     * {@code null} outside a key change.
     */
    default String nextKeyId() {
        return null;
    }

    /** The raw 32-byte public key of {@link #nextKeyId()}, or {@code null}. */
    default byte[] nextPublicKey() {
        return null;
    }

    RulesSigningKey NONE = new RulesSigningKey() {
        @Override
        public boolean available() {
            return false;
        }

        @Override
        public String keyId() {
            throw new IllegalStateException("rules signing key: not configured");
        }

        @Override
        public byte[] publicKey() {
            throw new IllegalStateException("rules signing key: not configured");
        }

        @Override
        public byte[] sign(byte[] data) {
            throw new IllegalStateException("rules signing key: not configured");
        }
    };
}
