package uz.classguard.identity.internal.signin;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;
import uz.classguard.identity.internal.password.PasswordHashing;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.StorageSession;

/**
 * The stored second factor of an account (D-181): one TOTP secret, encrypted, confirmed by a first correct code, and
 * 10 recovery codes stored as Argon2id hashes. Every method runs inside the caller's transaction, in the context of
 * the account's organization, or the platform's for a Platform Operator ({@link Account#organization()} empty).
 */
public final class SecondFactors {

    public static final int RECOVERY_CODES = 10;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final char[] ALPHABET = "abcdefghjkmnpqrstuvwxyz23456789".toCharArray();

    /** An account; {@code organization} is {@code null} for a Platform Operator. */
    public record Account(OrganizationId organization, UUID id) {

        boolean operator() {
            return organization == null;
        }

        /** Additional data of the encryption: a value copied to another account does not open. */
        String binding() {
            return (operator() ? "operator:" : organization.value() + ":") + id;
        }
    }

    /** State of the factor as the console shows it. */
    public record State(boolean registered, Instant confirmedAt, int recoveryCodesLeft) {
    }

    /** A started registration: the secret in text form for manual entry and the {@code otpauth://} text. */
    public record Registration(String secret, String uri) {
        @Override
        public String toString() {
            return "Registration[values hidden]";
        }
    }

    private final FactorCipher cipher;
    private final PasswordHashing hashing;

    public SecondFactors(FactorCipher cipher, PasswordHashing hashing) {
        this.cipher = cipher;
        this.hashing = hashing;
    }

    private static String factorTable(Account a) {
        return a.operator() ? "app.operator_second_factor" : "app.user_second_factor";
    }

    private static String codeTable(Account a) {
        return a.operator() ? "app.operator_recovery_code" : "app.user_recovery_code";
    }

    private static String owner(Account a) {
        return a.operator() ? "operator_id" : "user_id";
    }

    public boolean confirmed(StorageSession s, Account a) {
        return s.queryOne("SELECT 1 AS one FROM " + factorTable(a) + " WHERE " + owner(a)
                + " = ? AND confirmed_at IS NOT NULL", a.id()).isPresent();
    }

    public State state(StorageSession s, Account a) {
        Optional<Row> factor = s.queryOne("SELECT confirmed_at FROM " + factorTable(a) + " WHERE " + owner(a)
                + " = ? AND confirmed_at IS NOT NULL", a.id());
        long left = s.queryOne("SELECT count(*) AS n FROM " + codeTable(a) + " WHERE " + owner(a)
                + " = ? AND used_at IS NULL", a.id()).orElseThrow().getLong("n");
        return new State(factor.isPresent(), factor.map(r -> r.getInstant("confirmed_at")).orElse(null),
                (int) left);
    }

    /**
     * Starts (or restarts) the registration of an account without a confirmed factor: a new secret replaces an
     * unconfirmed one. A confirmed factor is never replaced here.
     *
     * @throws IllegalStateException when the account already has a confirmed factor
     */
    public Registration startRegistration(StorageSession s, Account a, String issuer, String label, Instant now) {
        if (confirmed(s, a)) {
            throw new IllegalStateException("second factor already registered");
        }
        byte[] secret = Totp.newSecret();
        String sealed = cipher.encrypt(secret, a.binding());
        s.update("DELETE FROM " + factorTable(a) + " WHERE " + owner(a) + " = ?", a.id());
        if (a.operator()) {
            s.update("INSERT INTO app.operator_second_factor (operator_id, secret_ciphertext, key_id, created_at)"
                    + " VALUES (?, ?, ?, ?)", a.id(), sealed, cipher.keyId(), now);
        } else {
            s.update("INSERT INTO app.user_second_factor (organization_id, user_id, secret_ciphertext, key_id,"
                    + " created_at) VALUES (?, ?, ?, ?, ?)", a.organization(), a.id(), sealed, cipher.keyId(), now);
        }
        return new Registration(Totp.base32(secret), Totp.uri(issuer, label, secret));
    }

