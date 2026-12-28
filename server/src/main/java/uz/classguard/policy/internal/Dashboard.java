package uz.classguard.policy.internal;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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
import uz.classguard.device.api.FleetStatistics;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;

/**
 * The dashboard (map section 14, D-209 to D-212).
 * <ul>
 * <li>Numbers by section, each shown only with its permission: devices, organization structure, online and offline,
 * security, applications ({@code device.read}); rules compliance and web filtering ({@code policy.read}). A reader
 * limited to rooms (D-186) counts only what it reaches.</li>
 * <li>Web filtering (D-210) is counted from the settings: rule sets, their lists, where they are assigned and how
 * many computers follow them; with the DNS filter's daily counts of blocked lookups of the last 7 and 30 days (D-262,
 * map 8.15). No visited or blocked site is collected.</li>
 * <li>History (D-211): the job {@code dashboard_snapshot} writes every hour the line of the day (time zone of the
 * organization's timetable) with the organization's numbers, and removes lines older than 365 days. History is for
 * whole-organization readers with {@code device.read}.</li>
 * <li>Widgets (D-209): each user chooses which of {@link #WIDGETS} to see and their order; without a choice all.</li>
 * <li>Export (D-212): a section as CSV, recorded as {@code dashboard.exported}; PDF is the printed page.</li>
 * </ul>
 */
public class Dashboard implements AutoCloseable {

    public static final List<String> WIDGETS = List.of("devices", "connections", "security", "compliance",
            "applications", "web_filtering", "organization", "history");
    public static final List<String> REPORTS = List.of("devices", "connections", "security", "applications",
            "compliance", "web_filtering", "history");
    public static final List<Integer> HISTORY_DAYS = List.of(30, 90, 365);
    static final Duration EVERY = Duration.ofHours(1);
    static final Duration LOCK = Duration.ofMinutes(10);
    static final int KEEP_DAYS = 365;
    static final String JOB = "dashboard_snapshot";
    private static final Logger LOG = LoggerFactory.getLogger(Dashboard.class);

    public record SetUse(UUID id, String name, long devices) {
    }

    public record WebFiltering(long ruleSets, long published, long archived, Map<String, Long> modes, long domains,
            long pages, Map<String, Long> assignments, long roomsWithTimetable, long lessons, long devicesWithRules,
            long devicesWithoutRules, List<SetUse> topSets, long blockedLast7Days, long blockedLast30Days) {
    }

    public record BranchRate(UUID branch, String name, long current, long total) {
    }

    public record ComplianceStats(long total, Map<String, Long> states, List<BranchRate> branches) {
    }

    public record Overview(Instant serverTime, FleetStatistics.Fleet fleet, ComplianceStats compliance,
            WebFiltering webFiltering, boolean history) {
    }

    public record Day(LocalDate day, int devices, int active, int online, int seenLastDay, int openCritical,
            int openWarning, int devicesUnwanted, int rulesCurrent, int rulesTotal) {
    }

    public record Widgets(List<String> widgets, long revision, boolean chosen) {
    }

    public sealed interface Saved {
        record Done(Widgets widgets) implements Saved {
        }

        record Conflict(long revision) implements Saved {
        }

        record Invalid(String field) implements Saved {
        }
    }

    /** One table to export: a file name part, columns and rows of texts. */
    public record Table(String name, List<String> columns, List<List<String>> rows) {
    }

    private final Storage storage;
    private final AuditLog audit;
    private final FleetStatistics fleet;
    private final EffectiveRules effective;
    private final String instance = "server-" + UUID.randomUUID();
    private final ScheduledExecutorService runner;

    /** A dashboard with the job running on its own thread every hour. */
    public static Dashboard started(Storage storage, AuditLog audit, FleetStatistics fleet, EffectiveRules effective) {
        Dashboard d = new Dashboard(storage, audit, fleet, effective, true);
        d.runner.scheduleWithFixedDelay(d::runSafely, 60, 300, TimeUnit.SECONDS);
        return d;
    }

    /** A dashboard whose job runs only when {@link #runJob()} is called (tests). */
    public Dashboard(Storage storage, AuditLog audit, FleetStatistics fleet, EffectiveRules effective) {
        this(storage, audit, fleet, effective, false);
    }

