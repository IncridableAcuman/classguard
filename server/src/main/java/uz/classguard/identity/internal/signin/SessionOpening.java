package uz.classguard.identity.internal.signin;

import java.time.Instant;
import java.util.TreeMap;
import java.util.UUID;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.platform.api.StorageSession;

/**
 * Opens the session of a complete sign-in (FR-IAM-001/4, FR-IAM-004): session row with address and browser (D-184),
 * the record of success and a new known browser (FR-IAM-003/3), in the caller's transaction (organization context, or
 * platform for an operator). In the normal program only {@link SecondFactorStep} calls it, after a correct second
 * factor (FR-IAM-002/4, NoSecondFactorBypassTest); the insecure-test build calls it without one.
 */
public final class SessionOpening {

    private SessionOpening() {
    }

    /**
     * @param verified the second factor was a TOTP code, so the session starts with a verification "V"
     *        (FR-IAM-005); a recovery code never gives one (D-181 Q5)
     */
    public static SignInResult.SignedIn open(StorageSession s, AuditLog audit, SignInCompletion.PasswordAccepted
            accepted, Instant now, boolean verified) {
        Instant verifiedAt = verified ? now : null;
        SessionToken token = SessionToken.random();
        UUID session = UUID.randomUUID();
        TreeMap<String, String> details = new TreeMap<>();
        details.put("session_id", session.toString());
        if (accepted.organization() == null) {
            s.update("INSERT INTO app.operator_session (id, operator_id, token_hash, started_at, last_activity_at,"
                    + " last_verified_at, network_address, browser) VALUES (?, ?, ?, ?, ?, ?, ?, ?)", session,
                    accepted.user(), token.hash(), now, now, verifiedAt, SessionDetails.address(accepted),
                    SessionDetails.browser(accepted));
            audit.recordInPlatform(s, new AuditRecord(accepted.attempt().requestId(), ActorKind.OPERATOR,
                    accepted.user(), null, accepted.attempt().networkAddress(), "signin.succeeded",
                    AuditResult.SUCCESS, "operator", accepted.user(), null, details));
            return new SignInResult.SignedIn(null, accepted.user(), session, token,
                    KnownBrowsers.register(s, accepted, now));
        }
        s.update("INSERT INTO app.user_session (organization_id, id, user_id, token_hash, started_at,"
                + " last_activity_at, last_verified_at, network_address, browser) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                accepted.organization(), session, accepted.user(), token.hash(), now, now, verifiedAt,
                SessionDetails.address(accepted), SessionDetails.browser(accepted));
        audit.recordInOrganization(s, new AuditRecord(accepted.attempt().requestId(), ActorKind.USER,
                accepted.user(), null, accepted.attempt().networkAddress(), "signin.succeeded", AuditResult.SUCCESS,
                "user", accepted.user(), null, details));
        UnusualSignIn.check(s, audit, accepted, SessionDetails.browser(accepted), now);
        return new SignInResult.SignedIn(accepted.organization(), accepted.user(), session, token,
                KnownBrowsers.register(s, accepted, now));
    }
}
