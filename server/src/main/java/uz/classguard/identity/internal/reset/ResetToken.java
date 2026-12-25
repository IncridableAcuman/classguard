package uz.classguard.identity.internal.reset;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;

/**
 * The value of a reset link: 256 random bits, Base64url. Only its SHA-256 hex is stored; {@link #toString()} hides it,
 * so it cannot reach a log or an audit record (FR-IAM-009/5).
 */
public final class ResetToken {

    private static final SecureRandom RANDOM = new SecureRandom();
    private final String value;

    private ResetToken(String value) {
        this.value = value;
    }

    static ResetToken random() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return new ResetToken(Base64.getUrlEncoder().withoutPadding().encodeToString(bytes));
    }

    /** Empty for a value of the wrong form; such a link is refused like an unknown one. */
    static Optional<ResetToken> parse(String value) {
        return value != null && value.matches("[A-Za-z0-9_-]{43}") ? Optional.of(new ResetToken(value))
                : Optional.empty();
    }

    /** The value for the link, shown once. */
    public String reveal() {
        return value;
    }

    String hash() {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    @Override
    public String toString() {
        return "ResetToken[hidden]";
    }
}
