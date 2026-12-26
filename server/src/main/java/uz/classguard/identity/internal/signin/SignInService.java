package uz.classguard.identity.internal.signin;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.audit.api.CountedKind;
import uz.classguard.identity.internal.password.PasswordGate;
import uz.classguard.identity.internal.password.PasswordHashing;
import uz.classguard.organization.api.EmailAddress;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.organization.api.SignInName;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.RefusedRequests;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageException;
import uz.classguard.platform.api.StorageSession;

/**
 * Password step of a user's sign-in (FR-IAM-001, FR-IAM-003, FR-AUD-004/1, /2) in the order of D-132 (K-22 variant 3):
 * <ol>
 * <li>Overload first (D-52, D-63), then T0: the storage state (FR-AUD-004/6, /11). Either gives the one 503.</li>
 * <li>A running waiting time refuses without calculation, delayed like a calculation (D-62); the attempt is counted
 * in the window of its log, not recorded singly.</li>
 * <li>Inside a place of the password gate: T1 commits the attempt row ("pending", counts as a failure), then the
 * calculation runs outside every transaction, with equal work for unknown or malformed accounts.</li>
 * <li>T2, one transaction: success writes the session and its record and closes the attempt row; a failure records
 * singly below the limits of FR-AUD-004/1, otherwise counts in the window, and may start a waiting time.</li>
 * <li>A valid known browser of exactly this account ({@link KnownBrowsers}) is not stopped by a waiting time of (a)
 * to (c); its attempt rows carry its hash, count only for its own limit and never for (a) to (c). At its own limit
 * it ends in T2 with its record, and a waiting time of kind (a) starts for the account and the address.</li>
 * </ol>
 * The answer comes only after T2. Every storage failure starts the storage state and gives the one 503, with no
 * session; a stored attempt row still counts (FR-IAM-001/8). Records of unknown or malformed accounts hold only the
 * reason, the network address and the request number, never the typed text or its hash (FR-IAM-001/3).
 */
public final class SignInService {

    private final RefusedRequests refused;

    /**
     * Typed input of the password step, with the values of the known-browser cookie; {@link #toString()} shows
     * nothing.
     */
    public record Attempt(String signInName, String email, String password, String networkAddress, String requestId,
            List<String> knownBrowsers, String userAgent) {

        public Attempt {
            knownBrowsers = List.copyOf(knownBrowsers);
        }

        public Attempt(String signInName, String email, String password, String networkAddress, String requestId,
                List<String> knownBrowsers) {
            this(signInName, email, password, networkAddress, requestId, knownBrowsers, null);
        }

        public Attempt(String signInName, String email, String password, String networkAddress, String requestId) {
            this(signInName, email, password, networkAddress, requestId, List.of());
        }

        @Override
        public String toString() {
            return "Attempt[values hidden]";
        }
    }

    /** Typed input of the operator's password step ({@code POST /api/v1/operator-session}); hides its values. */
    public record OperatorAttempt(String email, String password, String networkAddress, String requestId,
            List<String> knownBrowsers, String userAgent) {

        public OperatorAttempt(String email, String password, String networkAddress, String requestId,
                List<String> knownBrowsers) {
            this(email, password, networkAddress, requestId, knownBrowsers, null);
        }

        public OperatorAttempt(String email, String password, String networkAddress, String requestId) {
            this(email, password, networkAddress, requestId, List.of());
        }

        @Override
        public String toString() {
            return "OperatorAttempt[values hidden]";
        }
    }

    /** A user (organization set) or a Platform Operator (organization {@code null}, state of the organization "active"). */
    private record Account(OrganizationId organization, String organizationState, UUID id, String state,
            String passwordHash) {
    }

    private enum Limit {
        ACCOUNT_ADDRESS("account_address"), ADDRESS("address"), ACCOUNT("account"),
        /** D-50: the own limit of a known browser; it starts a waiting time of kind (a). */
        KNOWN_BROWSER("known_browser");

        final String code;

        Limit(String code) {
            this.code = code;
        }
    }

    private final Storage storage;
    private final AuditLog audit;
    private final PasswordHashing hashing;
    private final PasswordGate gate;
    private final StorageState storageState;
    private final FailureKey failureKey;
    private final SignInSettings settings;
    private final Clock clock;
    private final Semaphore delayed;
    private final SignInCompletion completion;
    private final KnownBrowsers knownBrowsers;

