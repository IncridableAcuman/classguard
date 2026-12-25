package uz.classguard.organization.internal;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import uz.classguard.organization.api.InvitationToken;

/** 256 random bits per link, Base64url without padding; stored only as SHA-256 hex (DATABASE_ARCHITECTURE §4). */
final class InvitationSecrets {

    private static final SecureRandom RANDOM = new SecureRandom();

    private InvitationSecrets() {
    }

    static InvitationToken newToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return new InvitationToken(Base64.getUrlEncoder().withoutPadding().encodeToString(bytes));
    }

    static String hash(InvitationToken token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(token.reveal().getBytes(StandardCharsets.US_ASCII));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
