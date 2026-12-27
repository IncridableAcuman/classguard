package uz.classguard.identity.internal.session;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.identity.internal.signin.SessionToken;
import uz.classguard.organization.api.OrganizationDirectory;
import uz.classguard.organization.api.OrganizationDirectory.OrganizationSummary;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.AccessScope;
import uz.classguard.platform.api.ConsoleAuthentication;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageException;
import uz.classguard.platform.api.StorageSession;

/**
 * Sessions of users and Platform Operators (FR-IAM-004, SECURITY_ARCHITECTURE §2, ADR-010). The cookie holds a random
 * value. The server finds a user's session by the hash of the value with the early lookup {@code lookup.user_session}
 * and then works only in the context of the session's organization; operator sessions exist only in the platform
 * context. The rules below hold for both kinds.
 * <ul>
 * <li>Time limits (FR-IAM-004/2, /5): 30 minutes without activity and 12 hours in any case. They are computed from the
 * stored times, so they hold in every storage state; marking the row as ended is only tidying and may fail.</li>
 * <li>A session of a disabled account or a suspended organization is ended and refused.</li>
 * <li>Platform Operators have the permissions {@code org.manage}, {@code service.view} and {@code release.manage} of
 * SRS §5 and belong to no organization.</li>
 * <li>Sign-out (FR-IAM-004/1, FR-AUD-004/4): end and audit record in one transaction, success only after both are
 * stored; a storage failure is thrown, so the route answers 503 and confirms nothing (FR-AUD-004/12 level Z). A
 * repeated sign-out of an ended session changes nothing and writes no second record (FR-AUD-004/9).</li>
 * <li>A complete sign-in ends an earlier session of the same browser in its own organization's transaction
 * (FR-IAM-004/4, D-55).</li>
 * </ul>
 * Session values never appear in a log, an audit record or an address (FR-IAM-004, security).
 */
public final class ConsoleSessions implements ConsoleAuthentication {

    /** FR-IAM-004/2. */
    public static final Duration IDLE = Duration.ofMinutes(30);

    /** FR-IAM-004/2. */
    public static final Duration LIMIT = Duration.ofHours(12);

    private record Open(OrganizationId organization, UUID session, UUID user, Instant startedAt,
            Instant lastActivityAt, Instant lastVerifiedAt) {
    }

    private final Storage storage;
    private final AuditLog audit;
    private final OrganizationDirectory organizations;
    private final Clock clock;

    public ConsoleSessions(Storage storage, AuditLog audit, OrganizationDirectory organizations, Clock clock) {
        this.storage = storage;
        this.audit = audit;
        this.organizations = organizations;
        this.clock = clock;
    }

    @Override
    public Optional<ConsolePrincipal> authenticateUser(String value) {
        Optional<Open> found = find(value);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        Open open = found.get();
        Instant now = now();
        Optional<String> expired = expiry(open.startedAt(), open.lastActivityAt(), now);
        if (expired.isPresent()) {
            endQuietly(open, expired.get());
            return Optional.empty();
        }
        return storage.inOrganization(open.organization(), Access.READ_WRITE, s -> {
            Optional<Row> account = s.queryOne("SELECT u.name, u.state, u.password_change_required, "
                    + UserGrants.COLUMNS + UserGrants.JOIN
                    + " WHERE u.id = ?", open.user());
            boolean organizationActive = organizations.current(s).map(OrganizationSummary::active).orElse(false);
            if (account.isEmpty() || !"active".equals(account.get().getString("state")) || !organizationActive) {
                end(s, open.session(), now, "account_inactive");
                return Optional.empty();
            }
            int changed = s.update("UPDATE app.user_session SET last_activity_at = greatest(last_activity_at, ?)"
                    + " WHERE id = ? AND ended_at IS NULL", now, open.session());
            if (changed != 1) {
                return Optional.empty();
            }
            Instant endsAt = earlier(now.plus(IDLE), open.startedAt().plus(LIMIT));
            UserGrants.Grant grant = UserGrants.fromRow(s, open.user(), account.get());
            return Optional.of(new ConsolePrincipal(open.organization(), open.user(),
                    account.get().getString("name"), open.session(), grant.permissions(), endsAt,
                    open.lastVerifiedAt(), UserGrants.reach(s, open.user(), grant),
                    Boolean.TRUE.equals(account.get().getBoolean("password_change_required"))));
        });
    }

