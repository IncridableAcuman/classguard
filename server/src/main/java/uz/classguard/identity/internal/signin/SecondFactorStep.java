package uz.classguard.identity.internal.signin;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import uz.classguard.identity.internal.notice.SecurityNotices;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.audit.api.CountedKind;
import uz.classguard.identity.internal.password.PasswordGate;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageException;
import uz.classguard.platform.api.StorageSession;

/**
 * The second step of a sign-in and the repeated verification "V" (D-181, FR-IAM-002, FR-IAM-003, FR-IAM-005):
 * <ul>
 * <li>{@link #register}: an account without a confirmed factor gets a new secret, shown once as text and
 * {@code otpauth://} text.</li>
 * <li>{@link #complete}: the code of the pending step. For a registration, the first correct TOTP code confirms the
 * factor and 10 recovery codes are made and shown once. For a check, a TOTP code or one recovery code. Wrong codes are
 * attempt rows of kind {@code second_factor}: they count for the limits of FR-IAM-003 (a) to (c), or only for the own
 * limit of a known browser (D-50), and may start a waiting time; a running waiting time refuses before any check. The
 * step ends after 5 wrong codes or 5 minutes. Only a correct factor opens the session ({@link SessionOpening}).</li>
 * <li>{@link #verify}: a TOTP code sets the verification time of the own session; a recovery code never does. After 5
 * wrong codes within 15 minutes the session is ended, so a stolen session cannot guess codes.</li>
 * </ul>
 * Storage failures give the one 503 and start the storage state, as in the password step.
 */
public final class SecondFactorStep {

    public static final String ISSUER = "ClassGuard";
    static final int VERIFY_FAILURES = 5;
    static final Duration VERIFY_WINDOW = Duration.ofMinutes(15);

    /** The typed second step. {@link #toString()} shows nothing. */
    public record Request(String challenge, String code, List<String> knownBrowsers, String networkAddress,
            String userAgent, String requestId) {

        public Request {
            knownBrowsers = knownBrowsers == null ? List.of() : List.copyOf(knownBrowsers);
        }

        @Override
        public String toString() {
            return "Request[values hidden]";
        }
    }

    /** Outcome of {@link #complete}. */
    public sealed interface Outcome {
        /** The session; {@code recoveryCodes} only after a registration (shown once), otherwise empty. */
        record SignedIn(SignInResult.SignedIn session, List<String> recoveryCodes) implements Outcome {
            @Override
            public String toString() {
                return "SignedIn[values hidden]";
            }
        }

        /** Wrong or reused code; the step may still be repeated. */
        record CodeRefused() implements Outcome {
        }

        /**
         * D-247: the code of a ready access recovery of a lost factor; the factor was removed and the same pending
         * step now registers a new one.
         */
        record FactorRecovered() implements Outcome {
        }

        /** No pending step (unknown, expired, ended or of the other kind) or a running waiting time. */
        record Refused() implements Outcome {
        }

        /** The one 503. */
        record Unavailable() implements Outcome {
        }
    }

    /**
     * D-247 (FR-IAM-006/4): the code of a ready access recovery of a lost factor, accepted once at the second step
     * after the correct password; implemented by the access recoveries, which also remove the factor.
     */
    @FunctionalInterface
    public interface FactorRecovery {
        boolean use(StorageSession s, SecondFactors.Account account, String code, Instant now);

        FactorRecovery NONE = (s, account, code, now) -> false;
    }

    private final Storage storage;
    private final AuditLog audit;
    private final SecondFactors factors;
    private final SignInService signIn;
    private final PasswordGate gate;
    private final FactorRecovery factorRecovery;
    private final Map<UUID, ArrayDeque<Instant>> verifyFailures = new ConcurrentHashMap<>();

    public SecondFactorStep(Storage storage, AuditLog audit, SecondFactors factors, SignInService signIn,
            PasswordGate gate) {
        this(storage, audit, factors, signIn, gate, FactorRecovery.NONE);
    }

    public SecondFactorStep(Storage storage, AuditLog audit, SecondFactors factors, SignInService signIn,
            PasswordGate gate, FactorRecovery factorRecovery) {
        this.storage = storage;
        this.audit = audit;
        this.factors = factors;
        this.signIn = signIn;
        this.gate = gate;
        this.factorRecovery = factorRecovery;
    }

