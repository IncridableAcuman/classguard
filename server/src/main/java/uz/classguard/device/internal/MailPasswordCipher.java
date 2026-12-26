package uz.classguard.device.internal;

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
 * Encryption of an organization's SMTP password (D-225): AES-256-GCM with a random 96-bit nonce; the stored value is
 * Base64url of nonce and ciphertext with tag. The organization is bound as additional data, so a value copied to
 * another organization does not open. The key is derived with HMAC-SHA-256 and an own label from the server key of
 * failed sign-ins (D-105, the same file as the second-factor key of D-181, another label); its identifier (first 8
 * bytes of SHA-256 of the key, hex) is stored beside the value for a later rotation.
 */
final class MailPasswordCipher {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int NONCE = 12;

    private final byte[] key;
    private final String keyId;

    private MailPasswordCipher(byte[] key) {
        this.key = key;
        try {
            this.keyId = HexFormat.of().formatHex(Arrays.copyOf(MessageDigest.getInstance("SHA-256").digest(key), 8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    /** The cipher whose key is derived from the server key (at least 32 bytes). */
    static MailPasswordCipher derivedFrom(byte[] serverKey) {
        if (serverKey == null || serverKey.length < 32) {
            throw new IllegalArgumentException("mail password key: at least 32 bytes");
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(serverKey, "HmacSHA256"));
            return new MailPasswordCipher(mac.doFinal("classguard smtp password key v1".getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA-256 not available", e);
        }
    }

    String keyId() {
        return keyId;
    }

    String encrypt(String password, String organization) {
        try {
            byte[] nonce = new byte[NONCE];
            RANDOM.nextBytes(nonce);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, nonce));
            cipher.updateAAD(organization.getBytes(StandardCharsets.UTF_8));
            byte[] sealed = cipher.doFinal(password.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(
                    ByteBuffer.allocate(NONCE + sealed.length).put(nonce).put(sealed).array());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("AES-GCM not available", e);
        }
    }

    /** @throws IllegalStateException for a value of another key or organization, or a changed value */
    String decrypt(String stored, String storedKeyId, String organization) {
        if (!keyId.equals(storedKeyId)) {
            throw new IllegalStateException("mail password: stored with another key");
        }
        try {
            byte[] all = Base64.getUrlDecoder().decode(stored);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, all, 0, NONCE));
            cipher.updateAAD(organization.getBytes(StandardCharsets.UTF_8));
            return new String(cipher.doFinal(all, NONCE, all.length - NONCE), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException("mail password: value cannot be opened", e);
        }
    }
}
