package uz.classguard.identity.internal.signin;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.TreeMap;
import java.util.UUID;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.platform.api.StorageSession;

/**
 * Complete sign-in by the password step alone: only in the separate insecure-test build (SECURITY_ARCHITECTURE §2.2,
 * D-44, FR-IAM-002/4). It lives in the source set {@code insecureTest}, never in the normal program.
 */
public final class PasswordOnlyCompletion implements SignInCompletion {

    private final AuditLog audit;
    private final Clock clock;

    public PasswordOnlyCompletion(AuditLog audit, Clock clock) {
        this.audit = audit;
        this.clock = clock;
    }

    @Override
    public SignInResult complete(StorageSession s, PasswordAccepted accepted) {
        SessionToken token = SessionToken.random();
        UUID session = UUID.randomUUID();
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        if (accepted.organization() == null) {
            s.update("INSERT INTO app.operator_session (id, operator_id, token_hash, started_at, last_activity_at,"
                    + " network_address, browser) VALUES (?, ?, ?, ?, ?, ?, ?)", session, accepted.user(), token.hash(),
                    now, now, SessionDetails.address(accepted), SessionDetails.browser(accepted));
            TreeMap<String, String> details = new TreeMap<>();
            details.put("session_id", session.toString());
            audit.recordInPlatform(s, new AuditRecord(accepted.attempt().requestId(), ActorKind.OPERATOR,
                    accepted.user(), null, accepted.attempt().networkAddress(), "signin.succeeded",
                    AuditResult.SUCCESS, "operator", accepted.user(), null, details));
            return new SignInResult.SignedIn(null, accepted.user(), session, token,
                    KnownBrowsers.register(s, accepted, now));
        }
        s.update("INSERT INTO app.user_session (organization_id, id, user_id, token_hash, started_at,"
                + " last_activity_at, network_address, browser) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                accepted.organization(), session, accepted.user(), token.hash(), now, now,
                SessionDetails.address(accepted), SessionDetails.browser(accepted));
        TreeMap<String, String> details = new TreeMap<>();
        details.put("session_id", session.toString());
        audit.recordInOrganization(s, new AuditRecord(accepted.attempt().requestId(), ActorKind.USER, accepted.user(),
                null, accepted.attempt().networkAddress(), "signin.succeeded", AuditResult.SUCCESS, "user",
                accepted.user(), null, details));
        return new SignInResult.SignedIn(accepted.organization(), accepted.user(), session, token,
                KnownBrowsers.register(s, accepted, now));
    }
}
