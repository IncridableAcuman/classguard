package uz.classguard.platform.internal.config;

import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.spec.NamedParameterSpec;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import uz.classguard.platform.api.RulesSigningKey;

/**
 * {@link RulesSigningKey} from a PEM file with a PKCS#8 Ed25519 private key ({@code openssl genpkey -algorithm
 * ed25519}). The public key is derived from the 32-byte seed with the JDK's own key generator, so the file holds only
 * the private key. A file that is not exactly such a key refuses the start.
 */
final class Ed25519RulesKey implements RulesSigningKey {

    /** DER of PKCS#8 version 1 for Ed25519 up to the 32-byte seed (RFC 8410 §7). */
    private static final byte[] PREFIX = HexFormat.of().parseHex("302e020100300506032b657004220420");
    /** DER of an X.509 Ed25519 public key up to the 32 raw bytes. */
    private static final int X509_PREFIX = 12;

    private final PrivateKey privateKey;
    private final byte[] publicKey;
    private final String keyId;
    /** Map 7.17 (D-249): the key announced to the agents during a key change; it signs nothing yet. */
    private final Ed25519RulesKey next;

    private Ed25519RulesKey(PrivateKey privateKey, byte[] publicKey) {
        this(privateKey, publicKey, null);
    }

    private Ed25519RulesKey(PrivateKey privateKey, byte[] publicKey, Ed25519RulesKey next) {
        this.privateKey = privateKey;
        this.publicKey = publicKey;
        this.next = next;
        try {
            this.keyId = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(publicKey)).substring(0, 16);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /** This key, announcing {@code next} as the key it hands over to. */
    Ed25519RulesKey handingOverTo(Ed25519RulesKey next) {
        return new Ed25519RulesKey(privateKey, publicKey, next);
    }

    /** Reads the PEM text; the characters are not kept. */
    static Ed25519RulesKey fromPem(char[] pem) {
        return fromPem(pem, ConfigurationValidator.RULES_SIGNING_KEY_FILE);
    }

    /** Reads the PEM text of the named setting; the characters are not kept. */
    static Ed25519RulesKey fromPem(char[] pem, String setting) {
        try {
            return read(pem);
        } catch (ConfigurationException e) {
            if (setting.equals(ConfigurationValidator.RULES_SIGNING_KEY_FILE)) {
                throw e;
            }
            throw new ConfigurationException(e.problems().stream()
                    .map(p -> p.replace(ConfigurationValidator.RULES_SIGNING_KEY_FILE, setting)).toList());
        }
    }

    private static Ed25519RulesKey read(char[] pem) {
        String text = new String(pem).strip();
        String begin = "-----BEGIN PRIVATE KEY-----";
        String end = "-----END PRIVATE KEY-----";
        if (!text.startsWith(begin) || !text.endsWith(end)) {
            throw refused("not a PEM private key");
        }
        byte[] der;
        try {
            der = Base64.getMimeDecoder().decode(text.substring(begin.length(), text.length() - end.length()));
        } catch (IllegalArgumentException e) {
            throw refused("not a PEM private key");
        }
        try {
            if (der.length != PREFIX.length + 32 || !Arrays.equals(Arrays.copyOf(der, PREFIX.length), PREFIX)) {
                throw refused("not an Ed25519 private key (PKCS#8)");
            }
            byte[] seed = Arrays.copyOfRange(der, PREFIX.length, der.length);
            PrivateKey key = KeyFactory.getInstance("Ed25519").generatePrivate(new PKCS8EncodedKeySpec(der));
            KeyPairGenerator generator = KeyPairGenerator.getInstance("Ed25519");
            generator.initialize(NamedParameterSpec.ED25519, new SeedRandom(seed));
            KeyPair pair = generator.generateKeyPair();
            Arrays.fill(seed, (byte) 0);
            byte[] encoded = pair.getPublic().getEncoded();
            return new Ed25519RulesKey(key, Arrays.copyOfRange(encoded, X509_PREFIX, encoded.length));
        } catch (GeneralSecurityException e) {
            throw refused("not an Ed25519 private key (PKCS#8)");
        } finally {
            Arrays.fill(der, (byte) 0);
        }
    }

    private static ConfigurationException refused(String reason) {
        return new ConfigurationException(List.of(ConfigurationValidator.RULES_SIGNING_KEY_FILE + ": " + reason));
    }

    @Override
    public boolean available() {
        return true;
    }

    @Override
    public String keyId() {
        return keyId;
    }

    @Override
    public byte[] publicKey() {
        return publicKey.clone();
    }

    @Override
    public String nextKeyId() {
        return next == null ? null : next.keyId;
    }

    @Override
    public byte[] nextPublicKey() {
        return next == null ? null : next.publicKey.clone();
    }

    @Override
    public byte[] sign(byte[] data) {
        try {
            Signature signature = Signature.getInstance("Ed25519");
            signature.initSign(privateKey);
            signature.update(data);
            return signature.sign();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("rules signing failed", e);
        }
    }

    /** Hands the seed to the key generator, which takes exactly the key's 32 bytes from its random source. */
    private static final class SeedRandom extends SecureRandom {
        private static final long serialVersionUID = 1L;
        private final byte[] seed;

        SeedRandom(byte[] seed) {
            this.seed = seed.clone();
        }

        @Override
        public void nextBytes(byte[] bytes) {
            if (bytes.length != seed.length) {
                throw new IllegalStateException("unexpected request of " + bytes.length + " bytes");
            }
            System.arraycopy(seed, 0, bytes, 0, seed.length);
            Arrays.fill(seed, (byte) 0);
        }
    }
}
