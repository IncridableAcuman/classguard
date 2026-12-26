package uz.classguard.audit.internal;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import uz.classguard.audit.api.SignInHistory;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Storage;

/**
 * {@link SignInHistory} from {@code audit.organization_record}: records about the user (actor or target) whose action
 * belongs to sign-in, sign-out, sessions, known browsers or the second factor. Read in the organization's context, so
 * the row rules hold; nothing is changed.
 */
@Service
class JdbcSignInHistory implements SignInHistory {

    static final List<String> ACTIONS = List.of("signin.succeeded", "signin.failed", "signin.wait_started",
            "signout.completed", "session.ended", "session.others_ended", "user.sessions_ended",
            "access.known_browser_ended", "access.unusual_sign_in", "factor.registered",
            "factor.verification_failed", "factor.recovery_code_used", "factor.reset", "user.password_changed",
            "user.password_reset_completed");

    private final Storage storage;
    private final Clock clock;

    @Autowired
    JdbcSignInHistory(Storage storage) {
        this(storage, Clock.systemUTC());
    }

    JdbcSignInHistory(Storage storage, Clock clock) {
        this.storage = storage;
        this.clock = clock;
    }

    @Override
    public List<Event> of(OrganizationId organization, UUID user, int limit) {
        if (limit < 1 || limit > 200) {
            throw new IllegalArgumentException("limit 1 to 200");
        }
        Instant since = clock.instant().truncatedTo(ChronoUnit.MICROS).minus(DAYS, ChronoUnit.DAYS);
        String placeholders = String.join(", ", ACTIONS.stream().map(a -> "?").toList());
        Object[] values = new Object[ACTIONS.size() + 4];
        values[0] = since;
        values[1] = user;
        values[2] = user;
        for (int i = 0; i < ACTIONS.size(); i++) {
            values[3 + i] = ACTIONS.get(i);
        }
        values[values.length - 1] = limit;
        return storage.inOrganization(organization, Access.READ_ONLY, s -> s.query("SELECT id, stored_at, action,"
                + " result, network_address, details ->> 'reason' AS reason FROM audit.organization_record"
                + " WHERE stored_at >= ? AND ((actor_kind = 'user' AND actor_id = ?)"
                + " OR (target_kind = 'user' AND target_id = ?)) AND action IN (" + placeholders + ")"
                + " ORDER BY stored_at DESC, position DESC LIMIT ?", values).stream()
                .map(r -> new Event(r.getUuid("id"), r.getInstant("stored_at"), r.getString("action"),
                        r.getString("result"), r.getString("network_address"), r.getString("reason")))
                .toList());
    }
}
