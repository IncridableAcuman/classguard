package uz.classguard.platform.api;

import java.math.BigInteger;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.PublicKey;
import java.security.cert.X509Certificate;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECFieldFp;
import java.security.spec.ECParameterSpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;

/**
 * Device keys of ADR-008 (D-156): ECDSA P-256 keys made on the device, presented as a self-signed certificate in the
 * TLS handshake on the agent name. The fingerprint is SHA-256 over the DER SubjectPublicKeyInfo, as 64 lower-case hex
 * characters (the construction of {@code pin-sha256}, RFC 7469 §2.4). Nothing here decides who a device is: the
 * server's credential records do.
 */
public final class DeviceKeys {

    /** Servlet request attribute with the client certificates of the TLS connection (Jakarta Servlet §3.10). */
    public static final String CERTIFICATE_ATTRIBUTE = "jakarta.servlet.request.X509Certificate";

    /** Order and prime of the NIST P-256 group (FIPS 186-5), to recognize the curve without relying on names. */
    private static final BigInteger P256_ORDER = new BigInteger(
            "ffffffff00000000ffffffffffffffffbce6faada7179e84f3b9cac2fc632551", 16);
    private static final BigInteger P256_PRIME = new BigInteger(
            "ffffffff00000001000000000000000000000000ffffffffffffffffffffffff", 16);
    /** A P-256 SubjectPublicKeyInfo is 91 bytes; anything far larger is refused before parsing. */
    private static final int MAX_ENCODED = 200;

    private DeviceKeys() {
    }

    /** True for an EC key on the P-256 curve. */
    public static boolean isP256(PublicKey key) {
        if (!(key instanceof ECPublicKey ec)) {
            return false;
        }
        ECParameterSpec params = ec.getParams();
        return params != null && P256_ORDER.equals(params.getOrder())
                && params.getCurve().getField() instanceof ECFieldFp field
                && P256_PRIME.equals(field.getP()) && params.getCofactor() == 1;
    }

    /** SHA-256 over the DER SubjectPublicKeyInfo, 64 lower-case hex characters. */
    public static String fingerprint(PublicKey key) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(key.getEncoded()));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    /**
     * A P-256 public key from the Base64 (standard alphabet, padding optional) of its DER SubjectPublicKeyInfo.
     *
     * @return empty for anything else
     */
    public static Optional<PublicKey> parse(String base64) {
        if (base64 == null || base64.isEmpty() || base64.length() > MAX_ENCODED * 2) {
            return Optional.empty();
        }
        try {
            byte[] der = Base64.getDecoder().decode(base64);
            if (der.length > MAX_ENCODED) {
                return Optional.empty();
            }
            PublicKey key = KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(der));
            if (!isP256(key) || !java.util.Arrays.equals(key.getEncoded(), der)) {
                return Optional.empty();
            }
            return Optional.of(key);
        } catch (IllegalArgumentException | GeneralSecurityException e) {
            return Optional.empty();
        }
    }

    /**
     * The device key of the TLS connection: present only on the agent name, where the trust manager has accepted
     * exactly one self-signed P-256 certificate.
     *
     * @param attribute the value of {@link #CERTIFICATE_ATTRIBUTE}
     */
    public static Optional<PublicKey> fromConnection(Object attribute) {
        if (!(attribute instanceof X509Certificate[] chain) || chain.length != 1 || chain[0] == null) {
            return Optional.empty();
        }
        PublicKey key = chain[0].getPublicKey();
        return isP256(key) ? Optional.of(key) : Optional.empty();
    }
}
