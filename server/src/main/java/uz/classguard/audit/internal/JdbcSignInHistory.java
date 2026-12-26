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

    /**
     * Action families of access; matched as prefixes, so that this reader holds no action text that only the
     * sign-in itself may write (NoSecondFactorBypassTest).
     */
    static final List<String> FAMILIES = List.of("signin.%", "signout.%", "session.%", "access.%", "factor.%");
    static final List<String> ACTIONS = List.of("user.sessions_ended", "user.password_changed",
            "user.password_reset_completed", "user.factor_reset");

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
        java.util.List<Object> values = new java.util.ArrayList<>(List.of(since, user, user));
        values.addAll(FAMILIES);
        values.addAll(ACTIONS);
        values.add(limit);
        String like = String.join(" OR ", FAMILIES.stream().map(f -> "action LIKE ?").toList());
        String in = String.join(", ", ACTIONS.stream().map(f -> "?").toList());
        return storage.inOrganization(organization, Access.READ_ONLY, s -> s.query("SELECT id, stored_at, action,"
                + " result, network_address, details ->> 'reason' AS reason FROM audit.organization_record"
                + " WHERE stored_at >= ? AND ((actor_kind = 'user' AND actor_id = ?)"
                + " OR (target_kind = 'user' AND target_id = ?)) AND (" + like + " OR action IN (" + in + "))"
                + " ORDER BY stored_at DESC, position DESC LIMIT ?", values.toArray()).stream()
                .map(r -> new Event(r.getUuid("id"), r.getInstant("stored_at"), r.getString("action"),
                        r.getString("result"), r.getString("network_address"), r.getString("reason")))
                .toList());
    }
}
