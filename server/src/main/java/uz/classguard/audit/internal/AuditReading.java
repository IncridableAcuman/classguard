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

    /** Device map 13.9: more records match than one export may hold (422 {@code export_too_large}). */
    public static final class ExportTooLarge extends RuntimeException {
        private static final long serialVersionUID = 1L;
        private final long matching;

        public ExportTooLarge(long matching) {
            super("export too large: " + matching);
            this.matching = matching;
        }

        public long matching() {
            return matching;
        }
    }

    /** Device map 13.7: security events of the last days: count per action and the newest records. */
    public record SecuritySummary(int days, Instant since, java.util.Map<String, Long> counts, List<Entry> recent) {
    }

    public static final String EXPORT_ACTION = "audit.exported";
    /** Most records of one export. */
    public static final int MAX_EXPORT = 100_000;
    static final int RECENT_SECURITY = 25;
    /**
     * The actions that count as security events (SRS §7.4 Access, and the device and user events an attacker would
     * cause or an administrator uses after one), in the order the console shows them.
     */
    public static final List<String> SECURITY_ACTIONS = List.of("signin.failed", "signin.factor_failed",
            "signin.wait_started", "signin.verification_failed", "access.unusual_sign_in", "access.known_browser_ended",
            "access.refused", "enrollment.refused", "device.suspected_copy", "device.revoked", "user.factor_reset",
            "user.password_reset", "user.password_reset_started", "user.password_reset_completed", "user.sessions_ended", "user.disabled");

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

    /**
     * Device map 13.9: every record matching the filter (cursor and page size are not used), newest first, at most
     * {@link #MAX_EXPORT}. Needs {@code audit.read} and {@code data.export}. The export is recorded
     * ({@code audit.exported} with the filter and the number of records, SRS §7.4 Administration "export") in the same
     * transaction, before any content is returned.
     *
     * @throws ExportTooLarge when more records match
     */
    public List<Entry> export(ConsolePrincipal reader, Filter filter, String requestId, String networkAddress) {
        if (reader == null || reader.organization() == null || !reader.permissions().contains("audit.read")
                || !reader.permissions().contains("data.export")) {
            throw new IllegalStateException("audit export: needs audit.read and data.export");
        }
        Filter f = new Filter(filter.from(), filter.to(), filter.actor(), filter.action(), filter.target(), null, null);
        check(f);
        OrganizationId organization = reader.organization();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            List<Row> rows = s.query(query(f), parameters(f, MAX_EXPORT + 1));
            if (rows.size() > MAX_EXPORT) {
                long matching = s.queryOne(query(f).replaceFirst("SELECT .* FROM", "SELECT count(*) AS n FROM")
                        .replace(" ORDER BY position DESC LIMIT ?", ""), java.util.Arrays.copyOf(
                        parameters(f, 0), parameters(f, 0).length - 1)).map(x -> x.getLong("n")).orElse(0L);
                throw new ExportTooLarge(matching);
            }
            TreeMap<String, String> details = new TreeMap<>();
            details.put("records", Integer.toString(rows.size()));
            if (f.from() != null) {
                details.put("from", f.from().toString());
            }
            if (f.to() != null) {
                details.put("to", f.to().toString());
            }
            if (f.actor() != null) {
                details.put("actor", f.actor().toString());
            }
            if (f.action() != null) {
                details.put("action", f.action());
            }
            if (f.target() != null) {
                details.put("target", f.target().toString());
            }
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, reader.actor(),
                    reader.actorName(), networkAddress, EXPORT_ACTION, AuditResult.SUCCESS, "audit_log",
                    organization.value(), null, details));
            return rows.stream().map(AuditReading::entry).toList();
        });
    }

    /**
     * Device map 13.7: the security events of the last {@code days} (1 to 90): how many of each action of
     * {@link #SECURITY_ACTIONS}, and the newest {@value #RECENT_SECURITY}. Reading it is an audit read (criterion 4).
     */
    public SecuritySummary security(ConsolePrincipal reader, int days, String requestId, String networkAddress) {
        if (reader == null || reader.organization() == null || !reader.permissions().contains("audit.read")) {
            throw new IllegalStateException("security events: not a user with audit.read");
        }
        if (days < 1 || days > 90) {
            throw new InvalidFilter("days");
        }
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        Instant hourStart = now.truncatedTo(ChronoUnit.HOURS);
        Instant since = now.minus(days, ChronoUnit.DAYS);
        OrganizationId organization = reader.organization();
        String in = String.join(", ", java.util.Collections.nCopies(SECURITY_ACTIONS.size(), "?"));
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            recordOncePerHour(s, reader, organization, hourStart, hourStart.plus(1, ChronoUnit.HOURS), requestId,
                    networkAddress);
            List<Object> parameters = new ArrayList<>();
            parameters.add(since);
            parameters.addAll(SECURITY_ACTIONS);
            java.util.Map<String, Long> counts = new java.util.LinkedHashMap<>();
            SECURITY_ACTIONS.forEach(a -> counts.put(a, 0L));
            for (Row r : s.query("SELECT action, count(*) AS n FROM audit.organization_record WHERE stored_at >= ?"
                    + " AND action IN (" + in + ") GROUP BY action", parameters.toArray())) {
                counts.put(r.getString("action"), r.getLong("n"));
            }
            parameters.add(RECENT_SECURITY);
            List<Entry> recent = s.query("SELECT id, position, stored_at, actor_kind, actor_id, actor_name, action,"
                    + " target_kind, target_id, target_name, result, network_address, chain_value"
                    + " FROM audit.organization_record WHERE stored_at >= ? AND action IN (" + in + ")"
                    + " ORDER BY position DESC LIMIT ?", parameters.toArray()).stream().map(AuditReading::entry)
                    .toList();
            return new SecuritySummary(days, since, java.util.Collections.unmodifiableMap(counts), recent);
        });
    }

    /** Records the reading of the log by a report (map section 15) like a list: once per user and hour. */
    void recordRead(StorageSession s, ConsolePrincipal reader) {
        Instant hourStart = clock.instant().truncatedTo(ChronoUnit.HOURS);
        recordOncePerHour(s, reader, reader.organization(), hourStart, hourStart.plus(1, ChronoUnit.HOURS), null,
                null);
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
