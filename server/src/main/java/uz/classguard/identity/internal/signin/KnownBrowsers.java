package uz.classguard.identity.internal.signin;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;

/**
 * Known browsers (FR-IAM-003/3 to /6, SECURITY_ARCHITECTURE §2.1, DATABASE_ARCHITECTURE §4, D-23, D-42, D-50, D-51).
 * A known browser only gets an own failure count, so that an attacker cannot lock out the real user; it is not a
 * sign-in and replaces no factor.
 * <ul>
 * <li>The cookie {@code __Host-cg_browser} holds up to {@link #MAX_VALUES} independent values (one per account),
 * separated by {@code .}; each has 256 random bits.</li>
 * <li>The server stores only SHA-256 over the value, the canonical sign-in name and the canonical address (operators:
 * a fixed mark that is no sign-in name, and the address), so a value has no effect for another account. Only the
 * record on the server counts.</li>
 * <li>Valid for 90 days from the sign-in that made the browser known; a later complete sign-in creates a new value
 * with the same end and deletes the earlier record (D-51).</li>
 * <li>At its own limit (5 failures in 15 minutes, D-50) the record is deleted, the end is recorded with its reason,
 * and a waiting time of kind (a) starts for the account and the present address.</li>
 * </ul>
 */
public final class KnownBrowsers {

    public static final Duration VALIDITY = Duration.ofDays(90);
    public static final int MAX_VALUES = 8;
    static final int OWN_LIMIT = 5;
    static final Duration OWN_WINDOW = Duration.ofMinutes(15);

    /** Mark in place of the sign-in name for operators; never a valid sign-in name (SRS §6.1). */
    private static final String OPERATOR_MARK = "*operator";
    private static final SecureRandom RANDOM = new SecureRandom();

    /**
     * A valid known browser of the account being signed in.
     *
     * @param organization the organization of a user, {@code null} for an operator
     */
    public record Known(String value, String hash, UUID id, OrganizationId organization, UUID account,
            Instant expiresAt) {
        @Override
        public String toString() {
            return "Known[" + id + "]";
        }
    }

    /** The value a complete sign-in gives this browser, and the value it replaces (or {@code null}). */
    public record Registered(String value, String replaced) {
        @Override
        public String toString() {
            return "Registered[values hidden]";
        }
    }

    private final Storage storage;
    private final AuditLog audit;

    public KnownBrowsers(Storage storage, AuditLog audit) {
        this.storage = storage;
        this.audit = audit;
    }

    /** The well-formed values of a cookie, at most {@link #MAX_VALUES}; anything else is ignored. */
    public static List<String> parse(String cookie) {
        List<String> values = new ArrayList<>();
        if (cookie == null || cookie.length() > MAX_VALUES * 44) {
            return values;
        }
        for (String value : cookie.split("\\.")) {
            if (value.matches("[A-Za-z0-9_-]{43}") && !values.contains(value) && values.size() < MAX_VALUES) {
                values.add(value);
            }
        }
        return values;
    }

    /** The cookie after a complete sign-in: the replaced value removed, the new one last, the oldest dropped. */
    public static String cookieAfter(List<String> earlier, Registered registered) {
        List<String> values = new ArrayList<>(earlier);
        values.remove(registered.replaced());
        values.add(registered.value());
        while (values.size() > MAX_VALUES) {
            values.remove(0);
        }
        return String.join(".", values);
    }

