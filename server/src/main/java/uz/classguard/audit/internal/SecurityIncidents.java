package uz.classguard.audit.internal;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;

/**
 * Device map 13.15, minimal security incident management (change file 0047).
 * <ul>
 * <li>An incident of the own organization has a title, an optional description, a severity ({@code low},
 * {@code medium}, {@code high}) and a state ({@code open}, {@code investigating}, {@code closed}); a closed incident
 * may be opened again. It may be opened from a security event (an audit record of the organization): that record's
 * action and time are copied, so the incident keeps them after the record is removed by retention (13.10).</li>
 * <li>Notes are only added; nothing is changed or removed afterwards.</li>
 * <li>Everything needs {@code audit.read} (the people who see the security events handle them). Every change is one
 * audit record ({@code incident.opened}, {@code incident.changed}, {@code incident.note_added}) in the same
 * transaction, and a change checks the revision that was read.</li>
 * </ul>
 */
@Service
public class SecurityIncidents {

    public static final List<String> STATES = List.of("open", "investigating", "closed");
    public static final List<String> SEVERITIES = List.of("low", "medium", "high");
    /** Most incidents one list answer holds (newest first). */
    public static final int MAX_LIST = 200;
    static final String PERMISSION = "audit.read";

    public record Incident(UUID id, String title, String description, String severity, String state,
            UUID sourceEventId, String sourceAction, Instant sourceTime, Instant openedAt, String openedByName,
            Instant changedAt, String changedByName, Instant closedAt, long revision) {
    }

    public record Note(UUID id, Instant writtenAt, String authorName, String text) {
    }

    /** The list: the newest incidents and the number of incidents that are not closed. */
    public record Listing(List<Incident> items, long unresolved) {
    }

    public record Detail(Incident incident, List<Note> notes) {
    }

    public sealed interface Result {
        record Done(Detail detail) implements Result {
        }

        /** 404. */
        record NotFound() implements Result {
        }

        /** 409 {@code revision_conflict}: changed by someone else since it was read. */
        record Stale(long revision) implements Result {
        }

        /** 422 {@code invalid_value} with the field. */
        record Invalid(String field) implements Result {
        }
    }

    private final Storage storage;
    private final AuditLog audit;
    private final AuditStorageState storageState;
    private final Clock clock;

    @Autowired
    SecurityIncidents(Storage storage, AuditLog audit, AuditStorageState storageState) {
        this(storage, audit, storageState, Clock.systemUTC());
    }

