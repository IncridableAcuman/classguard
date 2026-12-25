package uz.classguard.identity.internal.password;

import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;

/**
 * Argon2id with the OWASP minimum of ADR-012: 19 MiB memory, 2 rounds, 1 lane, 16 bytes salt, 32 bytes hash
 * (SECURITY_ARCHITECTURE §2). Tuned on the real server before the pilot. Checking a password against a missing hash
 * uses a fixed hash of the same parameters, so an unknown account needs the same work (FR-IAM-001/2).
 */
public final class PasswordHashing {

    static final int SALT_BYTES = 16;
    static final int HASH_BYTES = 32;
    static final int LANES = 1;
    static final int MEMORY_KIB = 19 * 1024;
    static final int ROUNDS = 2;

    private final Argon2PasswordEncoder encoder =
            new Argon2PasswordEncoder(SALT_BYTES, HASH_BYTES, LANES, MEMORY_KIB, ROUNDS);
    private final String equalWorkHash;

    public PasswordHashing() {
        this.equalWorkHash = encoder.encode("classguard-equal-work-" + System.nanoTime());
    }

    /** A new hash with a random salt, in the PHC form {@code $argon2id$v=19$m=19456,t=2,p=1$...}. */
    public String hash(CharSequence password) {
        if (password == null || password.isEmpty()) {
            throw new IllegalArgumentException("empty password");
        }
        return encoder.encode(password);
    }

    /**
     * Checks a password. With {@code storedHash == null} (unknown account) the same calculation runs against a fixed
     * hash and the answer is always {@code false}.
     */
    public boolean matches(CharSequence password, String storedHash) {
        CharSequence typed = password == null ? "" : password;
        if (storedHash == null) {
            encoder.matches(typed, equalWorkHash);
            return false;
        }
        return encoder.matches(typed, storedHash);
    }
}