    static String hash(String value, String canonicalSignInName, String canonicalEmail) {
        String text = value + "\n" + (canonicalSignInName == null ? OPERATOR_MARK : canonicalSignInName) + "\n"
                + canonicalEmail;
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    /**
     * The first value that is a valid known browser of the typed account. One query per value, whether or not the
     * account exists, so the work does not show it.
     *
     * @param canonicalSignInName {@code null} for an operator
     */
    Optional<Known> find(List<String> values, String canonicalSignInName, String canonicalEmail, Instant now) {
        Optional<Known> found = Optional.empty();
        for (String value : values) {
            String hash = hash(value, canonicalSignInName, canonicalEmail);
            Optional<Known> known = canonicalSignInName == null
                    ? storage.inPlatform(Access.READ_ONLY, s -> s.queryOne("SELECT id, operator_id, expires_at FROM"
                            + " app.operator_known_browser WHERE value_hash = ? AND ended_at IS NULL", hash))
                            .map(r -> new Known(value, hash, r.getUuid("id"), null, r.getUuid("operator_id"),
                                    r.getInstant("expires_at")))
                    : storage.inPlatform(Access.READ_ONLY, s -> s.queryOne(
                            "SELECT * FROM lookup.user_known_browser(?)", hash))
                            .map(r -> new Known(value, hash, r.getUuid("browser_id"),
                                    new OrganizationId(r.getUuid("organization_id")), r.getUuid("user_id"),
                                    r.getInstant("expires_at")));
            if (found.isEmpty() && known.isPresent() && known.get().expiresAt().isAfter(now)) {
                found = known;
            }
        }
        return found;
    }

    /**
     * Inside the transaction of a complete sign-in (context of the account's organization, or the platform for an
     * operator): a new value for the account; an earlier known browser of this browser is deleted and its end kept.
     */
    public static Registered register(StorageSession s, SignInCompletion.PasswordAccepted accepted, Instant now) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String value = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        String hash = hash(value, accepted.canonicalSignInName(), accepted.canonicalEmail());
        Known earlier = accepted.knownBrowser();
        Instant expires = earlier == null ? now.plus(VALIDITY) : earlier.expiresAt();
        if (accepted.organization() == null) {
            if (earlier != null) {
                s.update("DELETE FROM app.operator_known_browser WHERE id = ?", earlier.id());
            }
            s.update("INSERT INTO app.operator_known_browser (id, operator_id, value_hash, started_at, expires_at)"
                    + " VALUES (?, ?, ?, ?, ?)", UUID.randomUUID(), accepted.user(), hash, now, expires);
        } else {
            if (earlier != null) {
                s.update("DELETE FROM app.user_known_browser WHERE id = ?", earlier.id());
            }
            s.update("INSERT INTO app.user_known_browser (organization_id, id, user_id, value_hash, started_at,"
                    + " expires_at) VALUES (?, ?, ?, ?, ?, ?)", accepted.organization(), UUID.randomUUID(),
                    accepted.user(), hash, now, expires);
        }
        return new Registered(value, earlier == null ? null : earlier.value());
    }

    /** True when this failure reaches the own limit, counting the pending attempt row of this request (D-50). */
    boolean ownLimitReached(StorageSession platform, Known known, Instant now) {
        return platform.queryOne("SELECT count(*) AS failures FROM app.sign_in_failure WHERE known_browser_hash = ?"
                + " AND kind IN ('password', 'second_factor') AND state IN ('pending', 'failure')"
                + " AND occurred_at > ?", known.hash(), now.minus(OWN_WINDOW)).orElseThrow().getLong("failures")
                >= OWN_LIMIT;
    }

    /**
     * Inside the closing transaction of a failure, in the context of the account's log: deletes the record and
     * stores the end with its reason (FR-AUD-004/4: always a single record).
     */
    void endAtOwnLimit(StorageSession s, Known known, String requestId, String networkAddress) {
        boolean operator = known.organization() == null;
        s.update("DELETE FROM app." + (operator ? "operator" : "user") + "_known_browser WHERE id = ?", known.id());
        TreeMap<String, String> details = new TreeMap<>();
        details.put("reason", "own_limit");
        details.put("known_browser_id", known.id().toString());
        AuditRecord record = new AuditRecord(requestId, ActorKind.SYSTEM, null, null, networkAddress,
                "access.known_browser_ended", AuditResult.SUCCESS, operator ? "operator" : "user", known.account(), null,
                details);
        if (operator) {
            audit.recordInPlatform(s, record);
        } else {
            audit.recordInOrganization(s, record);
        }
    }
}