    SecurityIncidents(Storage storage, AuditLog audit, AuditStorageState storageState, Clock clock) {
        this.storage = Objects.requireNonNull(storage, "storage");
        this.audit = Objects.requireNonNull(audit, "audit");
        this.storageState = Objects.requireNonNull(storageState, "storageState");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * The newest incidents, at most {@value #MAX_LIST}.
     *
     * @param state one of {@link #STATES}, {@code "unresolved"} (open and investigating), or null for all
     */
    public Optional<Listing> list(ConsolePrincipal reader, String state) {
        OrganizationId organization = organization(reader);
        if (state != null && !STATES.contains(state) && !"unresolved".equals(state)) {
            return Optional.empty();
        }
        return Optional.of(storage.inOrganization(organization, Access.READ_ONLY, s -> {
            String where = state == null ? "" : "unresolved".equals(state) ? " WHERE state <> 'closed'"
                    : " WHERE state = ?";
            Object[] parameters = state == null || "unresolved".equals(state) ? new Object[0] : new Object[] {state};
            List<Incident> items = s.query("SELECT * FROM app.security_incident" + where
                    + " ORDER BY opened_at DESC, id DESC LIMIT " + MAX_LIST, parameters)
                    .stream().map(SecurityIncidents::incident).toList();
            long unresolved = s.queryOne("SELECT count(*) AS n FROM app.security_incident WHERE state <> 'closed'")
                    .map(r -> r.getLong("n")).orElse(0L);
            return new Listing(items, unresolved);
        }));
    }

    public Optional<Detail> get(ConsolePrincipal reader, UUID id) {
        OrganizationId organization = organization(reader);
        return storage.inOrganization(organization, Access.READ_ONLY, s -> detail(s, id));
    }

    /**
     * Opens an incident; {@code sourceEventId}, when given, must be an audit record of the organization.
     */
    public Result open(ConsolePrincipal actor, String title, String description, String severity,
            UUID sourceEventId, String requestId, String address) {
        OrganizationId organization = organization(actor);
        String t = text(title, 200);
        if (t == null || t.isEmpty()) {
            return new Result.Invalid("title");
        }
        String d = text(description, 4000);
        if (d == null) {
            return new Result.Invalid("description");
        }
        String sev = severity == null ? "medium" : severity;
        if (!SEVERITIES.contains(sev)) {
            return new Result.Invalid("severity");
        }
        storageState.refuseOrdinaryChange();
        Instant now = now();
        UUID id = UUID.randomUUID();
        String by = name(actor);
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            String sourceAction = null;
            Instant sourceTime = null;
            if (sourceEventId != null) {
                Optional<Row> source = s.queryOne(
                        "SELECT action, stored_at FROM audit.organization_record WHERE id = ?", sourceEventId);
                if (source.isEmpty()) {
                    return new Result.Invalid("sourceEventId");
                }
                sourceAction = source.get().getString("action");
                sourceTime = source.get().getInstant("stored_at");
            }
            s.update("INSERT INTO app.security_incident (organization_id, id, title, description, severity, state,"
                    + " source_event_id, source_action, source_time, opened_at, opened_by, opened_by_name, changed_at,"
                    + " changed_by_name, revision) VALUES (?, ?, ?, ?, ?, 'open', ?, ?, ?, ?, ?, ?, ?, ?, 1)",
                    organization, id, t, d.isEmpty() ? null : d, sev, sourceEventId, sourceAction, sourceTime, now,
                    actor.actor(), by, now, by);
            TreeMap<String, String> details = new TreeMap<>();
            details.put("severity", sev);
            if (sourceEventId != null) {
                details.put("source_event", sourceEventId.toString());
                details.put("source_action", sourceAction);
            }
            record(s, actor, requestId, address, "incident.opened", id, t, details);
            return new Result.Done(detail(s, id).orElseThrow());
        });
    }

    /** Changes the state and/or the severity (null keeps it); no change answers the incident as it is. */
    public Result change(ConsolePrincipal actor, UUID id, String state, String severity, long revision,
            String requestId, String address) {
        OrganizationId organization = organization(actor);
        if (state != null && !STATES.contains(state)) {
            return new Result.Invalid("state");
        }
        if (severity != null && !SEVERITIES.contains(severity)) {
            return new Result.Invalid("severity");
        }
        storageState.refuseOrdinaryChange();
        Instant now = now();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Optional<Row> row = s.queryOne("SELECT * FROM app.security_incident WHERE id = ? FOR UPDATE", id);
            if (row.isEmpty()) {
                return new Result.NotFound();
            }
            Incident before = incident(row.get());
            if (before.revision() != revision) {
                return new Result.Stale(before.revision());
            }
            String newState = state == null ? before.state() : state;
            String newSeverity = severity == null ? before.severity() : severity;
            if (newState.equals(before.state()) && newSeverity.equals(before.severity())) {
                return new Result.Done(detail(s, id).orElseThrow());
            }
            Instant closedAt = "closed".equals(newState)
                    ? ("closed".equals(before.state()) ? before.closedAt() : now) : null;
            s.update("UPDATE app.security_incident SET state = ?, severity = ?, closed_at = ?, changed_at = ?,"
                    + " changed_by_name = ?, revision = revision + 1 WHERE id = ?", newState, newSeverity, closedAt,
                    now, name(actor), id);
            TreeMap<String, String> details = new TreeMap<>();
            if (!newState.equals(before.state())) {
                details.put("state_from", before.state());
                details.put("state_to", newState);
            }
            if (!newSeverity.equals(before.severity())) {
                details.put("severity_from", before.severity());
                details.put("severity_to", newSeverity);
            }
            record(s, actor, requestId, address, "incident.changed", id, before.title(), details);
            return new Result.Done(detail(s, id).orElseThrow());
        });
    }

    /** Adds a note; notes of a closed incident are allowed (what was found later). */
    public Result addNote(ConsolePrincipal actor, UUID id, String text, String requestId, String address) {
        OrganizationId organization = organization(actor);
        String t = text(text, 4000);
        if (t == null || t.isEmpty()) {
            return new Result.Invalid("text");
        }
        storageState.refuseOrdinaryChange();
        Instant now = now();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Optional<Row> row = s.queryOne("SELECT title FROM app.security_incident WHERE id = ? FOR UPDATE", id);
            if (row.isEmpty()) {
                return new Result.NotFound();
            }
            UUID note = UUID.randomUUID();
            s.update("INSERT INTO app.security_incident_note (organization_id, id, incident_id, written_at, author_id,"
                    + " author_name, text) VALUES (?, ?, ?, ?, ?, ?, ?)", organization, note, id, now, actor.actor(),
                    name(actor), t);
            TreeMap<String, String> details = new TreeMap<>();
            details.put("note", note.toString());
            record(s, actor, requestId, address, "incident.note_added", id, row.get().getString("title"), details);
            return new Result.Done(detail(s, id).orElseThrow());
        });
    }

    private Optional<Detail> detail(StorageSession s, UUID id) {
        return s.queryOne("SELECT * FROM app.security_incident WHERE id = ?", id).map(r -> new Detail(incident(r),
                s.query("SELECT id, written_at, author_name, text FROM app.security_incident_note"
                        + " WHERE incident_id = ? ORDER BY written_at, id", id).stream()
                        .map(n -> new Note(n.getUuid("id"), n.getInstant("written_at"), n.getString("author_name"),
                                n.getString("text")))
                        .toList()));
    }

    private void record(StorageSession s, ConsolePrincipal actor, String requestId, String address, String action,
            UUID id, String title, TreeMap<String, String> details) {
        audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, actor.actor(), actor.actorName(),
                address, action, AuditResult.SUCCESS, "security_incident", id, title, details));
    }

    private static Incident incident(Row r) {
        return new Incident(r.getUuid("id"), r.getString("title"), r.getString("description"),
                r.getString("severity"), r.getString("state"), r.getUuid("source_event_id"),
                r.getString("source_action"), r.getInstant("source_time"), r.getInstant("opened_at"),
                r.getString("opened_by_name"), r.getInstant("changed_at"), r.getString("changed_by_name"),
                r.getInstant("closed_at"), r.getLong("revision"));
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    private static final Set<Integer> LINE_CHARACTERS = Set.of((int) '\n', (int) '\r', (int) '\t');

    /** Trimmed text ("" when empty or null); null when too long or with control characters other than line breaks. */
    private static String text(String value, int max) {
        if (value == null) {
            return "";
        }
        String t = value.strip();
        if (t.length() > max || t.chars().anyMatch(c -> Character.isISOControl(c) && !LINE_CHARACTERS.contains(c))) {
            return null;
        }
        return t;
    }

    private static String name(ConsolePrincipal p) {
        String n = p.actorName();
        return n == null || n.isBlank() ? "unknown" : n.length() > 200 ? n.substring(0, 200) : n;
    }

    private static OrganizationId organization(ConsolePrincipal p) {
        if (p == null || p.organization() == null || !p.permissions().contains(PERMISSION)) {
            throw new IllegalStateException("security incidents: not a user with " + PERMISSION);
        }
        return p.organization();
    }
}
