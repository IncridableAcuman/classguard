package uz.classguard.identity.internal.signin;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * The protected hash of the table for counting (DATABASE_ARCHITECTURE §4, D-61): HMAC-SHA-256 with a key outside the
 * database over the sign-in name and the address, both only with {@code A}–{@code Z} lowered (SRS §6.1), so that
 * unknown and malformed accounts are counted in the same way (FR-IAM-003/7) and addresses cannot be guessed from the
 * table. The network of FR-IAM-003/1: an IPv4 address, or the /64 network of an IPv6 address.
 */
public final class FailureKey {

    private final byte[] key;

    public FailureKey(byte[] key) {
        if (key == null || key.length < 32) {
            throw new IllegalArgumentException("failure key: at least 32 bytes");
        }
        this.key = key.clone();
    }

    String accountHash(String typedSignInName, String typedEmail) {
        return hmac(key, lower(typedSignInName) + "\n" + lower(typedEmail));
    }

    /**
     * Key of a Platform Operator's attempts: an HMAC with a key derived for operators only, so that no typed sign-in
     * name and address of a user can give the same value.
     */
    String operatorHash(String typedEmail) {
        return hmac(HexFormat.of().parseHex(hmac(key, "classguard operator sign-in")), lower(typedEmail));
    }

    private static String hmac(byte[] key, String text) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("HMAC-SHA-256 not available", e);
        }
    }

    private static String lower(String text) {
        if (text == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(text.length());
        for (char c : text.toCharArray()) {
            out.append(c >= 'A' && c <= 'Z' ? (char) (c + 32) : c);
        }
        return out.toString();
    }

    /** IPv4 as it is; IPv6 as its /64 network. Only literal addresses (the server gives the peer address). */
    static String network(String address) {
        if (address == null || !address.matches("[0-9A-Fa-f:.]{2,45}")) {
            throw new IllegalArgumentException("not a literal address");
        }
        try {
            InetAddress parsed = InetAddress.getByName(address);
            byte[] bytes = parsed.getAddress();
            if (bytes.length == 4) {
                return parsed.getHostAddress();
            }
            byte[] prefix = Arrays.copyOf(Arrays.copyOf(bytes, 8), 16);
            return InetAddress.getByAddress(prefix).getHostAddress() + "/64";
        } catch (UnknownHostException e) {
            throw new IllegalArgumentException("not a literal address");
        }
    }
}
