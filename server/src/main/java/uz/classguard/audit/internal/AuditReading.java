package uz.classguard.audit.internal;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;

/**
 * FR-AUD-003: reading the audit log of the own organization.
 * <ul>
 * <li>Only the organization of the session is read (forced row rules; FR-ORG-004). Records of the Platform Operator that
 * concern the organization are in its own log (creation, suspension, reactivation), so owners see them (criterion
 * 3, as far as such actions exist).</li>
 * <li>Filters: time range, actor, action, target; newest first by chain position, which is stable and has no gap.
 * Records are only read; nothing here changes or removes one (FR-AUD-002).</li>
 * <li>Criterion 4: reading is recorded at most once per user and UTC clock hour, <b>before</b> the content is shown:
 * the record and the read are one transaction, and the answer is sent only after its commit. A first check without a
 * lock finds an existing record of this hour; otherwise the organization's chain is locked and the check repeated,
 * so parallel first reads create exactly one record. If the record cannot be stored, the transaction fails (503) and
 * no content is shown.</li>
 * </ul>
 */
@Service
public class AuditReading {

    public static final String READ_ACTION = "audit.read";
    static final int DEFAULT_PAGE = 50;
    static final int MAX_PAGE = 200;
    private static final Pattern ACTION = Pattern.compile("[a-z]+(\\.[a-z_]+)+");

    /** The filters of SRS §6.3; every value may be {@code null}. {@code before} is the cursor (a chain position). */
    public record Filter(Instant from, Instant to, UUID actor, String action, UUID target, Long before,
            Integer limit) {
    }

    /** One record as the API shows it (SRS §6.3), without the details. */
    public record Entry(UUID id, long position, Instant time, String actorKind, UUID actorId, String actorName,
            String action, String targetKind, UUID targetId, String targetName, String result, String address,
            String chainValue) {
    }

    public record Page(List<Entry> items, Long nextCursor) {
    }

    /** A value of a filter has the wrong form (422 with the field). */
    public static final class InvalidFilter extends IllegalArgumentException {
        private static final long serialVersionUID = 1L;
        private final String field;

        public InvalidFilter(String field) {
            super("invalid filter: " + field);
            this.field = field;
        }

        public String field() {
            return field;
        }
    }

    private final Storage storage;
    private final AuditLog audit;
    private final Clock clock;

    @Autowired
    AuditReading(Storage storage, AuditLog audit) {
        this(storage, audit, Clock.systemUTC());
    }

    AuditReading(Storage storage, AuditLog audit, Clock clock) {
        this.storage = storage;
        this.audit = audit;
        this.clock = clock;
    }

    /**
     * @param reader the signed-in user with {@code audit.read}
     * @throws InvalidFilter for a wrong filter value
     */
    public Page read(ConsolePrincipal reader, Filter filter, String requestId, String networkAddress) {
        if (reader == null || reader.organization() == null || !reader.permissions().contains("audit.read")) {
            throw new IllegalStateException("audit reading: not a user with audit.read");
        }
        check(filter);
        int size = filter.limit() == null ? DEFAULT_PAGE : filter.limit();
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        Instant hourStart = now.truncatedTo(ChronoUnit.HOURS);
        Instant hourEnd = hourStart.plus(1, ChronoUnit.HOURS);
        OrganizationId organization = reader.organization();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            recordOncePerHour(s, reader, organization, hourStart, hourEnd, requestId, networkAddress);
            List<Row> rows = s.query(query(filter), parameters(filter, size + 1));
            List<Entry> items = new ArrayList<>();
            for (Row r : rows.subList(0, Math.min(size, rows.size()))) {
                items.add(entry(r));
            }
            Long next = rows.size() > size ? items.get(items.size() - 1).position() : null;
            return new Page(List.copyOf(items), next);
        });
    }

    private void recordOncePerHour(StorageSession s, ConsolePrincipal reader, OrganizationId organization,
            Instant hourStart, Instant hourEnd, String requestId, String networkAddress) {
        if (readThisHour(s, reader.actor(), hourStart, hourEnd)) {
            return;
        }
        s.queryOne("SELECT last_position FROM app.organization_chain WHERE organization_id = ? FOR UPDATE",
                organization);
        if (readThisHour(s, reader.actor(), hourStart, hourEnd)) {
            return;
        }
        TreeMap<String, String> details = new TreeMap<>();
        details.put("hour_start", hourStart.toString());
        details.put("hour_end", hourEnd.toString());
        details.put("kind", "list");
        audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, reader.actor(), reader.actorName(),
                networkAddress, READ_ACTION, AuditResult.SUCCESS, "audit_log", organization.value(), null, details));
    }

    private static boolean readThisHour(StorageSession s, UUID user, Instant hourStart, Instant hourEnd) {
        return !s.query("SELECT position FROM audit.organization_record WHERE stored_at >= ? AND stored_at < ?"
                + " AND action = ? AND actor_kind = 'user' AND actor_id = ? LIMIT 1", hourStart, hourEnd,
                READ_ACTION, user).isEmpty();
    }

    /** Fixed text with placeholders only; values never enter the SQL text. */
    static String query(Filter f) {
        StringBuilder sql = new StringBuilder("SELECT id, position, stored_at, actor_kind, actor_id, actor_name,"
                + " action, target_kind, target_id, target_name, result, network_address, chain_value"
                + " FROM audit.organization_record WHERE true");
        if (f.from() != null) {
            sql.append(" AND stored_at >= ?");
        }
        if (f.to() != null) {
            sql.append(" AND stored_at < ?");
        }
        if (f.actor() != null) {
            sql.append(" AND actor_id = ?");
        }
        if (f.action() != null) {
            sql.append(" AND action = ?");
        }
        if (f.target() != null) {
            sql.append(" AND target_id = ?");
        }
        if (f.before() != null) {
            sql.append(" AND position < ?");
        }
        return sql.append(" ORDER BY position DESC LIMIT ?").toString();
    }

    static Object[] parameters(Filter f, int limit) {
        List<Object> values = new ArrayList<>();
        if (f.from() != null) {
            values.add(f.from());
        }
        if (f.to() != null) {
            values.add(f.to());
        }
        if (f.actor() != null) {
            values.add(f.actor());
        }
        if (f.action() != null) {
            values.add(f.action());
        }
        if (f.target() != null) {
            values.add(f.target());
        }
        if (f.before() != null) {
            values.add(f.before());
        }
        values.add(limit);
        return values.toArray();
    }

    static void check(Filter f) {
        if (f.from() != null && f.to() != null && !f.from().isBefore(f.to())) {
            throw new InvalidFilter("to");
        }
        if (f.action() != null && (f.action().length() > 64 || !ACTION.matcher(f.action()).matches())) {
            throw new InvalidFilter("action");
        }
        if (f.before() != null && f.before() < 1) {
            throw new InvalidFilter("cursor");
        }
        if (f.limit() != null && (f.limit() < 1 || f.limit() > MAX_PAGE)) {
            throw new InvalidFilter("limit");
        }
    }

    private static Entry entry(Row r) {
        return new Entry(r.getUuid("id"), r.getLong("position"), r.getInstant("stored_at"), r.getString("actor_kind"),
                r.getUuid("actor_id"), r.getString("actor_name"), r.getString("action"), r.getString("target_kind"),
                r.getUuid("target_id"), r.getString("target_name"), r.getString("result"),
                r.getString("network_address"), r.getString("chain_value"));
    }
}
