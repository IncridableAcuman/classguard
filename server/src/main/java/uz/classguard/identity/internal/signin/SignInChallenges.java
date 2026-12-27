package uz.classguard.identity.internal.signin;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.StorageSession;

/**
 * The pending second step of a sign-in (D-181 Q3, change file 0027 {@code app.sign_in_challenge}): created after a
 * correct password, found by the hash of the value in the browser's cookie, valid for 5 minutes and at most 5 wrong
 * codes, ended by the complete sign-in. Platform context only.
 */
final class SignInChallenges {

    static final Duration VALIDITY = Duration.ofMinutes(5);
    static final int MAX_FAILURES = 5;

    /** A pending step. {@code organization} is {@code null} for a Platform Operator. */
    record Challenge(UUID id, OrganizationId organization, UUID account, String step, String canonicalSignInName,
            String canonicalEmail, String failureKey, int failures) {
    }

    private SignInChallenges() {
    }

    static SessionToken create(StorageSession platform, SignInCompletion.PasswordAccepted accepted, String step,
            String failureKey, Instant now) {
        // Expired steps are removed while new ones are made; they are useless after 5 minutes anyway.
        platform.update("DELETE FROM app.sign_in_challenge WHERE expires_at < ?", now.minus(VALIDITY));
        SessionToken token = SessionToken.random();
        platform.update("INSERT INTO app.sign_in_challenge (id, token_hash, organization_id, account_id, step,"
                + " canonical_sign_in_name, canonical_email, failure_key_hash, network_address, created_at, expires_at)"
                + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", UUID.randomUUID(), token.hash(),
                accepted.organization(), accepted.user(), SignInResult.FactorNeeded.REGISTER.equals(step) ? "register"
                        : "verify", accepted.canonicalSignInName(), accepted.canonicalEmail(), failureKey,
                SessionDetails.address(accepted), now, now.plus(VALIDITY));
        return token;
    }

    /** The open step of this value, if it has not expired; locked with {@code forUpdate}. */
    static Optional<Challenge> find(StorageSession platform, String value, Instant now, boolean forUpdate) {
        SessionToken token;
        try {
            token = SessionToken.of(value);
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
        return platform.queryOne("SELECT id, organization_id, account_id, step, canonical_sign_in_name,"
                + " canonical_email, failure_key_hash, failures FROM app.sign_in_challenge WHERE token_hash = ?"
                + " AND ended_at IS NULL AND expires_at > ? AND failures < ?" + (forUpdate ? " FOR UPDATE" : ""),
                token.hash(), now, MAX_FAILURES).map(SignInChallenges::challenge);
    }

    private static Challenge challenge(Row r) {
        UUID organization = r.getUuid("organization_id");
        return new Challenge(r.getUuid("id"), organization == null ? null : new OrganizationId(organization),
                r.getUuid("account_id"), r.getString("step"), r.getString("canonical_sign_in_name"),
                r.getString("canonical_email"), r.getString("failure_key_hash"), r.getInteger("failures"));
    }

    /** A wrong code; the step ends at its fifth. */
    static void failed(StorageSession platform, UUID id, Instant now) {
        platform.update("UPDATE app.sign_in_challenge SET failures = failures + 1,"
                + " ended_at = CASE WHEN failures + 1 >= ? THEN greatest(?, created_at) ELSE ended_at END"
                + " WHERE id = ? AND ended_at IS NULL", MAX_FAILURES, now, id);
    }

    /** D-247: after the code of an access recovery of a lost factor, the same step registers a new factor. */
    static void toRegistration(StorageSession platform, UUID id) {
        if (platform.update("UPDATE app.sign_in_challenge SET step = 'register', failures = 0 WHERE id = ?"
                + " AND ended_at IS NULL", id) != 1) {
            throw new IllegalStateException("sign-in step: not open");
        }
    }

    static void end(StorageSession platform, UUID id, Instant now) {
        platform.update("UPDATE app.sign_in_challenge SET ended_at = greatest(?, created_at) WHERE id = ?"
                + " AND ended_at IS NULL", now, id);
    }
}
