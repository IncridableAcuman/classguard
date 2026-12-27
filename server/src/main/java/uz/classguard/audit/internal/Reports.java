package uz.classguard.audit.internal;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.audit.internal.web.Csv;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.AccessScope;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.OrganizationMail;
import uz.classguard.platform.api.ReportSource;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.ServerText;
import uz.classguard.platform.api.ServiceState;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;

/**
 * Reports (map section 15): the catalog of every {@link ReportSource} of the modules, building one for a reader,
 * CSV export (15.9) and scheduled reports (15.8).
 * <ul>
 * <li>A reader sees the reports whose permission it holds. A report of a period covers {@code from} to {@code to},
 * by default the last 30 days, at most {@link #MAX_PERIOD}.</li>
 * <li>A CSV export needs {@code data.export} besides the report's permission (like the audit export, map 13.9) and
 * writes the audit record {@code report.exported}. Formula-like values stay text (AC-14.3).</li>
 * <li>Schedules and their runs need the report's permission and the whole organization: a run is built with the
 * whole organization, so a user limited to rooms neither creates nor reads them. The job {@code report_schedule}
 * (every 15 minutes, ADR-013 lock) builds due schedules with only the report's permission and stores the CSV; runs
 * are kept {@link #KEEP_RUNS}. Creating, changing and removing a schedule are audited.</li>
 * <li>D-237: a schedule may name up to {@link #MAX_RECIPIENTS} users who get each run's CSV by the organization's own
 * e-mail (D-225). A recipient is an active user of the whole organization with the report's permission and
 * {@code data.export} (e-mailing a CSV takes it out of ClassGuard like a download); this is checked when the
 * recipients are chosen and again at every run. Only a user with {@code data.export} chooses recipients. Each run
 * e-mailed is audited as {@code report.emailed}.</li>
 * </ul>
 */
public class Reports implements AutoCloseable {

    public static final Duration MAX_PERIOD = Duration.ofDays(366);
    static final Duration DEFAULT_PERIOD = Duration.ofDays(30);
    static final Duration KEEP_RUNS = Duration.ofDays(90);
    static final Duration EVERY = Duration.ofMinutes(15);
    static final Duration LOCK = Duration.ofMinutes(10);
    static final int MAX_CONTENT = 2_000_000;
    static final int MAX_SCHEDULES = 50;
    static final int MAX_RECIPIENTS = 20;
    static final String JOB = "report_schedule";

    private static final Logger LOG = LoggerFactory.getLogger(Reports.class);

    /** A built report; {@code language} is the organization's language it is written in (D-236). */
    public record Built(ReportSource source, Instant from, Instant to, Instant generatedAt,
            List<ReportSource.Section> sections, String language) {
        public int rows() {
            return sections.stream().mapToInt(s -> s.rows().size()).sum();
        }
    }

    public record Schedule(UUID id, String reportId, String frequency, int periodDays, Instant nextRunAt,
            Instant createdAt, String createdByName, List<Recipient> recipients) {
    }

    /** A user named on a schedule; {@code receives} is false when the user may no longer get the report. */
    public record Recipient(UUID id, String name, boolean receives) {
    }

    /** Who may be chosen as a recipient of a report, and whether the organization's e-mail is on. */
    public record RecipientChoice(boolean emailAvailable, List<Recipient> users) {
    }

    public record Run(UUID id, UUID scheduleId, String reportId, Instant from, Instant to, Instant generatedAt,
            int rows) {
    }

    /** A period that is not acceptable (422 with the field). */
    public static final class InvalidPeriod extends IllegalArgumentException {
        private static final long serialVersionUID = 1L;
        private final String field;

        public InvalidPeriod(String field) {
            super("invalid period: " + field);
            this.field = field;
        }

        public String field() {
            return field;
        }
    }

    public sealed interface Result {
        record Created(Schedule schedule) implements Result {
        }

        record Removed() implements Result {
        }

        record NotFound() implements Result {
        }

        /** 403: the report's permission or the whole organization is missing. */
        record Forbidden() implements Result {
        }

        record Full() implements Result {
        }

        record Invalid(String field) implements Result {
        }

        /** 409 {@code email_not_available}: recipients need the organization's e-mail set up and on. */
        record MailOff() implements Result {
        }

        record Changed(Schedule schedule) implements Result {
        }
    }