    public SignInService(Storage storage, AuditLog audit, PasswordHashing hashing, PasswordGate gate,
            StorageState storageState, FailureKey failureKey, SignInSettings settings, Clock clock,
            SignInCompletion completion) {
        this(storage, audit, hashing, gate, storageState, failureKey, settings, clock, completion,
                RefusedRequests.NONE);
    }

    /** As above, with the counting of refused sign-ins (NFR-OBS-004, D-135). */
    public SignInService(Storage storage, AuditLog audit, PasswordHashing hashing, PasswordGate gate,
            StorageState storageState, FailureKey failureKey, SignInSettings settings, Clock clock,
            SignInCompletion completion, RefusedRequests refused) {
        this.refused = java.util.Objects.requireNonNull(refused, "refused");
        this.completion = java.util.Objects.requireNonNull(completion, "completion");
        this.storage = storage;
        this.audit = audit;
        this.hashing = hashing;
        this.gate = gate;
        this.storageState = storageState;
        this.failureKey = failureKey;
        this.settings = settings;
        this.clock = clock;
        this.delayed = new Semaphore(settings.delayedLimit());
        this.knownBrowsers = new KnownBrowsers(storage, audit);
    }

    /** The password step of a user of an organization. */
    public SignInResult signIn(Attempt attempt) {
        return run(attempt, false);
    }

    /**
     * The password step of a Platform Operator: the same order, limits, neutral answers and equal work as for users
     * (SRS §6, FR-IAM-001, FR-IAM-003); its records go to the platform log, its counting key is of its own kind.
     */
    public SignInResult signInOperator(OperatorAttempt attempt) {
        return run(new Attempt(null, attempt.email(), attempt.password(), attempt.networkAddress(),
                attempt.requestId(), attempt.knownBrowsers(), attempt.userAgent()), true);
    }