    private Instant now() {
        return signIn.currentTime();
    }

    // ---------------------------------------------------------------- registration

    /** A new secret for the pending registration; empty when there is none. */
    public Optional<SecondFactors.Registration> register(String challengeValue) {
        if (signIn.storageState().refusesSignIn()) {
            throw new StorageException.Unavailable("storage state");
        }
        Instant now = now();
        Optional<SignInChallenges.Challenge> found = storage.inPlatform(Access.READ_ONLY,
                s -> SignInChallenges.find(s, challengeValue, now, false));
        if (found.isEmpty() || !"register".equals(found.get().step())) {
            return Optional.empty();
        }
        SignInChallenges.Challenge c = found.get();
        SecondFactors.Account account = new SecondFactors.Account(c.organization(), c.account());
        String label = c.canonicalSignInName() == null ? c.canonicalEmail()
                : c.canonicalEmail() + " (" + c.canonicalSignInName() + ")";
        return Optional.of(inAccount(account, s -> factors.startRegistration(s, account, ISSUER, label, now)));
    }

    // ---------------------------------------------------------------- the code of the step

    public Outcome complete(Request request) {
        if (signIn.storageState().refusesSignIn()) {
            return new Outcome.Unavailable();
        }
        String network;
        try {
            network = FailureKey.network(request.networkAddress());
        } catch (IllegalArgumentException e) {
            return new Outcome.Refused();
        }
        try {
            Instant now = now();
            Optional<SignInChallenges.Challenge> found = storage.inPlatform(Access.READ_ONLY,
                    s -> SignInChallenges.find(s, request.challenge(), now, false));
            if (found.isEmpty()) {
                return new Outcome.Refused();
            }
            SignInChallenges.Challenge c = found.get();
            SecondFactors.Account account = new SecondFactors.Account(c.organization(), c.account());
            KnownBrowsers.Known browser = signIn.knownBrowsers().find(request.knownBrowsers(),
                    c.canonicalSignInName(), c.canonicalEmail(), now)
                    .filter(b -> c.account().equals(b.account())
                            && java.util.Objects.equals(b.organization(), c.organization()))
                    .orElse(null);
            UUID attemptId = UUID.randomUUID();
            boolean allowed = storage.inPlatform(Access.READ_WRITE, s -> {
                s.queryOne("SELECT singleton FROM app.sign_in_serial FOR UPDATE").orElseThrow();
                boolean blocked = browser != null ? signIn.knownBrowsers().ownLimitReached(s, browser, now)
                        : signIn.blockedInOneRead(s, c.failureKey(), network);
                if (blocked) {
                    return false;
                }
                s.update("INSERT INTO app.sign_in_failure (id, key_hash, network, occurred_at, kind, request_id,"
                        + " state, known_browser_hash) VALUES (?, ?, ?, ?, 'second_factor', ?, 'pending', ?)",
                        attemptId, c.failureKey(), network, now, request.requestId(),
                        browser == null ? null : browser.hash());
                return true;
            });
            if (!allowed) {
                return new Outcome.Refused();
            }
            boolean register = "register".equals(c.step());
            boolean recovery = !register && SecondFactors.looksLikeRecoveryCode(request.code());
            Optional<Outcome> success = inAccount(account, s -> {
                boolean correct = recovery
                        ? gate.run(() -> factors.useRecoveryCode(s, account, request.code(), now))
                        : factors.checkCode(s, account, request.code(), now, register);
                if (!correct && !register && !account.operator()
                        && factorRecovery.use(s, account, request.code(), now)) {
                    // D-247: the factor is gone; the same pending step now registers a new one.
                    s.changeToPlatform();
                    closeSuccess(s, attemptId);
                    SignInChallenges.toRegistration(s, c.id());
                    return Optional.<Outcome>of(new Outcome.FactorRecovered());
                }
                if (!correct) {
                    return Optional.<Outcome>empty();
                }
                List<String> codes = List.of();
                if (register) {
                    codes = gate.run(() -> factors.newRecoveryCodes(s, account, now));
                    record(s, account, request, "factor.registered", AuditResult.SUCCESS, new TreeMap<>());
                } else if (recovery) {
                    TreeMap<String, String> details = new TreeMap<>();
                    details.put("recovery_codes_left",
                            Integer.toString(factors.state(s, account).recoveryCodesLeft()));
                    record(s, account, request, "factor.recovery_code_used", AuditResult.SUCCESS, details);
                    if (account.organization() != null) {
                        // D-182: the user learns that a recovery code was used, in case it was not them.
                        SecurityNotices.add(s, account.organization(), List.of(account.id()),
                                SecurityNotices.RECOVERY_CODE_USED, details, now);
                    }
                }
                SignInService.Attempt attempt = new SignInService.Attempt(c.canonicalSignInName(),
                        c.canonicalEmail(), null, request.networkAddress(), request.requestId(),
                        request.knownBrowsers(), request.userAgent());
                SignInResult.SignedIn opened = SessionOpening.open(s, audit, new SignInCompletion.PasswordAccepted(
                        c.organization(), c.account(), attempt, c.canonicalSignInName(), c.canonicalEmail(), browser),
                        now, !recovery);
                if (!account.operator()) {
                    s.changeToPlatform();
                }
                closeSuccess(s, attemptId);
                SignInChallenges.end(s, c.id(), now);
                return Optional.<Outcome>of(new Outcome.SignedIn(opened, codes));
            });
            if (success.isPresent()) {
                return success.get();
            }
            refuse(account, c, request, attemptId, network, browser, now);
            return new Outcome.CodeRefused();
        } catch (PasswordGate.Overloaded e) {
            return new Outcome.Unavailable();
        } catch (StorageException e) {
            signIn.storageState().start();
            return new Outcome.Unavailable();
        }
    }

