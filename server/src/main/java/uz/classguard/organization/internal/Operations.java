package uz.classguard.organization.internal;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.ServiceHealth;
import uz.classguard.platform.api.ServiceState;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;

/**
 * The Platform Operator's administration of the service (map section 18).
 * <ul>
 * <li>FR-ADM-004 (18.3 to 18.5): the operations view. Service, database, every background job, the backup, the log
 * archive (more than 5 minutes behind gives a warning) and totals per organization: numbers only, no device or user
 * names (AC-13.7). A part that cannot be read is shown as failed, never as healthy.</li>
 * <li>D-222 (18.6): a job can be started at once (its next check claims it), paused and resumed. A paused job is not
 * claimed by any server (change file 0050).</li>
 * <li>D-223 (18.10): maintenance mode with a message for the organization users.</li>
 * <li>D-224 (18.11): product areas turned off per organization.</li>
 * </ul>
 * Every change is one record in the platform audit log, in the same transaction.
 */
@Service
public class Operations {

    /** A job not started this long after it was due is reported as late. */
    static final Duration LATE = Duration.ofMinutes(15);
    private static final Pattern JOB = Pattern.compile("[a-z][a-z0-9_]{1,39}");
    private static final int MAX_ORGANIZATIONS = 1000;

    public record Job(String name, String state, Instant nextStartAt, Instant lastStartedAt, Instant lastFinishedAt,
            String lastResult, Instant pausedAt, String pausedByName) {
    }

    public record OrganizationTotal(UUID id, String name, String state, long devices, long users) {
    }

    public record View(Instant serverTime, String service, String database, int structureVersion, List<Job> jobs,
            Map<String, Object> backup, String logArchive, Optional<ServiceState.Maintenance> maintenance,
            List<OrganizationTotal> organizations, boolean organizationsComplete, List<String> warnings) {
    }

    public sealed interface Result {
        record Done() implements Result {
        }

        record NotFound() implements Result {
        }

        /** 409 {@code state_conflict}: e.g. starting a paused job. */
        record Conflict(String reason) implements Result {
        }

        record Invalid(String field) implements Result {
        }
    }

    private final Storage storage;
    private final AuditLog audit;
    private final ServiceHealth health;
    private final ServiceState state;
    private final Clock clock;

    @Autowired
    Operations(Storage storage, AuditLog audit, ServiceHealth health, ServiceState state) {
        this(storage, audit, health, state, Clock.systemUTC());
    }