    private final Storage storage;
    private final AuditLog audit;
    private final AuditStorageState storageState;
    private final List<ReportSource> sources;
    private final OrganizationMail mail;
    private final ServiceState services;
    private final Clock clock;
    private final String instance = "server-" + UUID.randomUUID();
    private final ScheduledExecutorService runner;

    public static Reports started(Storage storage, AuditLog audit, AuditStorageState storageState,
            List<ReportSource> sources, OrganizationMail mail, ServiceState services, Clock clock) {
        Reports reports = new Reports(storage, audit, storageState, sources, mail, services, clock, true);
        reports.runner.scheduleWithFixedDelay(reports::runSafely, 120, EVERY.toSeconds(), TimeUnit.SECONDS);
        return reports;
    }

    public Reports(Storage storage, AuditLog audit, AuditStorageState storageState, List<ReportSource> sources,
            Clock clock) {
        this(storage, audit, storageState, sources, OrganizationMail.NONE, null, clock, false);
    }

    public Reports(Storage storage, AuditLog audit, AuditStorageState storageState, List<ReportSource> sources,
            OrganizationMail mail, ServiceState services, Clock clock) {
        this(storage, audit, storageState, sources, mail, services, clock, false);
    }

    private Reports(Storage storage, AuditLog audit, AuditStorageState storageState, List<ReportSource> sources,
            OrganizationMail mail, ServiceState services, Clock clock, boolean ownThread) {
        this.storage = storage;
        this.audit = audit;
        this.storageState = storageState;
        this.sources = sources.stream().sorted(Comparator.comparingInt(Reports::order)).toList();
        this.mail = mail == null ? OrganizationMail.NONE : mail;
        this.services = services;
        this.clock = clock;
        this.runner = ownThread ? Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "classguard-reports");
            thread.setDaemon(true);
            return thread;
        }) : null;
    }

    private static final List<String> ORDER = List.of("devices", "organization", "user-activity", "security",
            "compliance", "applications", "web-filtering");

    private static int order(ReportSource s) {
        int i = ORDER.indexOf(s.id());
        return i < 0 ? ORDER.size() : i;
    }

    @Override
    public void close() {
        if (runner != null) {
            runner.shutdownNow();
        }
    }

    // ---------------------------------------------------------------- catalog and building

    public List<ReportSource> catalog(ConsolePrincipal reader) {
        return sources.stream().filter(s -> may(reader, s)).toList();
    }

    /** The language of the reader's organization (D-236); Uzbek for a reader without one. */
    public String language(ConsolePrincipal reader) {
        return reader == null || reader.organization() == null ? "uz" : language(reader.organization());
    }

    private String language(OrganizationId organization) {
        return storage.inOrganization(organization, Access.READ_ONLY, s -> ServerText.language(s, organization));
    }

    public Optional<ReportSource> source(String id) {
        return sources.stream().filter(s -> s.id().equals(id)).findFirst();
    }

    static boolean may(ConsolePrincipal reader, ReportSource s) {
        return reader != null && reader.organization() != null && reader.permissions().contains(s.permission());
    }

    /** Builds a report the reader may read; empty for an unknown one or one without the permission. */
    public Optional<Built> build(ConsolePrincipal reader, String id, Instant from, Instant to) {
        Optional<ReportSource> found = source(id).filter(s -> may(reader, s));
        if (found.isEmpty()) {
            return Optional.empty();
        }
        ReportSource s = found.get();
        Instant now = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        Instant f = null;
        Instant t = null;
        if (s.periodic()) {
            t = to == null ? now : to;
            f = from == null ? t.minus(DEFAULT_PERIOD) : from;
            if (!f.isBefore(t)) {
                throw new InvalidPeriod("from");
            }
            if (Duration.between(f, t).compareTo(MAX_PERIOD) > 0) {
                throw new InvalidPeriod("from");
            }
        }
        String language = language(reader);
        return Optional.of(new Built(s, f, t, now, s.build(reader, f, t, language), language));
    }

    /**
     * The report as CSV (UTF-8 with a byte order mark): a title line, then each section with its columns, in the
     * report's language.
     */
    public static String csv(Built b) {
        String language = b.language();
        StringBuilder csv = new StringBuilder("\uFEFF");
        csv.append(Csv.row(ServerText.of(language, b.source().title()),
                ServerText.of(language, "generated {time}", Map.of("time", b.generatedAt())),
                b.from() == null ? ServerText.of(language, "state now")
                        : ServerText.of(language, "from {from} to {to}", Map.of("from", b.from(), "to", b.to()))));
        for (ReportSource.Section section : b.sections()) {
            csv.append("\r\n").append(Csv.row(section.title()));
            csv.append(Csv.row(section.columns().toArray(String[]::new)));
            for (List<String> row : section.rows()) {
                csv.append(Csv.row(row.toArray(String[]::new)));
            }
        }
        return csv.toString();
    }

    /** Writes the audit record of an export (15.9). */
    public void exported(ConsolePrincipal reader, Built b, String requestId, String address) {
        storageState.refuseOrdinaryChange();
        storage.inOrganization(reader.organization(), Access.READ_WRITE, s -> {
            TreeMap<String, String> details = new TreeMap<>();
            details.put("report", b.source().id());
            details.put("rows", Integer.toString(b.rows()));
            if (b.from() != null) {
                details.put("from", b.from().toString());
                details.put("to", b.to().toString());
            }
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, reader.actor(),
                    reader.actorName(), address, "report.exported", AuditResult.SUCCESS, "report", null,
                    b.source().title(), details));
            return null;
        });
    }

    // ---------------------------------------------------------------- schedules

    private static boolean wide(ConsolePrincipal p) {
        return p != null && p.scope().organizationWide();
    }

    /** Schedules of reports the reader may read; none for a reader limited to rooms. */
    public List<Schedule> schedules(ConsolePrincipal reader) {
        if (!wide(reader) || reader.organization() == null) {
            return List.of();
        }
        Set<String> readable = Set.copyOf(catalog(reader).stream().map(ReportSource::id).toList());
        return storage.inOrganization(reader.organization(), Access.READ_ONLY, s -> s.query("SELECT id, report_id,"
                + " frequency, period_days, next_run_at, created_at, created_by_name,"
                + " array_to_string(recipients, ',') AS recipients_text FROM app.report_schedule"
                + " ORDER BY created_at, id").stream().filter(r -> readable.contains(r.getString("report_id")))
                .map(r -> schedule(s, r)).toList());
    }

    public Result createSchedule(ConsolePrincipal reader, String reportId, String frequency, Integer periodDays,
            String requestId, String address) {
        return createSchedule(reader, reportId, frequency, periodDays, List.of(), requestId, address);
    }

    public Result createSchedule(ConsolePrincipal reader, String reportId, String frequency, Integer periodDays,
            List<UUID> recipients, String requestId, String address) {
        Optional<ReportSource> found = reportId == null ? Optional.empty() : source(reportId);
        if (found.isEmpty()) {
            return new Result.Invalid("reportId");
        }
        if (!may(reader, found.get()) || !wide(reader)) {
            return new Result.Forbidden();
        }
        if (!"daily".equals(frequency) && !"weekly".equals(frequency)) {
            return new Result.Invalid("frequency");
        }
        int days = periodDays == null ? ("daily".equals(frequency) ? 1 : 7) : periodDays;
        if (days < 1 || days > 90) {
            return new Result.Invalid("periodDays");
        }
        List<UUID> chosen = recipients == null ? List.of() : List.copyOf(new java.util.LinkedHashSet<>(recipients));
        if (!chosen.isEmpty() && !reader.permissions().contains(EXPORT)) {
            return new Result.Forbidden();
        }
        if (chosen.size() > MAX_RECIPIENTS) {
            return new Result.Invalid("recipients");
        }
        storageState.refuseOrdinaryChange();
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        UUID id = UUID.randomUUID();
        String by = reader.actorName() == null || reader.actorName().isBlank() ? "unknown"
                : reader.actorName().length() > 200 ? reader.actorName().substring(0, 200) : reader.actorName();
        return storage.inOrganization(reader.organization(), Access.READ_WRITE, s -> {
            long count = s.queryOne("SELECT count(*) AS n FROM app.report_schedule").map(r -> r.getLong("n"))
                    .orElse(0L);
            if (count >= MAX_SCHEDULES) {
                return new Result.Full();
            }
            Optional<Result> refused = refuseRecipients(s, reader.organization(), found.get(), chosen);
            if (refused.isPresent()) {
                return refused.get();
            }
            s.update("INSERT INTO app.report_schedule (organization_id, id, report_id, frequency, period_days,"
                    + " next_run_at, created_at, created_by, created_by_name, recipients) VALUES (?, ?, ?, ?, ?, ?, ?,"
                    + " ?, ?, ?::uuid[])", reader.organization(), id, reportId, frequency, days, now, now,
                    reader.actor(), by, array(chosen));
            TreeMap<String, String> details = new TreeMap<>();
            details.put("report", reportId);
            details.put("frequency", frequency);
            details.put("period_days", Integer.toString(days));
            details.put("recipients", Integer.toString(chosen.size()));
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, reader.actor(),
                    reader.actorName(), address, "report.schedule_created", AuditResult.SUCCESS, "report_schedule",
                    id, found.get().title(), details));
            return new Result.Created(new Schedule(id, reportId, frequency, days, now, now, by,
                    recipients(s, found.get(), chosen)));
        });
    }

    /** D-237: replaces the recipients of a schedule; needs data.export as well as the report's permission. */
    public Result changeRecipients(ConsolePrincipal reader, UUID id, List<UUID> recipients, String requestId,
            String address) {
        if (!wide(reader) || reader.organization() == null) {
            return new Result.NotFound();
        }
        List<UUID> chosen = recipients == null ? List.of() : List.copyOf(new java.util.LinkedHashSet<>(recipients));
        if (chosen.size() > MAX_RECIPIENTS) {
            return new Result.Invalid("recipients");
        }
        storageState.refuseOrdinaryChange();
        return storage.inOrganization(reader.organization(), Access.READ_WRITE, s -> {
            Optional<Row> found = s.queryOne("SELECT id, report_id, frequency, period_days, next_run_at, created_at,"
                    + " created_by_name, array_to_string(recipients, ',') AS recipients_text FROM app.report_schedule"
                    + " WHERE id = ? FOR UPDATE", id);
            if (found.isEmpty()) {
                return new Result.NotFound();
            }
            Optional<ReportSource> source = source(found.get().getString("report_id"));
            if (source.isEmpty() || !may(reader, source.get())) {
                return new Result.NotFound();
            }
            if (!reader.permissions().contains(EXPORT)) {
                return new Result.Forbidden();
            }
            Optional<Result> refused = refuseRecipients(s, reader.organization(), source.get(), chosen);
            if (refused.isPresent()) {
                return refused.get();
            }
            s.update("UPDATE app.report_schedule SET recipients = ?::uuid[] WHERE id = ?", array(chosen), id);
            TreeMap<String, String> details = new TreeMap<>();
            details.put("report", source.get().id());
            details.put("recipients", Integer.toString(chosen.size()));
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, reader.actor(),
                    reader.actorName(), address, "report.schedule_changed", AuditResult.SUCCESS, "report_schedule",
                    id, source.get().title(), details));
            Row r = found.get();
            return new Result.Changed(new Schedule(id, source.get().id(), r.getString("frequency"),
                    r.getLong("period_days").intValue(), r.getInstant("next_run_at"), r.getInstant("created_at"),
                    r.getString("created_by_name"), recipients(s, source.get(), chosen)));
        });
    }

    /** The users who may get a report by e-mail; none for a reader who may not choose recipients. */
    public RecipientChoice recipientChoice(ConsolePrincipal reader, String reportId) {
        Optional<ReportSource> source = reportId == null ? Optional.empty() : source(reportId);
        if (source.isEmpty() || !wide(reader) || !may(reader, source.get())
                || !reader.permissions().contains(EXPORT)) {
            return new RecipientChoice(false, List.of());
        }
        return storage.inOrganization(reader.organization(), Access.READ_ONLY, s -> new RecipientChoice(
                mailOn(s, reader.organization()), eligible(s, source.get(), null).stream()
                        .map(r -> new Recipient(r.getUuid("id"), r.getString("name"), true)).toList()));
    }

    private static final String EXPORT = "data.export";

    /** The codes that bring a report's permission (D-188: a managing permission brings its reading one). */
    private static List<String> bringing(String permission) {
        return switch (permission) {
            case "device.read" -> List.of("device.read", "device.enroll", "device.manage", "group.manage");
            case "policy.read" -> List.of("policy.read", "policy.manage");
            default -> List.of(permission);
        };
    }

    /**
     * Active users of the whole organization who may get the report by e-mail: the owner (who has every permission),
     * or a custom role with data.export and the report's permission. Limited to {@code ids} unless null.
     */
    private static List<Row> eligible(StorageSession s, ReportSource source, List<UUID> ids) {
        String codes = String.join(",", bringing(source.permission()));
        if (!codes.matches("[a-z.,]+")) {
            throw new IllegalStateException("report permission: unexpected code");
        }
        String sql = "SELECT u.id, u.name, u.email FROM app.user_account u LEFT JOIN app.custom_role c"
                + " ON c.organization_id = u.organization_id AND c.id = u.custom_role_id"
                + " WHERE u.state = 'active' AND u.scope = 'organization' AND (u.role = 'owner' OR (u.role = 'custom'"
                + " AND c.permissions @> ARRAY['data.export']::text[] AND c.permissions && ?::text[]))";
        if (ids == null) {
            return s.query(sql + " ORDER BY u.name, u.id", "{" + codes + "}");
        }
        if (ids.isEmpty()) {
            return List.of();
        }
        return s.query(sql + " AND u.id = ANY (?::uuid[]) ORDER BY u.name, u.id", "{" + codes + "}", array(ids));
    }

    private boolean mailOn(StorageSession s, OrganizationId organization) {
        return (services == null || services.enabled(organization, "email_alerts")) && mail.available(s);
    }

    private Optional<Result> refuseRecipients(StorageSession s, OrganizationId organization, ReportSource source,
            List<UUID> chosen) {
        if (chosen.isEmpty()) {
            return Optional.empty();
        }
        if (!mailOn(s, organization)) {
            return Optional.of(new Result.MailOff());
        }
        if (eligible(s, source, chosen).size() != chosen.size()) {
            return Optional.of(new Result.Invalid("recipients"));
        }
        return Optional.empty();
    }

    /** The named users with their names (those removed meanwhile are left out) and whether they still receive. */
    private static List<Recipient> recipients(StorageSession s, ReportSource source, List<UUID> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        Set<UUID> receiving = new java.util.HashSet<>();
        if (source != null) {
            eligible(s, source, ids).forEach(r -> receiving.add(r.getUuid("id")));
        }
        return s.query("SELECT id, name FROM app.user_account WHERE id = ANY (?::uuid[]) ORDER BY name, id", array(ids))
                .stream().map(r -> new Recipient(r.getUuid("id"), r.getString("name"), receiving.contains(r.getUuid("id"))))
                .toList();
    }

    private static List<UUID> ids(String text) {
        if (text == null || text.isEmpty()) {
            return List.of();
        }
        return java.util.Arrays.stream(text.split(",")).map(UUID::fromString).toList();
    }

    private static String array(List<UUID> ids) {
        return "{" + String.join(",", ids.stream().map(UUID::toString).toList()) + "}";
    }

    public Result removeSchedule(ConsolePrincipal reader, UUID id, String requestId, String address) {
        if (!wide(reader) || reader.organization() == null) {
            return new Result.NotFound();
        }
        storageState.refuseOrdinaryChange();
        return storage.inOrganization(reader.organization(), Access.READ_WRITE, s -> {
            Optional<Row> found = s.queryOne("SELECT report_id FROM app.report_schedule WHERE id = ?", id);
            if (found.isEmpty()) {
                return new Result.NotFound();
            }
            Optional<ReportSource> source = source(found.get().getString("report_id"));
            if (source.isEmpty() || !may(reader, source.get())) {
                return new Result.NotFound();
            }
            s.update("DELETE FROM app.report_schedule WHERE id = ?", id);
            TreeMap<String, String> details = new TreeMap<>();
            details.put("report", source.get().id());
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, reader.actor(),
                    reader.actorName(), address, "report.schedule_removed", AuditResult.SUCCESS, "report_schedule",
                    id, source.get().title(), details));
            return new Result.Removed();
        });
    }

    /** Stored runs of reports the reader may read, newest first; none for a reader limited to rooms. */
    public List<Run> runs(ConsolePrincipal reader) {
        if (!wide(reader) || reader.organization() == null) {
            return List.of();
        }
        Set<String> readable = Set.copyOf(catalog(reader).stream().map(ReportSource::id).toList());
        return storage.inOrganization(reader.organization(), Access.READ_ONLY, s -> s.query("SELECT id, schedule_id,"
                + " report_id, period_from, period_to, generated_at, rows_count FROM app.report_run"
                + " ORDER BY generated_at DESC, id LIMIT 200").stream()
                .map(r -> new Run(r.getUuid("id"), r.getUuid("schedule_id"), r.getString("report_id"),
                        r.getInstant("period_from"), r.getInstant("period_to"), r.getInstant("generated_at"),
                        r.getLong("rows_count").intValue()))
                .filter(x -> readable.contains(x.reportId())).toList());
    }

    /** The CSV of a stored run the reader may read; also audited as an export. */
    public Optional<String> runContent(ConsolePrincipal reader, UUID id, String requestId, String address) {
        if (!wide(reader) || reader.organization() == null) {
            return Optional.empty();
        }
        storageState.refuseOrdinaryChange();
        return storage.inOrganization(reader.organization(), Access.READ_WRITE, s -> {
            Optional<Row> found = s.queryOne("SELECT report_id, content, rows_count FROM app.report_run WHERE id = ?",
                    id);
            if (found.isEmpty()) {
                return Optional.<String>empty();
            }
            Optional<ReportSource> source = source(found.get().getString("report_id"));
            if (source.isEmpty() || !may(reader, source.get())) {
                return Optional.<String>empty();
            }
            TreeMap<String, String> details = new TreeMap<>();
            details.put("report", source.get().id());
            details.put("run", id.toString());
            details.put("rows", found.get().getLong("rows_count").toString());
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, reader.actor(),
                    reader.actorName(), address, "report.exported", AuditResult.SUCCESS, "report", null,
                    source.get().title(), details));
            return Optional.of(found.get().getString("content"));
        });
    }

    // ---------------------------------------------------------------- job

    private void runSafely() {
        try {
            runJob();
        } catch (RuntimeException e) {
            LOG.warn("report schedule job failed: {}", e.getClass().getSimpleName());
        }
    }

    /** Runs the job once if due and not locked by another server; returns whether it ran. */
    public boolean runJob() {
        boolean claimed = storage.inPlatform(Access.READ_WRITE, s -> s.update("UPDATE app.job SET locked_until ="
                + " now() + ?::interval, locked_by = ?, last_started_at = now() WHERE name = ? AND next_start_at <="
                + " now() AND (locked_until IS NULL OR locked_until < now())", LOCK.toSeconds() + " seconds",
                instance, JOB) == 1);
        if (!claimed) {
            return false;
        }
        boolean failed = false;
        UUID after = null;
        while (true) {
            UUID from = after;
            List<Row> page = storage.inPlatform(Access.READ_ONLY,
                    s -> s.query("SELECT organization_id, state FROM lookup.organization_list(?, ?)", from, 200));
            for (Row r : page) {
                if (!"active".equals(r.getString("state"))) {
                    continue;
                }
                try {
                    runDue(new OrganizationId(r.getUuid("organization_id")));
                } catch (RuntimeException e) {
                    failed = true;
                    LOG.warn("report schedules of an organization failed: {}", e.getClass().getSimpleName());
                }
            }
            if (page.size() < 200) {
                break;
            }
            after = page.get(page.size() - 1).getUuid("organization_id");
        }
        String result = failed ? "failed" : "success";
        storage.inPlatform(Access.READ_WRITE, s -> s.update("UPDATE app.job SET locked_until = NULL, locked_by = NULL,"
                + " last_finished_at = now(), last_result = ?, next_start_at = now() + ?::interval WHERE name = ?"
                + " AND locked_by = ?", result, EVERY.toSeconds() + " seconds", JOB, instance));
        return true;
    }

    /** Builds and stores every due schedule of one organization; returns the number of runs stored. */
    public int runDue(OrganizationId organization) {
        List<Row> due = storage.inOrganization(organization, Access.READ_WRITE, s -> {
            s.update("DELETE FROM app.report_run WHERE generated_at < now() - ?::interval",
                    KEEP_RUNS.toDays() + " days");
            return s.query("SELECT id, report_id, frequency, period_days, created_by, created_by_name,"
                    + " array_to_string(recipients, ',') AS recipients_text FROM app.report_schedule"
                    + " WHERE next_run_at <= now() ORDER BY next_run_at, id");
        });
        int stored = 0;
        String language = due.isEmpty() ? null : language(organization);
        for (Row r : due) {
            Optional<ReportSource> source = source(r.getString("report_id"));
            UUID schedule = r.getUuid("id");
            String frequency = r.getString("frequency");
            if (source.isEmpty()) {
                advance(organization, schedule, frequency);
                continue;
            }
            Instant now = clock.instant().truncatedTo(ChronoUnit.SECONDS);
            ConsolePrincipal runner = new ConsolePrincipal(organization, r.getUuid("created_by"),
                    r.getString("created_by_name"), UUID.randomUUID(), Set.of(source.get().permission()),
                    now.plusSeconds(600), now, AccessScope.ORGANIZATION);
            Instant from = source.get().periodic() ? now.minus(r.getLong("period_days"), ChronoUnit.DAYS) : null;
            Built b = new Built(source.get(), from, source.get().periodic() ? now : null, now,
                    source.get().build(runner, from, source.get().periodic() ? now : null, language), language);
            String content = csv(b);
            if (content.length() > MAX_CONTENT) {
                content = content.substring(0, MAX_CONTENT - 60) + "\r\n\""
                        + ServerText.of(language, "(cut: the report is larger than stored)") + "\"\r\n";
            }
            String text = content;
            UUID run = UUID.randomUUID();
            List<UUID> named = ids(r.getString("recipients_text"));
            String createdBy = r.getString("created_by_name");
            storage.inOrganization(organization, Access.READ_WRITE, s -> {
                s.update("INSERT INTO app.report_run (organization_id, id, schedule_id, report_id, period_from,"
                        + " period_to, generated_at, content, rows_count) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                        organization, run, schedule, source.get().id(), b.from(), b.to(),
                        b.generatedAt(), text, b.rows());
                if (!named.isEmpty() && mailOn(s, organization)) {
                    mailRun(s, organization, schedule, run, b, createdBy, named);
                }
                return null;
            });
            advance(organization, schedule, frequency);
            stored++;
        }
        return stored;
    }

    /** D-237: queues the run's e-mail to every named user who may still get it, and audits the sending. */
    private void mailRun(StorageSession s, OrganizationId organization, UUID schedule, UUID run, Built b,
            String createdBy, List<UUID> named) {
        List<Row> receiving = eligible(s, b.source(), named);
        if (receiving.isEmpty()) {
            return;
        }
        String language = ServerText.language(s, organization);
        String day = b.generatedAt().toString().substring(0, 10);
        String title = ServerText.of(language, b.source().title());
        String subject = ServerText.of(language, "ClassGuard report: {title} ({day})",
                Map.of("title", title, "day", day));
        StringBuilder body = new StringBuilder();
        body.append(title).append("\n\n");
        if (b.from() != null) {
            body.append(ServerText.of(language, "Period: {from} to {to} (UTC)", Map.of("from",
                    b.from().toString().substring(0, 10), "to", b.to().toString().substring(0, 10)))).append('\n');
        }
        body.append(ServerText.of(language, "Built: {time}", Map.of("time", b.generatedAt()))).append('\n');
        body.append(ServerText.of(language, "Rows: {count}", Map.of("count", b.rows()))).append("\n\n");
        body.append(ServerText.of(language, "The report is attached as a CSV file. You receive it because {name}"
                + " scheduled it in ClassGuard; a user with the export permission can change the recipients on the"
                + " Reports page.", Map.of("name", createdBy))).append('\n');
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        for (Row u : receiving) {
            mail.queueReport(s, organization, u.getString("email"), subject, body.toString(), run, now);
        }
        TreeMap<String, String> details = new TreeMap<>();
        details.put("report", b.source().id());
        details.put("run", run.toString());
        details.put("recipients", Integer.toString(receiving.size()));
        details.put("skipped", Integer.toString(named.size() - receiving.size()));
        audit.recordInOrganization(s, new AuditRecord(null, ActorKind.SYSTEM, null, null, null, "report.emailed",
                AuditResult.SUCCESS, "report_schedule", schedule, b.source().title(), details));
    }

    private void advance(OrganizationId organization, UUID schedule, String frequency) {
        storage.inOrganization(organization, Access.READ_WRITE, s -> s.update("UPDATE app.report_schedule"
                + " SET next_run_at = greatest(next_run_at, now()) + ?::interval WHERE id = ?",
                "weekly".equals(frequency) ? "7 days" : "1 day", schedule));
    }

    private Schedule schedule(StorageSession s, Row r) {
        return new Schedule(r.getUuid("id"), r.getString("report_id"), r.getString("frequency"),
                r.getLong("period_days").intValue(), r.getInstant("next_run_at"), r.getInstant("created_at"),
                r.getString("created_by_name"), recipients(s, source(r.getString("report_id")).orElse(null),
                        ids(r.getString("recipients_text"))));
    }
}
