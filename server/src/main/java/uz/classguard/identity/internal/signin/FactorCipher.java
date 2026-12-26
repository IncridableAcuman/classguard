package uz.classguard.identity.internal.signin;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Encryption of second-factor secrets (D-181 Q4): AES-256-GCM with a random 96-bit nonce; the stored value is
 * Base64url of nonce and ciphertext with tag. The account is bound as additional data, so a value copied to another
 * account does not open. The key identifier (first 8 bytes of SHA-256 of the key, hex) is stored beside each value for
 * a later rotation.
 * <p>
 * The key is derived with HMAC-SHA-256 and an own label from the server key file of failed sign-ins (D-105: read once,
 * mode and owner checked at the start). A separate key file can replace the derivation without a change of the stored
 * format, because the identifier names the key.
 */
public final class FactorCipher {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int NONCE = 12;

    private final byte[] key;
    private final String keyId;

    private FactorCipher(byte[] key) {
        this.key = key;
        try {
            this.keyId = HexFormat.of().formatHex(Arrays.copyOf(MessageDigest.getInstance("SHA-256").digest(key), 8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    /** The cipher whose key is derived from the server key of failed sign-ins (at least 32 bytes). */
    public static FactorCipher derivedFrom(byte[] serverKey) {
        if (serverKey == null || serverKey.length < 32) {
            throw new IllegalArgumentException("factor key: at least 32 bytes");
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(serverKey, "HmacSHA256"));
            return new FactorCipher(mac.doFinal("classguard second factor key v1".getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA-256 not available", e);
        }
    }

    public String keyId() {
        return keyId;
    }

    public String encrypt(byte[] secret, String account) {
        try {
            byte[] nonce = new byte[NONCE];
            RANDOM.nextBytes(nonce);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, nonce));
            cipher.updateAAD(account.getBytes(StandardCharsets.UTF_8));
            byte[] sealed = cipher.doFinal(secret);
            return Base64.getUrlEncoder().withoutPadding().encodeToString(
                    ByteBuffer.allocate(NONCE + sealed.length).put(nonce).put(sealed).array());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("AES-GCM not available", e);
        }
    }

    /** @throws IllegalStateException for a value of another key or account, or a changed value */
    public byte[] decrypt(String stored, String storedKeyId, String account) {
        if (!keyId.equals(storedKeyId)) {
            throw new IllegalStateException("second factor: stored with another key");
        }
        try {
            byte[] all = Base64.getUrlDecoder().decode(stored);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"),
                    new GCMParameterSpec(128, all, 0, NONCE));
            cipher.updateAAD(account.getBytes(StandardCharsets.UTF_8));
            return cipher.doFinal(all, NONCE, all.length - NONCE);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException("second factor: value cannot be opened", e);
        }
    }
}