    Operations(Storage storage, AuditLog audit, ServiceHealth health, ServiceState state, Clock clock) {
        this.storage = Objects.requireNonNull(storage, "storage");
        this.audit = Objects.requireNonNull(audit, "audit");
        this.health = Objects.requireNonNull(health, "health");
        this.state = Objects.requireNonNull(state, "state");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    // ------------------------------------------------------------------ view

    public View view() {
        Instant now = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        List<String> warnings = new ArrayList<>();
        boolean databaseOk = health.databaseHealthy();
        if (!databaseOk) {
            warnings.add("database_failed");
        }
        List<Job> jobs = List.of();
        try {
            jobs = jobs(now);
            for (Job j : jobs) {
                switch (j.state()) {
                    case "failed" -> warnings.add("job_failed:" + j.name());
                    case "late" -> warnings.add("job_late:" + j.name());
                    case "paused" -> warnings.add("job_paused:" + j.name());
                    default -> { }
                }
            }
        } catch (RuntimeException e) {
            warnings.add("jobs_unreadable");
        }
        Map<String, Object> backup;
        try {
            backup = health.backup();
        } catch (RuntimeException e) {
            backup = Map.of("configured", false, "warnings", List.of("state_unreadable"));
        }
        String logArchive = logArchive(backup);
        if (!"ok".equals(logArchive)) {
            warnings.add("log_archive_" + logArchive);
        }
        if (backup.get("warnings") instanceof List<?> list && !list.isEmpty()) {
            warnings.add("backup_warnings");
        }
        List<OrganizationTotal> totals = new ArrayList<>();
        boolean complete = true;
        try {
            complete = totals(totals);
        } catch (RuntimeException e) {
            warnings.add("organizations_unreadable");
            complete = false;
        }
        Optional<ServiceState.Maintenance> maintenance = state.maintenance();
        if (maintenance.isPresent()) {
            warnings.add("maintenance_on");
        }
        return new View(now, "ok", databaseOk ? "ok" : "failed", health.structureVersion(), jobs, backup,
                logArchive, maintenance, totals, complete, warnings);
    }

    /** ok, behind (more than 5 minutes, D-216 {@code wal_stale}), failed (the archive reports an error), or off. */
    static String logArchive(Map<String, Object> backup) {
        if (!Boolean.TRUE.equals(backup.get("configured"))) {
            return "off";
        }
        List<?> warnings = backup.get("warnings") instanceof List<?> list ? list : List.of();
        if (warnings.contains("wal_error") || warnings.contains("state_unreadable")) {
            return "failed";
        }
        return warnings.contains("wal_stale") ? "behind" : "ok";
    }

    List<Job> jobs(Instant now) {
        return storage.inPlatform(Access.READ_ONLY, s -> s.query("""
                SELECT name, CASE WHEN next_start_at = 'infinity' THEN NULL ELSE next_start_at END AS next_start_at,
                       locked_until, last_started_at, last_finished_at, last_result, paused_at, paused_by_name
                  FROM app.job ORDER BY name""").stream().map(r -> job(r, now)).toList());
    }

    private static Job job(Row r, Instant now) {
        Instant next = r.getInstant("next_start_at");
        Instant locked = r.getInstant("locked_until");
        String state;
        if (r.getInstant("paused_at") != null) {
            state = "paused";
        } else if (locked != null && locked.isAfter(now)) {
            state = "running";
        } else if ("failed".equals(r.getString("last_result"))) {
            state = "failed";
        } else if (next != null && next.plus(LATE).isBefore(now)) {
            state = "late";
        } else {
            state = "ok";
        }
        return new Job(r.getString("name"), state, next, r.getInstant("last_started_at"),
                r.getInstant("last_finished_at"), r.getString("last_result"), r.getInstant("paused_at"),
                r.getString("paused_by_name"));
    }

    /** Devices (not retired) and active users of each organization; false when not all could be counted. */
    private boolean totals(List<OrganizationTotal> totals) {
        UUID after = null;
        while (totals.size() < MAX_ORGANIZATIONS) {
            UUID from = after;
            List<Row> page = storage.inPlatform(Access.READ_ONLY, s -> s.query(
                    "SELECT organization_id, display_name, state FROM lookup.organization_list(?, ?)", from, 200));
            for (Row r : page) {
                OrganizationId id = new OrganizationId(r.getUuid("organization_id"));
                Row counts = storage.inOrganization(id, Access.READ_ONLY, s -> s.queryOne("""
                        SELECT (SELECT count(*) FROM app.device WHERE state <> 'retired') AS devices,
                               (SELECT count(*) FROM app.user_account WHERE state = 'active') AS users""")
                        .orElseThrow());
                totals.add(new OrganizationTotal(id.value(), r.getString("display_name"), r.getString("state"),
                        counts.getLong("devices"), counts.getLong("users")));
            }
            if (page.size() < 200) {
                return true;
            }
            after = page.get(page.size() - 1).getUuid("organization_id");
        }
        return false;
    }

    // ------------------------------------------------------------------ jobs (D-222)

    public Result runJob(String name, OperatorActor actor) {
        return changeJob(name, actor, "run");
    }

    public Result pauseJob(String name, OperatorActor actor) {
        return changeJob(name, actor, "pause");
    }

    public Result resumeJob(String name, OperatorActor actor) {
        return changeJob(name, actor, "resume");
    }

    private Result changeJob(String name, OperatorActor actor, String change) {
        if (name == null || !JOB.matcher(name).matches()) {
            return new Result.NotFound();
        }
        return storage.inPlatform(Access.READ_WRITE, s -> {
            Optional<Row> row = s.queryOne("SELECT paused_at FROM app.job WHERE name = ? FOR UPDATE", name);
            if (row.isEmpty()) {
                return new Result.NotFound();
            }
            boolean paused = row.get().getInstant("paused_at") != null;
            String action;
            switch (change) {
                case "run" -> {
                    if (paused) {
                        return new Result.Conflict("job_paused");
                    }
                    s.update("UPDATE app.job SET next_start_at = now() WHERE name = ?", name);
                    action = "job.run_requested";
                }
                case "pause" -> {
                    if (paused) {
                        return new Result.Done();
                    }
                    s.update("UPDATE app.job SET paused_at = now(), paused_by_name = ? WHERE name = ?",
                            name(actor), name);
                    action = "job.paused";
                }
                default -> {
                    if (!paused) {
                        return new Result.Done();
                    }
                    s.update("UPDATE app.job SET paused_at = NULL, paused_by_name = NULL, next_start_at = now()"
                            + " WHERE name = ?", name);
                    action = "job.resumed";
                }
            }
            record(s, actor, action, "job", null, name, new TreeMap<>());
            return new Result.Done();
        });
    }

    // ------------------------------------------------------------------ maintenance (D-223)

    /** Turns maintenance mode on (with a message of at most 500 characters) or off. */
    public Result setMaintenance(boolean on, String message, OperatorActor actor) {
        String text = message == null ? null : message.strip();
        if (on && (text == null || text.isEmpty() || text.length() > 500
                || text.chars().anyMatch(Character::isISOControl))) {
            return new Result.Invalid("message");
        }
        Result result = storage.inPlatform(Access.READ_WRITE, s -> {
            Row row = s.queryOne("SELECT maintenance, maintenance_message FROM app.service_setting FOR UPDATE")
                    .orElseThrow();
            boolean was = Boolean.TRUE.equals(row.getBoolean("maintenance"));
            if (was == on && (!on || text.equals(row.getString("maintenance_message")))) {
                return new Result.Done();
            }
            s.update("UPDATE app.service_setting SET maintenance = ?, maintenance_message = ?, maintenance_since = "
                    + (on ? (was ? "maintenance_since" : "now()") : "NULL")
                    + ", changed_at = now(), changed_by_name = ?, revision = revision + 1", on, on ? text : null,
                    name(actor));
            TreeMap<String, String> details = new TreeMap<>();
            if (on) {
                details.put("message", text);
            }
            record(s, actor, on ? (was ? "service.maintenance_changed" : "service.maintenance_started")
                    : "service.maintenance_ended", "service", null, "maintenance", details);
            return new Result.Done();
        });
        state.refresh();
        return result;
    }

    // ------------------------------------------------------------------ server-wide settings (D-268)

    /** The wanted settings; an empty text means "not set". {@code revision} is the one the operator saw. */
    public record SettingsChange(String supportName, String supportEmail, String supportPhone, String supportLink,
            String announcementMessage, String announcementLevel, Instant announcementUntil, String defaultLanguage,
            Long revision) {
    }

    static final java.util.regex.Pattern EMAIL = java.util.regex.Pattern.compile("[^@\\s]+@[^@\\s]+\\.[^@\\s]+");
    static final java.util.regex.Pattern PHONE = java.util.regex.Pattern.compile("\\+?[0-9 ()-]{5,30}");
    static final Set<String> LANGUAGES = Set.of("uz", "ru", "en");
    static final Set<String> LEVELS = Set.of("info", "warning");

    /**
     * Changes the server-wide settings (map 18.1, D-268): 409 {@code revision} when someone changed them since the
     * operator read them; the changed fields with their new values are recorded in the platform audit log.
     */
    public Result setSettings(SettingsChange c, OperatorActor actor) {
        String name = text(c.supportName());
        String email = text(c.supportEmail());
        String phone = text(c.supportPhone());
        String link = text(c.supportLink());
        String message = text(c.announcementMessage());
        String level = message == null ? null : text(c.announcementLevel());
        Instant until = message == null || c.announcementUntil() == null ? null
                : c.announcementUntil().truncatedTo(ChronoUnit.SECONDS);
        if (c.revision() == null) {
            return new Result.Invalid("revision");
        }
        if (name != null && (name.length() > 200 || controls(name))) {
            return new Result.Invalid("supportName");
        }
        if (email != null && (email.length() > 254 || !EMAIL.matcher(email).matches())) {
            return new Result.Invalid("supportEmail");
        }
        if (phone != null && !PHONE.matcher(phone).matches()) {
            return new Result.Invalid("supportPhone");
        }
        if (link != null && !httpsLink(link)) {
            return new Result.Invalid("supportLink");
        }
        if (message != null && (message.length() > 500 || controls(message))) {
            return new Result.Invalid("announcementMessage");
        }
        if (message != null && (level == null || !LEVELS.contains(level))) {
            return new Result.Invalid("announcementLevel");
        }
        if (until != null && !until.isAfter(clock.instant())) {
            return new Result.Invalid("announcementUntil");
        }
        if (c.defaultLanguage() == null || !LANGUAGES.contains(c.defaultLanguage())) {
            return new Result.Invalid("defaultLanguage");
        }
        Result result = storage.inPlatform(Access.READ_WRITE, s -> {
            Row row = s.queryOne("SELECT support_name, support_email, support_phone, support_link,"
                    + " announcement_message, announcement_level, announcement_until, default_language, revision"
                    + " FROM app.service_setting FOR UPDATE").orElseThrow();
            if (!c.revision().equals(row.getLong("revision"))) {
                return new Result.Conflict("revision");
            }
            TreeMap<String, String> details = new TreeMap<>();
            changed(details, "support_name", row.getString("support_name"), name);
            changed(details, "support_email", row.getString("support_email"), email);
            changed(details, "support_phone", row.getString("support_phone"), phone);
            changed(details, "support_link", row.getString("support_link"), link);
            changed(details, "announcement_message", row.getString("announcement_message"), message);
            changed(details, "announcement_level", row.getString("announcement_level"), level);
            Instant before = row.getInstant("announcement_until");
            changed(details, "announcement_until", before == null ? null : before.toString(),
                    until == null ? null : until.toString());
            changed(details, "default_language", row.getString("default_language"), c.defaultLanguage());
            if (details.isEmpty()) {
                return new Result.Done();
            }
            s.update("UPDATE app.service_setting SET support_name = ?, support_email = ?, support_phone = ?,"
                    + " support_link = ?, announcement_message = ?, announcement_level = ?,"
                    + " announcement_until = ?::timestamptz, default_language = ?, changed_at = now(),"
                    + " changed_by_name = ?, revision = revision + 1",
                    name, email, phone, link, message, level, until, c.defaultLanguage(), name(actor));
            record(s, actor, "service.settings_changed", "service", null, "settings", details);
            return new Result.Done();
        });
        state.refresh();
        return result;
    }

    private static String text(String value) {
        if (value == null) {
            return null;
        }
        String t = value.strip();
        return t.isEmpty() ? null : t;
    }

    private static boolean controls(String value) {
        return value.chars().anyMatch(Character::isISOControl);
    }

    private static boolean httpsLink(String value) {
        if (value.length() > 300 || controls(value) || value.contains(" ")) {
            return false;
        }
        try {
            java.net.URI uri = new java.net.URI(value);
            return "https".equals(uri.getScheme()) && uri.getHost() != null && uri.getUserInfo() == null;
        } catch (java.net.URISyntaxException e) {
            return false;
        }
    }

    private static void changed(TreeMap<String, String> details, String field, String before, String after) {
        if (!java.util.Objects.equals(before, after)) {
            details.put(field, after == null ? "" : after);
        }
    }

    // ------------------------------------------------------------------ features (D-224)

    /** The features turned off for an organization; empty when the organization does not exist. */
    public Optional<Set<String>> features(UUID organization) {
        if (organizationName(organization).isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(storage.inPlatform(Access.READ_ONLY, s -> s.query(
                "SELECT feature FROM app.organization_feature_off WHERE organization_id = ?", organization)
                .stream().map(r -> r.getString("feature")).collect(java.util.stream.Collectors.toSet())));
    }

    /** Turns one feature of an organization on or off. */
    public Result setFeature(UUID organization, String feature, boolean enabled, OperatorActor actor) {
        if (!ServiceState.FEATURES.contains(feature)) {
            return new Result.Invalid("feature");
        }
        Optional<String> name = organizationName(organization);
        if (name.isEmpty()) {
            return new Result.NotFound();
        }
        Result result = storage.inPlatform(Access.READ_WRITE, s -> {
            int changed = enabled
                    ? s.update("DELETE FROM app.organization_feature_off WHERE organization_id = ? AND feature = ?",
                            organization, feature)
                    : s.update("INSERT INTO app.organization_feature_off (organization_id, feature, turned_off_at,"
                            + " turned_off_by_name) VALUES (?, ?, now(), ?) ON CONFLICT DO NOTHING", organization,
                            feature, name(actor));
            if (changed == 1) {
                TreeMap<String, String> details = new TreeMap<>();
                details.put("feature", feature);
                details.put("enabled", Boolean.toString(enabled));
                record(s, actor, "organization.feature_changed", "organization", organization,
                        name.get(), details);
            }
            return new Result.Done();
        });
        state.refresh();
        return result;
    }

    /** The organization's name, or empty when it does not exist (read in its own context). */
    private Optional<String> organizationName(UUID organization) {
        return storage.inOrganization(new OrganizationId(organization), Access.READ_ONLY,
                s -> s.queryOne("SELECT display_name FROM app.organization WHERE id = ?", organization)
                        .map(r -> r.getString("display_name")));
    }

    private void record(StorageSession s, OperatorActor actor, String action, String targetKind, UUID targetId,
            String targetName, TreeMap<String, String> details) {
        audit.recordInPlatform(s, new AuditRecord(actor.requestId(), ActorKind.OPERATOR, actor.operatorId(),
                actor.operatorName(), actor.networkAddress(), action, AuditResult.SUCCESS, targetKind, targetId,
                targetName, details));
    }

    private static String name(OperatorActor actor) {
        String n = actor.operatorName();
        return n == null || n.isBlank() ? "operator" : n.length() > 200 ? n.substring(0, 200) : n;
    }

    /** Ordered names of the view, for tests. */
    static Map<String, String> labels(List<Job> jobs) {
        Map<String, String> m = new LinkedHashMap<>();
        jobs.forEach(j -> m.put(j.name(), j.state()));
        return m;
    }
}