    private void refuse(SecondFactors.Account account, SignInChallenges.Challenge c, Request request,
            UUID attemptId, String network, KnownBrowsers.Known browser, Instant now) {
        Optional<String> limit = storage.inPlatform(Access.READ_ONLY,
                p -> signIn.reachedLimitName(p, c.failureKey(), network, browser));
        TreeMap<String, String> details = new TreeMap<>();
        details.put("reason", "wrong_code");
        limit.ifPresent(l -> details.put("waiting_limit", l.toLowerCase(java.util.Locale.ROOT)));
        inAccount(account, s -> {
            if (browser != null && limit.isPresent()) {
                signIn.knownBrowsers().endAtOwnLimit(s, browser, request.requestId(), request.networkAddress());
            }
            AuditRecord record = new AuditRecord(request.requestId(), account.operator() ? ActorKind.OPERATOR
                    : ActorKind.USER, null, null, request.networkAddress(), "signin.factor_failed",
                    AuditResult.REFUSED, account.operator() ? "operator" : "user", account.id(), null, details);
            if (audit.recordFailureWithinLimit(s, record, signIn.settings().recordsPerHour(),
                    signIn.settings().recordsPerDay()).isEmpty()) {
                audit.count(s, CountedKind.OVER_LIMIT, account.id());
            }
            if (!account.operator()) {
                s.changeToPlatform();
            }
            signIn.closeFailed(s, attemptId, c.failureKey(), network, limit);
            SignInChallenges.failed(s, c.id(), now);
            return null;
        });
    }

    private static void closeSuccess(StorageSession platform, UUID attemptId) {
        if (platform.update("UPDATE app.sign_in_failure SET state = 'success' WHERE id = ? AND state = 'pending'",
                attemptId) != 1) {
            throw new IllegalStateException("second step: attempt row not pending");
        }
    }

    private void record(StorageSession s, SecondFactors.Account account, Request request, String action,
            AuditResult result, TreeMap<String, String> details) {
        AuditRecord record = new AuditRecord(request.requestId(), account.operator() ? ActorKind.OPERATOR
                : ActorKind.USER, account.id(), null, request.networkAddress(), action, result,
                account.operator() ? "operator" : "user", account.id(), null, details);
        if (account.operator()) {
            audit.recordInPlatform(s, record);
        } else {
            audit.recordInOrganization(s, record);
        }
    }

    // ---------------------------------------------------------------- verification "V"

    /** Result of {@link #verify}. */
    public enum Verification { VERIFIED, REFUSED, SESSION_ENDED }