    /**
     * Checks a TOTP code (FR-IAM-002/2): the matching step must be above the last accepted one; it is stored, so the
     * same code never works twice. With {@code confirm}, an unconfirmed factor becomes confirmed by its first code.
     * Locks the factor row, so parallel requests cannot both use one step.
     */
    public boolean checkCode(StorageSession s, Account a, String code, Instant now, boolean confirm) {
        Optional<Row> row = s.queryOne("SELECT secret_ciphertext, key_id, confirmed_at, last_used_step FROM "
                + factorTable(a) + " WHERE " + owner(a) + " = ? FOR UPDATE", a.id());
        if (row.isEmpty() || (row.get().getInstant("confirmed_at") == null && !confirm)) {
            return false;
        }
        Long last = row.get().getLong("last_used_step");
        byte[] secret = cipher.decrypt(row.get().getString("secret_ciphertext"), row.get().getString("key_id"),
                a.binding());
        OptionalLong step = Totp.match(secret, code, now, last == null ? 0 : last);
        java.util.Arrays.fill(secret, (byte) 0);
        if (step.isEmpty()) {
            return false;
        }
        s.update("UPDATE " + factorTable(a) + " SET last_used_step = ?, confirmed_at = coalesce(confirmed_at, ?)"
                + " WHERE " + owner(a) + " = ?", step.getAsLong(), now, a.id());
        return true;
    }

    /**
     * Uses one recovery code (FR-IAM-002/3): the first unused code whose hash matches is marked used. The comparison
     * costs one Argon2id calculation per unused code; the caller runs it inside the password gate.
     */
    public boolean useRecoveryCode(StorageSession s, Account a, String typed, Instant now) {
        String code = normalize(typed);
        if (code == null) {
            return false;
        }
        for (Row r : s.query("SELECT id, code_hash FROM " + codeTable(a) + " WHERE " + owner(a)
                + " = ? AND used_at IS NULL ORDER BY id FOR UPDATE", a.id())) {
            if (hashing.matches(code, r.getString("code_hash"))) {
                s.update("UPDATE " + codeTable(a) + " SET used_at = ? WHERE id = ? AND used_at IS NULL", now,
                        r.getUuid("id"));
                return true;
            }
        }
        return false;
    }

    /** Replaces all recovery codes by 10 new ones and returns them once (shown only in this answer). */
    public List<String> newRecoveryCodes(StorageSession s, Account a, Instant now) {
        s.update("DELETE FROM " + codeTable(a) + " WHERE " + owner(a) + " = ?", a.id());
        List<String> codes = new ArrayList<>();
        for (int i = 0; i < RECOVERY_CODES; i++) {
            String code = randomCode();
            codes.add(code);
            String hash = hashing.hash(code.replace("-", ""));
            if (a.operator()) {
                s.update("INSERT INTO app.operator_recovery_code (id, operator_id, code_hash, created_at)"
                        + " VALUES (?, ?, ?, ?)", UUID.randomUUID(), a.id(), hash, now);
            } else {
                s.update("INSERT INTO app.user_recovery_code (organization_id, id, user_id, code_hash, created_at)"
                        + " VALUES (?, ?, ?, ?, ?)", a.organization(), UUID.randomUUID(), a.id(), hash, now);
            }
        }
        return List.copyOf(codes);
    }

    /** Removes factor and recovery codes (owner reset, FR-IAM-006/1); the number of factors removed. */
    public int remove(StorageSession s, Account a) {
        s.update("DELETE FROM " + codeTable(a) + " WHERE " + owner(a) + " = ?", a.id());
        return s.update("DELETE FROM " + factorTable(a) + " WHERE " + owner(a) + " = ?", a.id());
    }

    /** A recovery code looks like {@code abcd-efgh-jk}; dashes, spaces and capital letters are ignored. */
    static String normalize(String typed) {
        if (typed == null) {
            return null;
        }
        String code = typed.replace("-", "").replace(" ", "").toLowerCase(java.util.Locale.ROOT);
        return code.matches("[a-z0-9]{10}") ? code : null;
    }

    static boolean looksLikeRecoveryCode(String typed) {
        return normalize(typed) != null && !typed.replace(" ", "").matches("[0-9]{6}");
    }

    private static String randomCode() {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < 10; i++) {
            if (i == 4 || i == 8) {
                out.append('-');
            }
            out.append(ALPHABET[RANDOM.nextInt(ALPHABET.length)]);
        }
        return out.toString();
    }
}