    private SignInResult run(Attempt attempt, boolean operator) {
        if (gate.overloaded()) {
            refused.count(RefusedRequests.Kind.OVERLOADED);
            return new SignInResult.Unavailable();
        }
        if (storageState.refusesSignIn()) {
            refused.count(RefusedRequests.Kind.STORAGE);
            return new SignInResult.Unavailable();
        }
        String network = FailureKey.network(attempt.networkAddress());
        String key = operator ? failureKey.operatorHash(attempt.email())
                : failureKey.accountHash(attempt.signInName(), attempt.email());
        SignInName name = null;
        EmailAddress email;
        try {
            if (!operator) {
                name = SignInName.parse(attempt.signInName());
            }
            email = EmailAddress.parse(attempt.email(), "email");
        } catch (InvalidInput e) {
            name = null;
            email = null;
        }
        try {
            Optional<Account> account = email == null ? Optional.empty()
                    : operator ? lookupOperator(email) : lookup(name, email);
            boolean known = account.isPresent();
            UUID existing = account.map(Account::id).orElse(null);
            // FR-IAM-003/3, /4: a valid known browser of exactly this account has its own count and is not affected
            // by (a) to (c). Looked up for every well-formed attempt, so the work does not show the account.
            String canonicalName = name == null ? null : name.value();
            Optional<KnownBrowsers.Known> browser = email == null ? Optional.empty()
                    : knownBrowsers.find(attempt.knownBrowsers(), canonicalName, email.value(), now())
                            .filter(b -> existing != null && existing.equals(b.account())
                                    && java.util.Objects.equals(b.organization(), account.get().organization()));
            if (browser.isEmpty() && waitingTimeRuns(key, network)) {
                countIn(account.map(Account::organization), CountedKind.BLOCKED, existing);
                delay();
                return new SignInResult.Refused();
            }
            UUID attemptId = UUID.randomUUID();
            String storedHash = existing == null ? null : account.get().passwordHash();
            String browserHash = browser.map(KnownBrowsers.Known::hash).orElse(null);
            Boolean passwordMatches = gate.run(() -> {
                // T1 (D-132). FR-AUD-004/7, AT-006: all limits also hold for parallel requests. The attempts of
                // T1 of every password step is serialized by the lock of one row (change file 0010; at most as many
                // wait as the gate lets calculate), and an attempt whose limit is already reached by earlier
                // attempts is blocked before any calculation.
                boolean pending = storage.inPlatform(Access.READ_WRITE, s -> {
                    s.queryOne("SELECT singleton FROM app.sign_in_serial FOR UPDATE").orElseThrow();
                    boolean reached = browser.isPresent() ? knownBrowsers.ownLimitReached(s, browser.get(), now())
                            : blockedInOneRead(s, key, network);
                    if (reached) {
                        return false;
                    }
                    s.update("INSERT INTO app.sign_in_failure (id, key_hash, network, occurred_at, kind, request_id,"
                            + " state, known_browser_hash) VALUES (?, ?, ?, ?, 'password', ?, 'pending', ?)",
                            attemptId, key, network, now(), attempt.requestId(), browserHash);
                    return true;
                });
                return pending ? hashing.matches(attempt.password(), storedHash) : null;
            });
            if (passwordMatches == null) {
                countIn(account.map(Account::organization), CountedKind.BLOCKED, existing);
                delay();
                return new SignInResult.Refused();
            }
            if (passwordMatches && "active".equals(account.get().organizationState())
                    && "active".equals(account.get().state())) {
                return succeed(account.get(), attemptId, attempt, canonicalName, email.value(),
                        browser.orElse(null), key);
            }
            String reason = email == null ? "wrong_form" : !known ? (operator ? "unknown_account"
                    : "unknown_organization") : existing == null ? "unknown_account"
                    : !"active".equals(account.get().organizationState()) ? "suspended_organization"
                    : "not_completed".equals(account.get().state()) ? "incomplete_account"
                    : !"active".equals(account.get().state()) ? "disabled_account" : "wrong_password";
            fail(account, attemptId, key, network, attempt, reason, operator, browser);
            // D-192: a correct password of an active account in a suspended organization is told so; the record above
            // keeps the reason, the answer names only the suspension.
            if (passwordMatches && "suspended_organization".equals(reason) && "active".equals(account.get().state())) {
                return new SignInResult.OrganizationSuspended();
            }
            return new SignInResult.Refused();
        } catch (PasswordGate.Overloaded e) {
            refused.count(RefusedRequests.Kind.OVERLOADED);
            return new SignInResult.Unavailable();
        } catch (StorageException e) {
            storageState.start();
            refused.count(RefusedRequests.Kind.STORAGE);
            return new SignInResult.Unavailable();
        }
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    /** Organization known: the row; account columns empty for an unknown address. Unknown organization: empty. */
    private Optional<Account> lookup(SignInName name, EmailAddress email) {
        return storage.inPlatform(Access.READ_ONLY, s -> s.queryOne(
                "SELECT * FROM lookup.sign_in_account(?, ?)", name.value(), email.value()))
                .map(r -> new Account(new OrganizationId(r.getUuid("organization_id")),
                        r.getString("organization_state"), r.getUuid("account_id"), r.getString("account_state"),
                        r.getString("password_hash")));
    }

    /**
     * A Platform Operator by address, in the platform context. An account whose setup is not completed has no
     * password and is refused with equal work.
     */
    private Optional<Account> lookupOperator(EmailAddress email) {
        return storage.inPlatform(Access.READ_ONLY, s -> s.queryOne(
                "SELECT id, state, password_hash FROM app.operator_account WHERE email = ?", email.value()))
                .map(r -> new Account(null, "active", r.getUuid("id"), r.getString("state"),
                        r.getString("password_hash")));
    }

    /** FR-IAM-003/2, /5: a waiting time of any limit that covers this account or address still runs. */
    private boolean waitingTimeRuns(String key, String network) {
        return storage.inPlatform(Access.READ_ONLY, s -> waitingTimeRuns(s, key, network));
    }

    boolean waitingTimeRuns(StorageSession s, String key, String network) {
        Instant since = now().minus(settings.waitingTime());
        return s.queryOne("SELECT 1 AS one FROM app.sign_in_failure"
                + " WHERE kind = 'wait_start' AND occurred_at > ? AND ((wait_limit = 'account_address'"
                + " AND key_hash = ? AND network = ?) OR (wait_limit = 'address' AND network = ?)"
                + " OR (wait_limit = 'account' AND key_hash = ?)) LIMIT 1", since, key, network, network, key)
                .isPresent();
    }

    /** D-62: a delayed answer while fewer than the limit are delayed; above it the 401 comes at once. */
    private void delay() {
        if (delayed.tryAcquire()) {
            try {
                Thread.sleep(settings.blockedDelay().toMillis());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                delayed.release();
            }
        }
    }

    private void countIn(Optional<OrganizationId> organization, CountedKind kind, UUID existing) {
        if (organization.isPresent()) {
            storage.inOrganization(organization.get(), Access.READ_WRITE, s -> {
                audit.count(s, kind, existing);
                return null;
            });
        } else {
            storage.inPlatform(Access.READ_WRITE, s -> {
                audit.count(s, kind, null);
                return null;
            });
        }
    }

    private SignInResult succeed(Account account, UUID attemptId, Attempt attempt, String canonicalName,
            String canonicalEmail, KnownBrowsers.Known browser, String key) {
        SignInCompletion.PasswordAccepted accepted = new SignInCompletion.PasswordAccepted(account.organization(),
                account.id(), attempt, canonicalName, canonicalEmail, browser);
        if (account.organization() == null) {
            return storage.inPlatform(Access.READ_WRITE, s -> {
                SignInResult result = completion.complete(s, accepted);
                close(s, attemptId, "success");
                return pending(s, result, accepted, key);
            });
        }
        return storage.inOrganization(account.organization(), Access.READ_WRITE, s -> {
            SignInResult result = completion.complete(s, accepted);
            s.changeToPlatform();
            close(s, attemptId, "success");
            return pending(s, result, accepted, key);
        });
    }

    /** D-181 Q3: the pending second step is stored in the same transaction (platform context). */
    private SignInResult pending(StorageSession platform, SignInResult result,
            SignInCompletion.PasswordAccepted accepted, String key) {
        if (result instanceof SignInResult.FactorNeeded f) {
            return new SignInResult.FactorNeeded(f.step(),
                    SignInChallenges.create(platform, accepted, f.step(), key, now()));
        }
        return result;
    }

    // ---------------------------------------------------------------- shared with the second step (D-181)

    KnownBrowsers knownBrowsers() {
        return knownBrowsers;
    }

    SignInSettings settings() {
        return settings;
    }

    StorageState storageState() {
        return storageState;
    }

    Instant currentTime() {
        return now();
    }

    /** Closes a failed attempt row and starts a waiting time when a limit is reached (FR-IAM-003/1, /2). */
    void closeFailed(StorageSession platform, UUID attemptId, String key, String network,
            Optional<String> startedLimit) {
        closeFailure(platform, attemptId, key, network, startedLimit.map(Limit::valueOf));
    }

    /** The limit that this failure reaches, by its enum name, for {@link #closeFailed}. */
    Optional<String> reachedLimitName(StorageSession platform, String key, String network,
            KnownBrowsers.Known browser) {
        if (browser != null) {
            return knownBrowsers.ownLimitReached(platform, browser, now()) ? Optional.of(Limit.KNOWN_BROWSER.name())
                    : Optional.empty();
        }
        return reachedLimit(platform, key, network).map(Limit::name);
    }

    private static void close(StorageSession s, UUID attemptId, String state) {
        int changed = s.update("UPDATE app.sign_in_failure SET state = ? WHERE id = ? AND state = 'pending'", state,
                attemptId);
        if (changed != 1) {
            throw new IllegalStateException("sign-in: attempt row not pending");
        }
    }

    private void fail(Optional<Account> account, UUID attemptId, String key, String network, Attempt attempt,
            String reason, boolean operator, Optional<KnownBrowsers.Known> browser) {
        Optional<OrganizationId> organization = account.map(Account::organization);
        UUID existing = account.map(Account::id).orElse(null);
        TreeMap<String, String> details = new TreeMap<>();
        details.put("reason", reason);
        // Counted before T2 in an own read (the table is closed in an organization context); the attempt row of this
        // request is already committed and pending, so it counts. Parallel failures may both start a waiting time,
        // which only repeats the same refusal.
        Optional<Limit> started = storage.inPlatform(Access.READ_ONLY, p -> browser.isPresent()
                ? (knownBrowsers.ownLimitReached(p, browser.get(), now()) ? Optional.of(Limit.KNOWN_BROWSER)
                        : Optional.<Limit>empty())
                : reachedLimit(p, key, network));
        boolean endBrowser = browser.isPresent() && started.isPresent();
        if (organization.isPresent()) {
            storage.inOrganization(organization.get(), Access.READ_WRITE, s -> {
                if (endBrowser) {
                    knownBrowsers.endAtOwnLimit(s, browser.get(), attempt.requestId(), attempt.networkAddress());
                }
                recordOrCount(s, attempt, existing, details, started, false);
                s.changeToPlatform();
                closeFailure(s, attemptId, key, network, started);
                return null;
            });
        } else {
            storage.inPlatform(Access.READ_WRITE, s -> {
                closeFailure(s, attemptId, key, network, started);
                if (endBrowser) {
                    knownBrowsers.endAtOwnLimit(s, browser.get(), attempt.requestId(), attempt.networkAddress());
                }
                recordOrCount(s, attempt, operator ? existing : null, details, started, operator);
                return null;
            });
        }
    }

    private void recordOrCount(StorageSession s, Attempt attempt, UUID existing, TreeMap<String, String> details,
            Optional<Limit> started, boolean operator) {
        TreeMap<String, String> all = new TreeMap<>(details);
        started.ifPresent(limit -> all.put("waiting_limit", limit.code));
        AuditRecord record = new AuditRecord(attempt.requestId(), operator ? ActorKind.OPERATOR : ActorKind.USER,
                null, null, attempt.networkAddress(), started.isPresent() ? "signin.wait_started" : "signin.failed",
                AuditResult.REFUSED, existing == null ? null : operator ? "operator" : "user", existing, null, all);
        if (audit.recordFailureWithinLimit(s, record, settings.recordsPerHour(), settings.recordsPerDay())
                .isEmpty()) {
            audit.count(s, started.isPresent() ? CountedKind.COMBINED_START : CountedKind.OVER_LIMIT, existing);
        }
    }

    /**
     * T1 decision (FR-IAM-003/1, /2, /5, FR-AUD-004/7): a running waiting time, or a limit already reached by the
     * attempts before this one. One statement, so one snapshot under READ COMMITTED: a waiting time that another
     * transaction commits meanwhile is either seen (then it blocks) or not seen (then the counts before it, which
     * started it, block). Rows of T1 cannot appear meanwhile, because T1 holds the lock of {@code app.sign_in_serial}.
     */
    boolean blockedInOneRead(StorageSession s, String key, String network) {
        Instant now = now();
        long waiting = settings.waitingTime().toSeconds();
        Row row = s.queryOne("WITH w AS (SELECT wait_limit, max(occurred_at) AS started FROM app.sign_in_failure"
                + " WHERE kind = 'wait_start' AND ((wait_limit = 'account_address' AND key_hash = ? AND network = ?)"
                + " OR (wait_limit = 'address' AND network = ?) OR (wait_limit = 'account' AND key_hash = ?))"
                + " GROUP BY wait_limit),"
                + " e AS (SELECT"
                + " (SELECT started FROM w WHERE wait_limit = 'account_address') + ? * interval '1 second' AS aa,"
                + " (SELECT started FROM w WHERE wait_limit = 'address') + ? * interval '1 second' AS ad,"
                + " (SELECT started FROM w WHERE wait_limit = 'account') + ? * interval '1 second' AS ac)"
                + " SELECT EXISTS (SELECT 1 FROM w WHERE started > ?) AS waiting,"
                + " count(*) FILTER (WHERE f.key_hash = ? AND f.network = ? AND f.occurred_at > ?"
                + " AND (e.aa IS NULL OR f.occurred_at > e.aa)) AS account_address,"
                + " count(*) FILTER (WHERE f.network = ? AND f.occurred_at > ?"
                + " AND (e.ad IS NULL OR f.occurred_at > e.ad)) AS address,"
                + " count(*) FILTER (WHERE f.key_hash = ? AND f.kind = 'password' AND f.occurred_at > ?"
                + " AND (e.ac IS NULL OR f.occurred_at > e.ac)) AS account"
                + " FROM e LEFT JOIN app.sign_in_failure f ON f.kind IN ('password', 'second_factor')"
                + " AND f.state IN ('pending', 'failure') AND f.known_browser_hash IS NULL AND f.occurred_at > ?"
                + " GROUP BY e.aa, e.ad, e.ac",
                key, network, network, key, waiting, waiting, waiting, now.minus(settings.waitingTime()),
                key, network, now.minus(settings.shortWindow()),
                network, now.minus(settings.shortWindow()),
                key, now.minus(settings.longWindow()),
                now.minus(settings.longWindow())).orElseThrow();
        return row.getBoolean("waiting") || row.getLong("account_address") >= settings.accountAddress()
                || row.getLong("address") >= settings.address() || row.getLong("account") >= settings.accountPasswords();
    }

    /** FR-IAM-003/1: the first limit that this failure reaches, counting the attempt row of this request. */
    Optional<Limit> reachedLimit(StorageSession p, String key, String network) {
        Instant now = now();
        Row counts = p.queryOne("SELECT"
                + " count(*) FILTER (WHERE key_hash = ? AND network = ? AND occurred_at > ?) AS account_address,"
                + " count(*) FILTER (WHERE network = ? AND occurred_at > ?) AS address,"
                + " count(*) FILTER (WHERE key_hash = ? AND kind = 'password' AND occurred_at > ?) AS account"
                + " FROM app.sign_in_failure WHERE kind IN ('password', 'second_factor')"
                + " AND state IN ('pending', 'failure') AND known_browser_hash IS NULL AND occurred_at > ?",
                key, network, since(p, Limit.ACCOUNT_ADDRESS, key, network, now.minus(settings.shortWindow())),
                network, since(p, Limit.ADDRESS, key, network, now.minus(settings.shortWindow())),
                key, since(p, Limit.ACCOUNT, key, network, now.minus(settings.longWindow())),
                now.minus(settings.longWindow())).orElseThrow();
        for (Limit limit : List.of(Limit.ACCOUNT_ADDRESS, Limit.ADDRESS, Limit.ACCOUNT)) {
            int max = switch (limit) {
                case ACCOUNT_ADDRESS -> settings.accountAddress();
                case ADDRESS -> settings.address();
                case ACCOUNT -> settings.accountPasswords();
                case KNOWN_BROWSER -> throw new IllegalStateException("own limit of a known browser");
            };
            if (counts.getLong(limit.code) >= max) {
                return Optional.of(limit);
            }
        }
        return Optional.empty();
    }

    /** FR-IAM-003/5: after the end of a waiting time, counting starts again. */
    private static Instant sinceFor(Optional<Row> last, Instant windowStart, SignInSettings settings) {
        Instant started = last.map(r -> r.getInstant("started")).orElse(null);
        if (started == null) {
            return windowStart;
        }
        Instant end = started.plus(settings.waitingTime());
        return end.isAfter(windowStart) ? end : windowStart;
    }

    private Instant since(StorageSession p, Limit limit, String key, String network, Instant windowStart) {
        String match = switch (limit) {
            case ACCOUNT_ADDRESS -> "key_hash = ? AND network = ?";
            case ADDRESS -> "network = ?";
            case ACCOUNT -> "key_hash = ?";
            case KNOWN_BROWSER -> throw new IllegalStateException("own limit of a known browser");
        };
        Object[] values = switch (limit) {
            case ACCOUNT_ADDRESS -> new Object[] {limit.code, key, network};
            case ADDRESS -> new Object[] {limit.code, network};
            case ACCOUNT -> new Object[] {limit.code, key};
            case KNOWN_BROWSER -> throw new IllegalStateException("own limit of a known browser");
        };
        Optional<Row> last = p.queryOne("SELECT max(occurred_at) AS started FROM app.sign_in_failure"
                + " WHERE kind = 'wait_start' AND wait_limit = ? AND " + match, values);
        return sinceFor(last, windowStart, settings);
    }

    private void closeFailure(StorageSession s, UUID attemptId, String key, String network, Optional<Limit> started) {
        close(s, attemptId, "failure");
        if (started.isPresent()) {
            s.update("INSERT INTO app.sign_in_failure (id, key_hash, network, occurred_at, kind, wait_limit, state)"
                    + " VALUES (?, ?, ?, ?, 'wait_start', ?, 'failure')", UUID.randomUUID(), key, network, now(),
                    started.get() == Limit.KNOWN_BROWSER ? Limit.ACCOUNT_ADDRESS.code : started.get().code);
        }
    }
}