    /** SRS §5. */
    static final java.util.Set<String> OPERATOR_PERMISSIONS = Permissions.PLATFORM_OPERATOR;

    private record OpenOperator(UUID session, UUID operator, Instant startedAt, Instant lastActivityAt,
            Instant lastVerifiedAt) {
    }

    @Override
    public Optional<ConsolePrincipal> authenticateOperator(String value) {
        Optional<SessionToken> token = token(value);
        if (token.isEmpty()) {
            return Optional.empty();
        }
        Instant now = now();
        Optional<OpenOperator> found = findOperator(token.get());
        if (found.isEmpty()) {
            return Optional.empty();
        }
        OpenOperator open = found.get();
        Optional<String> expired = expiry(open.startedAt(), open.lastActivityAt(), now);
        if (expired.isPresent()) {
            endOperatorQuietly(open.session(), expired.get());
            return Optional.empty();
        }
        return storage.inPlatform(Access.READ_WRITE, s -> {
            Optional<Row> account = s.queryOne("SELECT name, state, password_change_required"
                    + " FROM app.operator_account WHERE id = ?", open.operator());
            if (account.isEmpty() || !"active".equals(account.get().getString("state"))) {
                endOperator(s, open.session(), now, "account_inactive");
                return Optional.empty();
            }
            int changed = s.update("UPDATE app.operator_session SET last_activity_at = greatest(last_activity_at, ?)"
                    + " WHERE id = ? AND ended_at IS NULL", now, open.session());
            if (changed != 1) {
                return Optional.empty();
            }
            // D-246: an operator made by the setup command first replaces its one-time password.
            return Optional.of(new ConsolePrincipal(null, open.operator(), account.get().getString("name"),
                    open.session(), OPERATOR_PERMISSIONS, earlier(now.plus(IDLE), open.startedAt().plus(LIMIT)),
                    open.lastVerifiedAt(), AccessScope.ORGANIZATION,
                    Boolean.TRUE.equals(account.get().getBoolean("password_change_required"))));
        });
    }

    @Override
    public void endOperator(String value, String reason) {
        try {
            token(value).flatMap(this::findOperator).ifPresent(open -> endOperatorQuietly(open.session(), reason));
        } catch (StorageException e) {
            // The session still ends at its time limit; the cookie is removed by the caller.
        }
    }

    /**
     * Ends the earlier operator session of this browser after a complete sign-in (FR-IAM-004/4, D-55).
     *
     * @throws StorageException when the earlier session exists but cannot be ended
     */
    public void endEarlierOperator(String value) {
        token(value).flatMap(this::findOperator).ifPresent(open -> storage.inPlatform(Access.READ_WRITE,
                s -> endOperator(s, open.session(), now(), "new_sign_in")));
    }

    private Optional<OpenOperator> findOperator(SessionToken token) {
        return storage.inPlatform(Access.READ_ONLY, s -> s.queryOne("SELECT id, operator_id, started_at,"
                + " last_activity_at, last_verified_at FROM app.operator_session WHERE token_hash = ?"
                + " AND ended_at IS NULL", token.hash())).map(r -> new OpenOperator(r.getUuid("id"),
                        r.getUuid("operator_id"), r.getInstant("started_at"), r.getInstant("last_activity_at"),
                        r.getInstant("last_verified_at")));
    }

    private void endOperatorQuietly(UUID session, String reason) {
        try {
            storage.inPlatform(Access.READ_WRITE, s -> endOperator(s, session, now(), reason));
        } catch (StorageException e) {
            // FR-IAM-004/5: the time limits need no storage; the session stays refused.
        }
    }

    private static int endOperator(StorageSession s, UUID session, Instant now, String reason) {
        return s.update("UPDATE app.operator_session SET ended_at = greatest(?, started_at), end_reason = ?"
                + " WHERE id = ? AND ended_at IS NULL", now, reason, session);
    }