    /** FR-IAM-005: a TOTP code of the signed-in account sets the verification time of the own session. */
    public Verification verify(ConsolePrincipal principal, String code, String requestId, String networkAddress) {
        SecondFactors.Account account = new SecondFactors.Account(principal.organization(), principal.actor());
        Instant now = now();
        if (tooMany(principal.session(), now)) {
            endSession(principal, account, now);
            return Verification.SESSION_ENDED;
        }
        boolean correct = inAccount(account, s -> {
            if (!factors.checkCode(s, account, code, now, false)) {
                return false;
            }
            s.update("UPDATE " + (account.operator() ? "app.operator_session" : "app.user_session")
                    + " SET last_verified_at = ? WHERE id = ? AND ended_at IS NULL", now, principal.session());
            return true;
        });
        if (correct) {
            verifyFailures.remove(principal.session());
            return Verification.VERIFIED;
        }
        TreeMap<String, String> details = new TreeMap<>();
        details.put("reason", "wrong_code");
        details.put("kind", "verification");
        inAccount(account, s -> {
            AuditRecord record = new AuditRecord(requestId, account.operator() ? ActorKind.OPERATOR : ActorKind.USER,
                    principal.actor(), principal.actorName(), networkAddress, "signin.verification_failed",
                    AuditResult.REFUSED, account.operator() ? "operator" : "user", principal.actor(), null, details);
            if (audit.recordFailureWithinLimit(s, record, signIn.settings().recordsPerHour(),
                    signIn.settings().recordsPerDay()).isEmpty()) {
                audit.count(s, CountedKind.OVER_LIMIT, principal.actor());
            }
            return null;
        });
        ArrayDeque<Instant> times = verifyFailures.computeIfAbsent(principal.session(), k -> new ArrayDeque<>());
        synchronized (times) {
            times.addLast(now);
        }
        if (tooMany(principal.session(), now)) {
            endSession(principal, account, now);
            return Verification.SESSION_ENDED;
        }
        return Verification.REFUSED;
    }

    private boolean tooMany(UUID session, Instant now) {
        ArrayDeque<Instant> times = verifyFailures.get(session);
        if (times == null) {
            return false;
        }
        synchronized (times) {
            while (!times.isEmpty() && times.peekFirst().isBefore(now.minus(VERIFY_WINDOW))) {
                times.pollFirst();
            }
            return times.size() >= VERIFY_FAILURES;
        }
    }

    private void endSession(ConsolePrincipal principal, SecondFactors.Account account, Instant now) {
        verifyFailures.remove(principal.session());
        inAccount(account, s -> s.update("UPDATE " + (account.operator() ? "app.operator_session"
                : "app.user_session") + " SET ended_at = greatest(?, started_at), end_reason = ? WHERE id = ?"
                + " AND ended_at IS NULL", now, "verification_failures", principal.session()));
    }

    // ---------------------------------------------------------------- the account's state and recovery codes

    public SecondFactors.State state(ConsolePrincipal principal) {
        SecondFactors.Account account = new SecondFactors.Account(principal.organization(), principal.actor());
        return inAccount(account, Access.READ_ONLY, s -> factors.state(s, account));
    }

    /** New recovery codes for the own account (route marked V); empty when no factor is registered. */
    public Optional<List<String>> newRecoveryCodes(ConsolePrincipal principal, String requestId,
            String networkAddress) {
        SecondFactors.Account account = new SecondFactors.Account(principal.organization(), principal.actor());
        Instant now = now();
        return inAccount(account, s -> {
            if (!factors.confirmed(s, account)) {
                return Optional.<List<String>>empty();
            }
            List<String> codes = gate.run(() -> factors.newRecoveryCodes(s, account, now));
            AuditRecord record = new AuditRecord(requestId, account.operator() ? ActorKind.OPERATOR : ActorKind.USER,
                    principal.actor(), principal.actorName(), networkAddress, "factor.recovery_codes_replaced",
                    AuditResult.SUCCESS, account.operator() ? "operator" : "user", principal.actor(), null,
                    new TreeMap<>());
            if (account.operator()) {
                audit.recordInPlatform(s, record);
            } else {
                audit.recordInOrganization(s, record);
            }
            return Optional.of(codes);
        });
    }

    private <T> T inAccount(SecondFactors.Account account, java.util.function.Function<StorageSession, T> work) {
        return inAccount(account, Access.READ_WRITE, work);
    }

    private <T> T inAccount(SecondFactors.Account account, Access access,
            java.util.function.Function<StorageSession, T> work) {
        return account.operator() ? storage.inPlatform(access, work::apply)
                : storage.inOrganization(account.organization(), access, work::apply);
    }
}
