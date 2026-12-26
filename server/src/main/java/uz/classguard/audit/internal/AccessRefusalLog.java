package uz.classguard.audit.internal;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.TreeMap;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.AccessRefusals;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.Storage;

/**
 * {@code access.refused} (SRS §7.4 Access "permission refusal", FR-AUD-001/2; device map 13.7): a signed-in user asked
 * for a route without the permission or the scope. One record per user, route and reason in each UTC clock hour, so
 * a page that keeps asking cannot fill the log; the record names the route and the reason, never request content.
 * It runs in its own transaction after the decision; the chain of the organization is locked for the second check,
 * so parallel refusals create one record.
 */
@Component
public class AccessRefusalLog implements AccessRefusals {

    public static final String ACTION = "access.refused";

    private final Storage storage;
    private final AuditLog audit;
    private final Clock clock;

    @Autowired
    AccessRefusalLog(Storage storage, AuditLog audit) {
        this(storage, audit, Clock.systemUTC());
    }

    AccessRefusalLog(Storage storage, AuditLog audit, Clock clock) {
        this.storage = storage;
        this.audit = audit;
        this.clock = clock;
    }

    @Override
    public void refused(ConsolePrincipal user, String route, String reason, String networkAddress, String requestId) {
        Instant hour = clock.instant().truncatedTo(ChronoUnit.HOURS);
        String shortRoute = route.length() > 200 ? route.substring(0, 200) : route;
        storage.inOrganization(user.organization(), Access.READ_WRITE, s -> {
            if (recorded(s, user, shortRoute, reason, hour)) {
                return null;
            }
            s.queryOne("SELECT last_position FROM app.organization_chain WHERE organization_id = ? FOR UPDATE",
                    user.organization());
            if (recorded(s, user, shortRoute, reason, hour)) {
                return null;
            }
            TreeMap<String, String> details = new TreeMap<>();
            details.put("route", shortRoute);
            details.put("reason", reason);
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, user.actor(), user.actorName(),
                    networkAddress, ACTION, AuditResult.REFUSED, null, null, null, details));
            return null;
        });
    }

    private static boolean recorded(uz.classguard.platform.api.StorageSession s, ConsolePrincipal user, String route,
            String reason, Instant hour) {
        return !s.query("SELECT position FROM audit.organization_record WHERE stored_at >= ? AND stored_at < ?"
                + " AND action = ? AND actor_kind = 'user' AND actor_id = ? AND details ->> 'route' = ?"
                + " AND details ->> 'reason' = ? LIMIT 1", hour, hour.plus(1, ChronoUnit.HOURS), ACTION, user.actor(),
                route, reason).isEmpty();
    }
}