    private Dashboard(Storage storage, AuditLog audit, FleetStatistics fleet, EffectiveRules effective,
            boolean ownThread) {
        this.storage = storage;
        this.audit = audit;
        this.fleet = fleet;
        this.effective = effective;
        this.runner = ownThread ? Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "classguard-dashboard");
            thread.setDaemon(true);
            return thread;
        }) : null;
    }

    @Override
    public void close() {
        if (runner != null) {
            runner.shutdownNow();
        }
    }

    // ---------------------------------------------------------------- reading

    public Overview overview(ConsolePrincipal reader) {
        return overview(reader, FleetStatistics.Place.ALL);
    }

    /**
     * The numbers of one branch or room (map 20.2, D-250): devices count by their room; rule sets, assignments and the
     * timetable totals stay those of the whole organization, the history too.
     */
    public Overview overview(ConsolePrincipal reader, FleetStatistics.Place place) {
        OrganizationId organization = organization(reader);
        boolean devices = reader.permissions().contains("device.read");
        boolean policies = reader.permissions().contains("policy.read");
        return storage.inOrganization(organization, Access.READ_ONLY, s -> new Overview(now(s),
                devices ? fleet.fleet(s, reader, place) : null,
                policies ? compliance(s, organization, reader, place) : null,
                policies ? webFiltering(s, organization, reader, place) : null,
                devices && reader.scope().organizationWide()));
    }

    private ComplianceStats compliance(StorageSession s, OrganizationId organization, ConsolePrincipal reader,
            FleetStatistics.Place place) {
        EffectiveRules.Compliance c = effective.compliance(s, organization,
                p -> RuleLevels.reaches(reader, p) && place.holds(p.branch(), p.room()));
        Map<String, Long> states = new LinkedHashMap<>();
        for (EffectiveRules.RulesState st : EffectiveRules.RulesState.values()) {
            states.put(st.name().toLowerCase(java.util.Locale.ROOT), 0L);
        }
        Map<UUID, long[]> byBranch = new LinkedHashMap<>();
        Map<UUID, String> names = new LinkedHashMap<>();
        for (EffectiveRules.ComplianceDevice d : c.devices()) {
            states.merge(d.rules().name().toLowerCase(java.util.Locale.ROOT), 1L, Long::sum);
            if (d.branch() != null) {
                long[] v = byBranch.computeIfAbsent(d.branch(), b -> new long[2]);
                names.put(d.branch(), d.branchName());
                v[1]++;
                if (d.rules() == EffectiveRules.RulesState.CURRENT) {
                    v[0]++;
                }
            }
        }
        List<BranchRate> branches = new ArrayList<>();
        byBranch.forEach((id, v) -> branches.add(new BranchRate(id, names.get(id), v[0], v[1])));
        branches.sort(java.util.Comparator.comparing(BranchRate::name, String.CASE_INSENSITIVE_ORDER));
        return new ComplianceStats(c.devices().size(), states, List.copyOf(branches));
    }

    private WebFiltering webFiltering(StorageSession s, OrganizationId organization, ConsolePrincipal reader,
            FleetStatistics.Place place) {
        Row sets = s.queryOne("SELECT count(*) FILTER (WHERE archived_at IS NULL) AS sets,"
                + " count(*) FILTER (WHERE archived_at IS NULL AND current_version IS NOT NULL) AS published,"
                + " count(*) FILTER (WHERE archived_at IS NOT NULL) AS archived FROM app.site_rule_set")
                .orElseThrow();
        Map<String, Long> modes = new LinkedHashMap<>();
        modes.put("block", 0L);
        modes.put("allow_only", 0L);
        long domains = 0;
        long pages = 0;
        for (Row r : s.query("SELECT v.mode, cardinality(v.domains) AS domains, cardinality(v.pages) AS pages"
                + " FROM app.site_rule_set r JOIN app.site_rule_version v ON v.organization_id = r.organization_id"
                + " AND v.rule_set_id = r.id AND v.version = r.current_version WHERE r.archived_at IS NULL")) {
            modes.merge(r.getString("mode"), 1L, Long::sum);
            domains += r.getLong("domains");
            pages += r.getLong("pages");
        }
        Map<String, Long> assignments = new LinkedHashMap<>();
        Row a = s.queryOne("SELECT (SELECT count(*) FROM app.organization_site_rules) AS organization,"
                + " (SELECT count(*) FROM app.branch_site_rules) AS branch,"
                + " (SELECT count(*) FROM app.room_site_rules) AS room,"
                + " (SELECT count(*) FROM app.group_site_rules) AS grp,"
                + " (SELECT count(*) FROM app.device_site_rules) AS device,"
                + " (SELECT count(*) FROM app.room_timetable) AS timetables,"
                + " (SELECT count(*) FROM app.room_lesson) AS lessons").orElseThrow();
        assignments.put("organization", a.getLong("organization"));
        assignments.put("branch", a.getLong("branch"));
        assignments.put("room", a.getLong("room"));
        assignments.put("group", a.getLong("grp"));
        assignments.put("device", a.getLong("device"));

        EffectiveRules.Compliance c = effective.compliance(s, organization,
                p -> RuleLevels.reaches(reader, p) && place.holds(p.branch(), p.room()));
        Map<UUID, Long> follow = new LinkedHashMap<>();
        long without = 0;
        for (EffectiveRules.ComplianceDevice d : c.devices()) {
            if (d.source() == null || d.source().set() == null) {
                without++;
            } else {
                follow.merge(d.source().set().id(), 1L, Long::sum);
            }
        }
        Map<UUID, String> setNames = new LinkedHashMap<>();
        for (Row r : s.query("SELECT id, name FROM app.site_rule_set")) {
            setNames.put(r.getUuid("id"), r.getString("name"));
        }
        List<SetUse> top = follow.entrySet().stream()
                .map(e -> new SetUse(e.getKey(), setNames.getOrDefault(e.getKey(), ""), e.getValue()))
                .sorted(java.util.Comparator.comparingLong(SetUse::devices).reversed()
                        .thenComparing(SetUse::name, String.CASE_INSENSITIVE_ORDER))
                .limit(10).toList();
        long[] blocked = blocked(s, reader, place);
        return new WebFiltering(sets.getLong("sets"), sets.getLong("published"), sets.getLong("archived"), modes,
                domains, pages, assignments, a.getLong("timetables"), a.getLong("lessons"),
                c.devices().size() - without, without, top, blocked[0], blocked[1]);
    }

    /**
     * Blocked lookups of the last 7 and 30 days of the organization's time zone (D-262), counted by the room the
     * computer is in now; a limited reader counts only rooms it reaches, computers in no room only with the whole
     * organization.
     */
    private static long[] blocked(StorageSession s, ConsolePrincipal reader, FleetStatistics.Place place) {
        LocalDate today = today(s);
        long[] out = new long[2];
        for (Row r : s.query("SELECT rd.room_id, r.branch_id, sum(c.count) FILTER (WHERE c.day > ?::date) AS week,"
                + " sum(c.count) AS month FROM app.web_block_count c"
                + " LEFT JOIN app.room_device rd ON rd.organization_id = c.organization_id AND rd.device_id = c.device_id"
                + " LEFT JOIN app.room r ON r.organization_id = rd.organization_id AND r.id = rd.room_id"
                + " WHERE c.day > ?::date AND c.day <= ?::date GROUP BY rd.room_id, r.branch_id",
                today.minusDays(7).toString(), today.minusDays(30).toString(), today.toString())) {
            UUID room = r.getUuid("room_id");
            if (room == null ? !reader.scope().organizationWide() : !reader.scope().reachesRoom(room)) {
                continue;
            }
            if (!place.holds(r.getUuid("branch_id"), room)) {
                continue;
            }
            Long week = r.getLong("week");
            out[0] += week == null ? 0 : week;
            out[1] += r.getLong("month");
        }
        return out;
    }

    /** The daily lines of the last {@code days} days, oldest first; empty for a reader without the whole organization. */
    public List<Day> history(ConsolePrincipal reader, int days) {
        OrganizationId organization = organization(reader);
        if (!HISTORY_DAYS.contains(days)) {
            throw new IllegalArgumentException("days");
        }
        if (!reader.permissions().contains("device.read") || !reader.scope().organizationWide()) {
            return List.of();
        }
        return storage.inOrganization(organization, Access.READ_ONLY, s -> {
            LocalDate today = today(s);
            List<Day> out = new ArrayList<>();
            for (Row r : s.query("SELECT *, day::text AS day_text FROM app.organization_daily_statistic WHERE day > ?::date ORDER BY day",
                    today.minusDays(days).toString())) {
                out.add(day(r));
            }
            return List.copyOf(out);
        });
    }

    private static Day day(Row r) {
        return new Day(LocalDate.parse(r.getString("day_text")), r.getInteger("devices"),
                r.getInteger("active"), r.getInteger("online"), r.getInteger("seen_last_day"),
                r.getInteger("open_critical"), r.getInteger("open_warning"), r.getInteger("devices_unwanted"),
                r.getInteger("rules_current"), r.getInteger("rules_total"));
    }

    // ---------------------------------------------------------------- widgets

    public Widgets widgets(ConsolePrincipal user) {
        OrganizationId organization = member(user);
        return storage.inOrganization(organization, Access.READ_ONLY, s -> s.queryOne(
                "SELECT array_to_string(widgets, ',') AS widgets, revision FROM app.user_dashboard WHERE user_id = ?", user.actor())
                .map(r -> new Widgets(known(r.getString("widgets")), r.getLong("revision"), true))
                .orElse(new Widgets(WIDGETS, 0, false)));
    }

    public Saved saveWidgets(ConsolePrincipal user, List<String> widgets, Long revision) {
        OrganizationId organization = member(user);
        if (widgets == null || widgets.size() > WIDGETS.size() || !WIDGETS.containsAll(widgets)
                || widgets.stream().distinct().count() != widgets.size()) {
            return new Saved.Invalid("widgets");
        }
        if (revision == null || revision < 0) {
            return new Saved.Invalid("revision");
        }
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Optional<Row> row = s.queryOne("SELECT revision FROM app.user_dashboard WHERE user_id = ? FOR UPDATE",
                    user.actor());
            long current = row.map(r -> r.getLong("revision")).orElse(0L);
            if (current != revision) {
                return new Saved.Conflict(current);
            }
            String array = String.join(",", widgets);
            if (row.isEmpty()) {
                s.update("INSERT INTO app.user_dashboard (organization_id, user_id, widgets, changed_at, revision)"
                        + " VALUES (?, ?, string_to_array(?, ','), now(), 1)", organization, user.actor(), array);
            } else {
                s.update("UPDATE app.user_dashboard SET widgets = coalesce(string_to_array(?, ','), '{}'), changed_at = now(), revision = revision + 1"
                        + " WHERE user_id = ?", array, user.actor());
            }
            return new Saved.Done(new Widgets(List.copyOf(widgets), current + 1, true));
        });
    }

    private static List<String> known(String list) {
        if (list == null || list.isEmpty()) {
            return List.of();
        }
        return java.util.Arrays.stream(list.split(",")).filter(WIDGETS::contains).toList();
    }

    // ---------------------------------------------------------------- export

    /**
     * One report of {@link #REPORTS} as a table, with an audit record {@code dashboard.exported} in the same
     * transaction; empty when the reader may not see it.
     */
    public Optional<Table> export(ConsolePrincipal reader, String report, int days, String requestId, String address) {
        return export(reader, report, days, FleetStatistics.Place.ALL, requestId, address);
    }

    /** As {@link #export(ConsolePrincipal, String, int, String, String)} for one branch or room (D-250). */
    public Optional<Table> export(ConsolePrincipal reader, String report, int days, FleetStatistics.Place place,
            String requestId, String address) {
        OrganizationId organization = organization(reader);
        if (!REPORTS.contains(report)) {
            throw new IllegalArgumentException("report");
        }
        boolean policy = report.equals("compliance") || report.equals("web_filtering");
        if (!reader.permissions().contains(policy ? "policy.read" : "device.read")
                || (report.equals("history") && !reader.scope().organizationWide())) {
            return Optional.empty();
        }
        List<Day> history = report.equals("history") ? history(reader, days) : List.of();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Table t = table(s, organization, reader, report, history, place);
            TreeMap<String, String> details = new TreeMap<>();
            details.put("report", report);
            details.put("rows", Integer.toString(t.rows().size()));
            if (report.equals("history")) {
                details.put("days", Integer.toString(days));
            }
            if (place.branch() != null) {
                details.put("branch_id", place.branch().toString());
            }
            if (place.room() != null) {
                details.put("room_id", place.room().toString());
            }
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, reader.actor(),
                    reader.actorName(), address, "dashboard.exported", AuditResult.SUCCESS, "dashboard", null, null,
                    details));
            return Optional.of(t);
        });
    }

    private Table table(StorageSession s, OrganizationId organization, ConsolePrincipal reader, String report,
            List<Day> history, FleetStatistics.Place place) {
        List<List<String>> rows = new ArrayList<>();
        switch (report) {
            case "devices" -> {
                FleetStatistics.Devices d = fleet.fleet(s, reader, place).devices();
                rows.add(List.of("total", "", Long.toString(d.total())));
                d.byState().forEach((k, v) -> rows.add(List.of("state", k, Long.toString(v))));
                d.byOs().forEach((k, v) -> rows.add(List.of("system", k, Long.toString(v))));
                d.byOwnership().forEach((k, v) -> rows.add(List.of("ownership", k, Long.toString(v))));
                d.agentVersions().forEach(c -> rows.add(List.of("agent version", c.name(), Long.toString(c.devices()))));
                FleetStatistics.Structure st = fleet.fleet(s, reader, place).structure();
                rows.add(List.of("structure", "branches", Long.toString(st.branches())));
                rows.add(List.of("structure", "rooms", Long.toString(st.rooms())));
                rows.add(List.of("structure", "departments", Long.toString(st.departments())));
                rows.add(List.of("structure", "groups", Long.toString(st.groups())));
                rows.add(List.of("structure", "devices without room", Long.toString(st.devicesWithoutRoom())));
                return new Table("devices", List.of("Measure", "Value", "Devices"), rows);
            }
            case "connections" -> {
                FleetStatistics.Connections c = fleet.fleet(s, reader, place).connections();
                rows.add(List.of("online", Long.toString(c.online())));
                rows.add(List.of("offline", Long.toString(c.offline())));
                rows.add(List.of("never connected", Long.toString(c.neverConnected())));
                rows.add(List.of("seen in the last 24 hours", Long.toString(c.seenLast24Hours())));
                rows.add(List.of("seen in the last 7 days", Long.toString(c.seenLast7Days())));
                return new Table("connections", List.of("Measure", "Devices"), rows);
            }
            case "security" -> {
                FleetStatistics.Security x = fleet.fleet(s, reader, place).security();
                rows.add(List.of("suspected copies", "", Long.toString(x.suspectedCopies())));
                rows.add(List.of("open alerts", "critical", Long.toString(x.openCritical())));
                rows.add(List.of("open alerts", "warning", Long.toString(x.openWarning())));
                x.openAlertsByKind().forEach((k, v) -> rows.add(List.of("open alerts by kind", k, Long.toString(v))));
                x.keyProtection().forEach((k, v) -> rows.add(List.of("key protection", k, Long.toString(v))));
                rows.add(List.of("revoked in the last 30 days", "", Long.toString(x.revokedLast30Days())));
                rows.add(List.of("devices with unwanted software", "", Long.toString(x.devicesWithUnwanted())));
                return new Table("security", List.of("Measure", "Value", "Count"), rows);
            }
            case "applications" -> {
                FleetStatistics.Applications x = fleet.fleet(s, reader, place).applications();
                rows.add(List.of("devices with inventory", "", Long.toString(x.devicesWithInventory())));
                rows.add(List.of("different programs", "", Long.toString(x.distinctPrograms())));
                x.topPrograms().forEach(c -> rows.add(List.of("program", c.name(), Long.toString(c.devices()))));
                rows.add(List.of("unwanted patterns", "", Long.toString(x.unwantedPatterns())));
                x.topUnwanted().forEach(c -> rows.add(List.of("unwanted pattern", c.name(), Long.toString(c.devices()))));
                return new Table("applications", List.of("Measure", "Name", "Devices"), rows);
            }
            case "compliance" -> {
                ComplianceStats c = compliance(s, organization, reader, place);
                rows.add(List.of("all", "total", Long.toString(c.total())));
                c.states().forEach((k, v) -> rows.add(List.of("all", k, Long.toString(v))));
                c.branches().forEach(b -> {
                    rows.add(List.of(b.name(), "current", Long.toString(b.current())));
                    rows.add(List.of(b.name(), "total", Long.toString(b.total())));
                });
                return new Table("compliance", List.of("Branch", "Rules", "Devices"), rows);
            }
            case "web_filtering" -> {
                WebFiltering w = webFiltering(s, organization, reader, place);
                rows.add(List.of("rule sets", "", Long.toString(w.ruleSets())));
                rows.add(List.of("published rule sets", "", Long.toString(w.published())));
                rows.add(List.of("archived rule sets", "", Long.toString(w.archived())));
                w.modes().forEach((k, v) -> rows.add(List.of("mode", k, Long.toString(v))));
                rows.add(List.of("sites in published lists", "", Long.toString(w.domains())));
                rows.add(List.of("pages in published lists", "", Long.toString(w.pages())));
                w.assignments().forEach((k, v) -> rows.add(List.of("assigned at level", k, Long.toString(v))));
                rows.add(List.of("rooms with a timetable", "", Long.toString(w.roomsWithTimetable())));
                rows.add(List.of("lessons", "", Long.toString(w.lessons())));
                rows.add(List.of("devices with rules", "", Long.toString(w.devicesWithRules())));
                rows.add(List.of("devices without rules", "", Long.toString(w.devicesWithoutRules())));
                w.topSets().forEach(u -> rows.add(List.of("devices following", u.name(), Long.toString(u.devices()))));
                rows.add(List.of("blocked lookups", "last 7 days", Long.toString(w.blockedLast7Days())));
                rows.add(List.of("blocked lookups", "last 30 days", Long.toString(w.blockedLast30Days())));
                return new Table("web-filtering", List.of("Measure", "Name", "Value"), rows);
            }
            default -> {
                for (Day d : history) {
                    rows.add(List.of(d.day().toString(), Integer.toString(d.devices()), Integer.toString(d.active()),
                            Integer.toString(d.online()), Integer.toString(d.seenLastDay()),
                            Integer.toString(d.openCritical()), Integer.toString(d.openWarning()),
                            Integer.toString(d.devicesUnwanted()), Integer.toString(d.rulesCurrent()),
                            Integer.toString(d.rulesTotal())));
                }
                return new Table("history", List.of("Day", "Devices", "Active", "Online at the snapshot",
                        "Seen in 24 hours", "Open critical alerts", "Open warnings", "Devices with unwanted software",
                        "Current rules", "Devices with rules"), rows);
            }
        }
    }

    // ---------------------------------------------------------------- job

    private void runSafely() {
        try {
            runJob();
        } catch (RuntimeException e) {
            LOG.warn("dashboard snapshot failed: {}", e.getClass().getSimpleName());
        }
    }

    /** Runs the job once if it is due and not locked by another server; returns whether it ran. */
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
                    snapshot(new OrganizationId(r.getUuid("organization_id")));
                } catch (RuntimeException e) {
                    failed = true;
                    LOG.warn("dashboard snapshot of an organization failed: {}", e.getClass().getSimpleName());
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

    /** Writes the line of today for one organization and removes lines older than {@link #KEEP_DAYS}. */
    public Day snapshot(OrganizationId organization) {
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            LocalDate today = today(s);
            FleetStatistics.Daily d = fleet.daily(s);
            EffectiveRules.Compliance c = effective.compliance(s, organization, p -> true);
            int current = (int) c.devices().stream().filter(x -> x.rules() == EffectiveRules.RulesState.CURRENT).count();
            s.update("INSERT INTO app.organization_daily_statistic AS t (organization_id, day, devices, active, online,"
                    + " seen_last_day, open_critical, open_warning, devices_unwanted, rules_current, rules_total,"
                    + " recorded_at) VALUES (?, ?::date, ?, ?, ?, ?, ?, ?, ?, ?, ?, now())"
                    + " ON CONFLICT (organization_id, day) DO UPDATE SET devices = excluded.devices,"
                    + " active = excluded.active, online = excluded.online, seen_last_day = excluded.seen_last_day,"
                    + " open_critical = excluded.open_critical, open_warning = excluded.open_warning,"
                    + " devices_unwanted = excluded.devices_unwanted, rules_current = excluded.rules_current,"
                    + " rules_total = excluded.rules_total, recorded_at = excluded.recorded_at",
                    organization, today.toString(), (int) d.devices(), (int) d.active(), (int) d.online(),
                    (int) d.seenLast24Hours(), (int) d.openCritical(), (int) d.openWarning(),
                    (int) d.devicesWithUnwanted(), current, c.devices().size());
            s.update("DELETE FROM app.organization_daily_statistic WHERE day <= ?::date",
                    today.minusDays(KEEP_DAYS).toString());
            return day(s.queryOne("SELECT *, day::text AS day_text FROM app.organization_daily_statistic WHERE day = ?::date",
                    today.toString()).orElseThrow());
        });
    }

    // ---------------------------------------------------------------- helpers

    private static LocalDate today(StorageSession s) {
        String zone = s.queryOne("SELECT time_zone FROM app.timetable_setting").map(r -> r.getString("time_zone"))
                .orElse(Timetables.DEFAULT_ZONE);
        return now(s).atZone(ZoneId.of(zone)).toLocalDate();
    }

    private static Instant now(StorageSession s) {
        return s.queryOne("SELECT now() AS now").map(r -> r.getInstant("now"))
                .orElseThrow(() -> new IllegalStateException("dashboard: no database time"));
    }

    private static OrganizationId organization(ConsolePrincipal p) {
        if (p == null || p.organization() == null) {
            throw new IllegalStateException("dashboard: not a user of an organization");
        }
        return p.organization();
    }

    private static OrganizationId member(ConsolePrincipal p) {
        return organization(p);
    }
}