    private static Optional<SessionToken> token(String value) {
        try {
            return Optional.of(SessionToken.of(value));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    @Override
    public void endUser(String value, String reason) {
        try {
            find(value).ifPresent(open -> endQuietly(open, reason));
        } catch (StorageException e) {
            // The session still ends at its time limit; the cookie is removed by the caller.
        }
    }

    /**
     * Ends the earlier session of this browser after a complete sign-in (FR-IAM-004/4).
     *
     * @throws StorageException when the earlier session exists but cannot be ended
     */
    public void endEarlier(String value) {
        find(value).ifPresent(open -> storage.inOrganization(open.organization(), Access.READ_WRITE,
                s -> end(s, open.session(), now(), "new_sign_in")));
    }

    /**
     * Sign-out of the signed-in user (FR-IAM-004/1): end and audit record in one transaction.
     *
     * @throws StorageException when either cannot be stored; then nothing is changed
     */
    public void signOut(ConsolePrincipal principal, String requestId, String networkAddress) {
        TreeMap<String, String> details = new TreeMap<>();
        details.put("session_id", principal.session().toString());
        if (principal.organization() == null) {
            storage.inPlatform(Access.READ_WRITE, s -> {
                if (endOperator(s, principal.session(), now(), "sign_out") == 1) {
                    audit.recordInPlatform(s, new AuditRecord(requestId, ActorKind.OPERATOR, principal.actor(), null,
                            networkAddress, "signout.completed", AuditResult.SUCCESS, "operator", principal.actor(),
                            null, details));
                }
                return null;
            });
            return;
        }
        storage.inOrganization(principal.organization(), Access.READ_WRITE, s -> {
            if (end(s, principal.session(), now(), "sign_out") == 1) {
                audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, principal.actor(), null,
                        networkAddress, "signout.completed", AuditResult.SUCCESS, "user", principal.actor(), null,
                        details));
            }
            return null;
        });
    }

    /** What {@code GET /api/v1/me} shows of the signed-in user; {@code organization} is empty for an operator. */
    public record Me(UUID user, String name, String email, String role, OrganizationSummary organization) {
    }

    /** The signed-in user and the organization, read in the organization's context; an operator in the platform's. */
    public Optional<Me> describe(ConsolePrincipal principal) {
        if (principal.organization() == null) {
            return storage.inPlatform(Access.READ_ONLY, s -> s.queryOne(
                    "SELECT name, email FROM app.operator_account WHERE id = ?", principal.actor())
                    .map(r -> new Me(principal.actor(), r.getString("name"), r.getString("email"),
                            "platform_operator", null)));
        }
        return storage.inOrganization(principal.organization(), Access.READ_ONLY, s -> {
            Optional<OrganizationSummary> organization = organizations.current(s);
            return s.queryOne("SELECT name, email, role FROM app.user_account WHERE id = ?", principal.actor())
                    .flatMap(r -> organization.map(o -> new Me(principal.actor(), r.getString("name"),
                            r.getString("email"), Permissions.apiRole(r.getString("role")), o)));
        });
    }

    private Optional<Open> find(String value) {
        SessionToken token;
        try {
            token = SessionToken.of(value);
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
        return storage.inPlatform(Access.READ_ONLY, s -> s.queryOne("SELECT * FROM lookup.user_session(?)",
                token.hash())).map(r -> new Open(new OrganizationId(r.getUuid("organization_id")),
                        r.getUuid("session_id"), r.getUuid("user_id"), r.getInstant("started_at"),
                        r.getInstant("last_activity_at"), r.getInstant("last_verified_at")));
    }

    private static Optional<String> expiry(Instant startedAt, Instant lastActivityAt, Instant now) {
        if (!now.isBefore(startedAt.plus(LIMIT))) {
            return Optional.of("time_limit");
        }
        if (!now.isBefore(lastActivityAt.plus(IDLE))) {
            return Optional.of("inactive");
        }
        return Optional.empty();
    }

    private void endQuietly(Open open, String reason) {
        try {
            storage.inOrganization(open.organization(), Access.READ_WRITE,
                    s -> end(s, open.session(), now(), reason));
        } catch (StorageException e) {
            // FR-IAM-004/5: the time limits need no storage; the session stays refused.
        }
    }

    private static int end(StorageSession s, UUID session, Instant now, String reason) {
        return s.update("UPDATE app.user_session SET ended_at = greatest(?, started_at), end_reason = ?"
                + " WHERE id = ? AND ended_at IS NULL", now, reason, session);
    }

    private static Instant earlier(Instant a, Instant b) {
        return a.isBefore(b) ? a : b;
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
