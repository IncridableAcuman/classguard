package uz.classguard.device.internal;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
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
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.ServerText;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.ServiceState;
import uz.classguard.platform.api.StorageSession;
import uz.classguard.platform.api.UserNotices;

/**
 * Alerts on devices (map section 12: MON-03, NOT-01 inside the console).
 * <ul>
 * <li>The job {@code alert_check} (every minute, ADR-013; one server at a time through the lock in {@code app.job})
 * checks each active organization with the application account: an alert opens when a D-202 health rule starts to
 * hold for an active device, or the device is a suspected copy; it closes when the rule no longer holds (also when
 * the device is no longer active). One open alert per device and kind; its level follows the rule. Kinds the
 * organization turned off are neither opened nor kept open. Closed alerts older than {@link #KEEP_CLOSED} are
 * removed.</li>
 * <li>For {@link #START_GRACE} after the server starts, "offline" and "no metrics" alerts are not opened: devices
 * need time to report again after an outage (FR-MON-002/4).</li>
 * <li>Reading needs {@code device.read} and shows only devices the reader reaches (D-186). Acknowledging needs
 * {@code device.manage} and is audited; it marks the alert as handled for everybody, it does not close it. The
 * organization's kinds need {@code policy.manage}. A user's muted kinds only leave those alerts out of the user's
 * count of new alerts.</li>
 * <li>E-mail (map 12.7, D-225): when the organization's e-mail is on, each check sends one e-mail per user who
 * turned e-mail on, listing the alerts opened in that check on devices the user reaches, of kinds the user did not
 * mute ({@link AlertMail}).</li>
 * <li>Escalation (map 12.10, D-226): an open alert nobody acknowledged for the organization's delay (30 minutes by
 * default, 5 to 1440, 0 = off) is marked escalated once; every active owner gets one notice in the console per check
 * and, when e-mail is on, one e-mail listing the escalated alerts.</li>
 * <li>Room alerts (map 22.3, 22.5, D-283): the same check opens and closes the alerts of rooms ({@link RoomAlerts})
 * and e-mails the new ones.</li>
 * </ul>
 */
public class DeviceAlerts implements AutoCloseable {

    public static final List<String> KINDS = List.of("offline_long", "metrics_missing", "agent_restarts",
            "rules_failing", "disk_low", "cpu_high", "memory_high", "suspected_copy", "disk_health", "battery_worn");
    static final Duration KEEP_CLOSED = Duration.ofDays(90);
    static final Duration START_GRACE = Duration.ofMinutes(10);
    static final Duration EVERY = Duration.ofMinutes(1);
    static final Duration LOCK = Duration.ofMinutes(5);
    static final int MAX_LISTED = 500;
    static final String JOB = "alert_check";

    private static final Logger LOG = LoggerFactory.getLogger(DeviceAlerts.class);

    public record Alert(UUID id, UUID deviceId, String deviceName, String kind, String level, Instant openedAt,
            Instant seenAt, Instant closedAt, Instant acknowledgedAt, String acknowledgedByName, Instant escalatedAt) {
    }

    /** Alerts of one view and the number of open, unacknowledged, not muted alerts of the reader. */
    public record Listing(List<Alert> items, int fresh) {
    }

    public record Settings(List<String> disabledKinds, int escalateAfterMinutes, long revision) {
    }

    /** A user's choices: muted kinds, e-mail on, and whether the organization sends e-mail at all. */
    public record Preferences(List<String> mutedKinds, boolean email, boolean emailAvailable) {
    }

    static final int DEFAULT_ESCALATION = 30;
    static final int MAX_LISTED_IN_MAIL = 20;

    /** What one check of an organization changed. */
    public record Checked(int opened, int closed, int escalated) {
    }

    public sealed interface Result {
        record Done() implements Result {
        }

        record SettingsDone(Settings settings) implements Result {
        }

        record NotFound() implements Result {
        }

        record AlreadyClosed() implements Result {
        }

        record OldRevision() implements Result {
        }

        record Invalid(String field) implements Result {
        }
    }

    private final Storage storage;
    private final AuditLog audit;
    private final AuditStorageState storageState;
    private final Clock clock;
    private final Instant started;
    private final String instance = "server-" + UUID.randomUUID();
    private final ScheduledExecutorService runner;
    private final UserNotices notices;
    private final AlertMail mail;
    private final ServiceState services;

    /** Alerts with the job running on its own thread every minute. */
    public static DeviceAlerts started(Storage storage, AuditLog audit, AuditStorageState storageState,
            UserNotices notices, AlertMail mail, ServiceState services, Clock clock) {
        DeviceAlerts alerts = new DeviceAlerts(storage, audit, storageState, notices, mail, services, clock, true);
        alerts.runner.scheduleWithFixedDelay(alerts::runSafely, EVERY.toSeconds(), EVERY.toSeconds(),
                TimeUnit.SECONDS);
        return alerts;
    }

    /** Alerts whose job runs only when {@link #runJob()} is called (tests); no notices, no delivery. */
    public DeviceAlerts(Storage storage, AuditLog audit, AuditStorageState storageState, Clock clock) {
        this(storage, audit, storageState, (s, o, u, k, d, n) -> { }, null, ServiceState.NONE, clock, false);
    }

    /** Alerts whose job runs only when {@link #runJob()} is called (tests). */
    DeviceAlerts(Storage storage, AuditLog audit, AuditStorageState storageState, UserNotices notices,
            AlertMail mail, ServiceState services, Clock clock) {
        this(storage, audit, storageState, notices, mail, services, clock, false);
    }

    private DeviceAlerts(Storage storage, AuditLog audit, AuditStorageState storageState, UserNotices notices,
            AlertMail mail, ServiceState services, Clock clock, boolean ownThread) {
        this.notices = notices;
        this.services = services;
        this.mail = mail;
        this.storage = storage;
        this.audit = audit;
        this.storageState = storageState;
        this.clock = clock;
        this.started = clock.instant();
        this.runner = ownThread ? Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "classguard-alerts");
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

    // ---------------------------------------------------------------- job

    private void runSafely() {
        try {
            runJob();
        } catch (RuntimeException e) {
            LOG.warn("alert check failed: {}", e.getClass().getSimpleName());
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
                OrganizationId organization = new OrganizationId(r.getUuid("organization_id"));
                try {
                    check(organization);
                } catch (RuntimeException e) {
                    failed = true;
                    LOG.warn("alert check of an organization failed: {}", e.getClass().getSimpleName());
                }
                // Map 18.11 (D-224): the operator may turn alert e-mail off for an organization.
                if (mail != null && services.enabled(organization, "email_alerts")) {
                    try {
                        mail.deliver(organization);
                    } catch (RuntimeException e) {
                        failed = true;
                        LOG.warn("alert e-mail of an organization failed: {}", e.getClass().getSimpleName());
                    }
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

    /** Opens, updates and closes the alerts of one organization. */
    public Checked check(OrganizationId organization) {
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Instant now = s.queryOne("SELECT now() AS now").map(r -> r.getInstant("now"))
                    .orElseThrow(() -> new IllegalStateException("alerts: no database time"));
            Settings settings = settings(s);
            Set<String> disabled = new LinkedHashSet<>(settings.disabledKinds());
            boolean grace = now.isBefore(started.plus(START_GRACE));
            Map<String, String> wanted = new HashMap<>(); // device|kind -> level
            for (Map.Entry<UUID, List<DeviceMetrics.Issue>> e : DeviceMetrics.healthOfAll(s, now).entrySet()) {
                for (DeviceMetrics.Issue issue : e.getValue()) {
                    wanted.put(e.getKey() + "|" + issue.kind(), issue.level());
                }
            }
            for (Row r : s.query("SELECT id FROM app.device WHERE state = 'active' AND suspected_copy")) {
                wanted.put(r.getUuid("id") + "|suspected_copy", "critical");
            }
            wanted.keySet().removeIf(k -> disabled.contains(k.substring(k.indexOf('|') + 1)));
            int opened = 0;
            int closed = 0;
            List<Opened> fresh = new ArrayList<>();
            Map<String, Row> open = new HashMap<>();
            for (Row r : s.query("SELECT id, device_id, kind, level FROM app.device_alert WHERE closed_at IS NULL")) {
                open.put(r.getUuid("device_id") + "|" + r.getString("kind"), r);
            }
            for (Map.Entry<String, Row> e : open.entrySet()) {
                String level = wanted.get(e.getKey());
                if (level == null) {
                    s.update("UPDATE app.device_alert SET closed_at = ?, seen_at = greatest(seen_at, ?) WHERE id = ?",
                            now, now, e.getValue().getUuid("id"));
                    closed++;
                } else {
                    s.update("UPDATE app.device_alert SET seen_at = ?, level = ? WHERE id = ?", now, level,
                            e.getValue().getUuid("id"));
                }
            }
            for (Map.Entry<String, String> e : wanted.entrySet()) {
                if (open.containsKey(e.getKey())) {
                    continue;
                }
                String kind = e.getKey().substring(e.getKey().indexOf('|') + 1);
                if (grace && ("offline_long".equals(kind) || "metrics_missing".equals(kind))) {
                    continue;
                }
                UUID device = UUID.fromString(e.getKey().substring(0, e.getKey().indexOf('|')));
                s.update("INSERT INTO app.device_alert (organization_id, id, device_id, kind, level, opened_at,"
                        + " seen_at) VALUES (?, ?, ?, ?, ?, ?, ?)", organization, UUID.randomUUID(), device, kind,
                        e.getValue(), now, now);
                s.update("INSERT INTO app.device_event (organization_id, id, device_id, occurred_at, type, summary)"
                        + " VALUES (?, ?, ?, ?, ?, ?)", organization, UUID.randomUUID(), device, now, "alert_opened",
                        "Alert: " + label(kind) + ".");
                fresh.add(new Opened(device, kind, e.getValue()));
                opened++;
            }
            boolean email = AlertMail.enabled(s) && services.enabled(organization, "email_alerts");
            if (email && !fresh.isEmpty()) {
                mailOpened(s, organization, fresh, now);
            }
            List<RoomAlerts.Opened> rooms = RoomAlerts.check(s, organization, now);
            if (email) {
                RoomAlerts.mail(s, organization, rooms, now);
            }
            int escalated = settings.escalateAfterMinutes() > 0
                    ? escalate(s, organization, settings.escalateAfterMinutes(), email, now) : 0;
            s.update("DELETE FROM app.device_alert WHERE closed_at < ?", now.minus(KEEP_CLOSED));
            return new Checked(opened, closed, escalated);
        });
    }

    private record Opened(UUID device, String kind, String level) {
    }

    /** One e-mail per user with e-mail on, listing the opened alerts the user reaches and did not mute (D-225). */
    private static void mailOpened(StorageSession s, OrganizationId organization, List<Opened> fresh, Instant now) {
        Map<UUID, String> names = names(s, fresh.stream().map(Opened::device).distinct().toList());
        String language = ServerText.language(s, organization);
        for (Row u : s.query("SELECT u.id, u.email, u.scope, array_to_string(p.muted_kinds, ',') AS muted"
                + " FROM app.user_account u JOIN app.user_alert_preference p ON p.organization_id = u.organization_id"
                + " AND p.user_id = u.id LEFT JOIN app.custom_role c ON c.organization_id = u.organization_id"
                + " AND c.id = u.custom_role_id WHERE u.state = 'active' AND p.email AND (u.role <> 'custom'"
                + " OR c.permissions && ARRAY['device.read', 'device.enroll', 'device.manage', 'group.manage'])"
                + " ORDER BY u.id")) {
            Set<String> muted = new LinkedHashSet<>(split(u.getString("muted")));
            Set<UUID> reach = null;
            if ("limited".equals(u.getString("scope"))) {
                reach = new LinkedHashSet<>();
                for (Row r : s.query("SELECT rd.device_id FROM app.room_device rd JOIN app.user_room_scope us"
                        + " ON us.organization_id = rd.organization_id AND us.room_id = rd.room_id"
                        + " WHERE us.user_id = ?", u.getUuid("id"))) {
                    reach.add(r.getUuid("device_id"));
                }
            }
            List<String> lines = new ArrayList<>();
            for (Opened o : fresh) {
                if (!muted.contains(o.kind()) && (reach == null || reach.contains(o.device()))) {
                    lines.add(line(names.get(o.device()), o.kind(), o.level(), language));
                }
            }
            if (lines.isEmpty()) {
                continue;
            }
            String subject = lines.size() == 1 ? ServerText.of(language, "ClassGuard alert: {line}",
                    Map.of("line", lines.get(0)))
                    : ServerText.of(language, "ClassGuard: {count} new alerts", Map.of("count", lines.size()));
            AlertMail.queue(s, organization, "alert_opened", u.getString("email"), subject,
                    body(ServerText.of(language, "New alerts on computers you look after:"), lines,
                            ServerText.of(language, "You get this e-mail because you turned on alert e-mails in the"
                                    + " ClassGuard console (Alerts page, My notifications)."), language), now);
        }
    }

    /** Marks long unacknowledged open alerts escalated and tells the active owners once (D-226). */
    private int escalate(StorageSession s, OrganizationId organization, int minutes, boolean email, Instant now) {
        List<Row> due = s.query("SELECT a.id, a.device_id, a.kind, a.level FROM app.device_alert a"
                + " WHERE a.closed_at IS NULL AND a.acknowledged_at IS NULL AND a.escalated_at IS NULL"
                + " AND a.opened_at <= ? ORDER BY a.opened_at, a.id", now.minus(Duration.ofMinutes(minutes)));
        if (due.isEmpty()) {
            return 0;
        }
        Map<UUID, String> names = names(s, due.stream().map(r -> r.getUuid("device_id")).distinct().toList());
        String language = ServerText.language(s, organization);
        List<String> lines = new ArrayList<>();
        for (Row r : due) {
            s.update("UPDATE app.device_alert SET escalated_at = ? WHERE id = ?", now, r.getUuid("id"));
            lines.add(line(names.get(r.getUuid("device_id")), r.getString("kind"), r.getString("level"), language));
        }
        List<Row> owners = s.query("SELECT id, email FROM app.user_account WHERE role = 'owner' AND state = 'active'"
                + " ORDER BY id");
        Map<String, String> details = new TreeMap<>();
        details.put("count", Integer.toString(due.size()));
        details.put("minutes", Integer.toString(minutes));
        details.put("device", cut(names.get(due.get(0).getUuid("device_id")), 100));
        details.put("problem", label(due.get(0).getString("kind")));
        notices.add(s, organization, owners.stream().map(r -> r.getUuid("id")).toList(), "alert_escalated", details,
                now);
        if (email) {
            Map<String, Object> values = Map.of("count", due.size(), "minutes", minutes);
            String subject = due.size() == 1
                    ? ServerText.of(language, "ClassGuard: alert not handled for {minutes} minutes", values)
                    : ServerText.of(language, "ClassGuard: {count} alerts not handled for {minutes} minutes", values);
            String body = body(ServerText.of(language, "Nobody acknowledged these alerts for {minutes} minutes:",
                    values), lines, ServerText.of(language, "You get this e-mail as an owner of the organization."
                            + " Acknowledge the alerts on the Alerts page of the ClassGuard console."), language);
            for (Row o : owners) {
                AlertMail.queue(s, organization, "alert_escalated", o.getString("email"), subject, body, now);
            }
        }
        return due.size();
    }

    private static Map<UUID, String> names(StorageSession s, List<UUID> devices) {
        Map<UUID, String> names = new HashMap<>();
        for (int from = 0; from < devices.size(); from += DeviceSql.IN_LIST) {
            List<UUID> part = devices.subList(from, Math.min(devices.size(), from + DeviceSql.IN_LIST));
            for (Row r : s.query("SELECT id, name FROM app.device WHERE id IN (" + DeviceSql.placeholders(part.size())
                    + ")", part.toArray())) {
                names.put(r.getUuid("id"), r.getString("name"));
            }
        }
        return names;
    }

    static String line(String device, String kind, String level, String language) {
        return lineOf(device == null ? ServerText.of(language, "unknown computer") : device, label(kind, language),
                level, language);
    }

    /** A line of an alert e-mail: the computer or room, the problem and whether it is critical. */
    static String lineOf(String place, String problem, String level, String language) {
        Map<String, String> values = Map.of("device", cut(place, 100), "problem", problem);
        return "critical".equals(level) ? ServerText.of(language, "{device}: {problem} (critical)", values)
                : ServerText.of(language, "{device}: {problem}", values);
    }

    static String body(String head, List<String> lines, String foot, String language) {
        StringBuilder out = new StringBuilder(head).append("\n\n");
        for (int i = 0; i < lines.size() && i < MAX_LISTED_IN_MAIL; i++) {
            out.append("- ").append(lines.get(i)).append('\n');
        }
        if (lines.size() > MAX_LISTED_IN_MAIL) {
            out.append("- ").append(ServerText.of(language, "and {count} more",
                    Map.of("count", lines.size() - MAX_LISTED_IN_MAIL))).append('\n');
        }
        return out.append('\n').append(foot).append('\n').toString();
    }

    private static String cut(String text, int max) {
        String flat = text == null ? "" : text.replaceAll("\\p{Cntrl}", " ");
        return flat.length() > max ? flat.substring(0, max) : flat;
    }

    /** Text of a kind in the device history (English, as the history and audit keep it). */
    static String label(String kind) {
        return label(kind, "en");
    }

    /** Text of a kind in the organization's language (D-236): e-mails and reports. */
    static String label(String kind, String language) {
        return switch (kind) {
            case "offline_long" -> ServerText.of(language, "offline for more than 24 hours");
            case "metrics_missing" -> ServerText.of(language, "online but sends no metrics");
            case "agent_restarts" -> ServerText.of(language, "the agent started three times or more in 24 hours");
            case "rules_failing" -> ServerText.of(language, "the website rules cannot be applied");
            case "disk_low" -> ServerText.of(language, "the system disk is almost full");
            case "cpu_high" -> ServerText.of(language, "the processor is above 90 % for 15 minutes");
            case "memory_high" -> ServerText.of(language, "memory is above 90 % for 15 minutes");
            case "suspected_copy" -> ServerText.of(language, "the device looks like a copy of another one");
            case "disk_health" -> ServerText.of(language, "a disk reports a problem (SMART)");
            case "battery_worn" -> ServerText.of(language, "the battery holds less than half of its design capacity");
            default -> kind;
        };
    }

    // ---------------------------------------------------------------- reading and changing

    /** Open or closed alerts ({@code state} open or closed) of reached devices, newest first. */
    public Listing list(ConsolePrincipal reader, String state) {
        OrganizationId organization = organization(reader, "device.read");
        boolean closed = "closed".equals(state);
        return storage.inOrganization(organization, Access.READ_ONLY, s -> {
            String reach = DeviceScope.limited(reader) ? DeviceScope.IN_REACH : "";
            List<Object> parameters = new ArrayList<>();
            if (!reach.isEmpty()) {
                parameters.add(reader.actor());
            }
            List<Alert> items = s.query("SELECT a.id, a.device_id, d.name, a.kind, a.level, a.opened_at, a.seen_at,"
                    + " a.closed_at, a.acknowledged_at, a.acknowledged_by_name, a.escalated_at FROM app.device_alert a"
                    + " JOIN app.device d ON d.organization_id = a.organization_id AND d.id = a.device_id"
                    + " WHERE a.closed_at IS " + (closed ? "NOT NULL" : "NULL") + reach
                    + " ORDER BY " + (closed ? "a.closed_at" : "a.opened_at") + " DESC, a.id LIMIT " + MAX_LISTED,
                    parameters.toArray()).stream().map(DeviceAlerts::alert).toList();
            Set<String> muted = new LinkedHashSet<>(muted(s, reader.actor()));
            List<Object> countParameters = new ArrayList<>(parameters);
            int fresh = s.query("SELECT a.kind FROM app.device_alert a JOIN app.device d"
                    + " ON d.organization_id = a.organization_id AND d.id = a.device_id"
                    + " WHERE a.closed_at IS NULL AND a.acknowledged_at IS NULL" + reach, countParameters.toArray())
                    .stream().filter(r -> !muted.contains(r.getString("kind"))).toList().size();
            return new Listing(items, fresh);
        });
    }

    public Result acknowledge(ConsolePrincipal admin, UUID id, String requestId, String address) {
        OrganizationId organization = organization(admin, "device.manage");
        storageState.refuseOrdinaryChange();
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Optional<Row> found = s.queryOne("SELECT a.device_id, a.kind, a.closed_at, a.acknowledged_at, d.name"
                    + " FROM app.device_alert a JOIN app.device d ON d.organization_id = a.organization_id"
                    + " AND d.id = a.device_id WHERE a.id = ?", id);
            if (found.isEmpty() || !DeviceScope.reaches(s, admin, found.get().getUuid("device_id"))) {
                return new Result.NotFound();
            }
            if (found.get().getInstant("closed_at") != null) {
                return new Result.AlreadyClosed();
            }
            if (found.get().getInstant("acknowledged_at") != null) {
                return new Result.Done();
            }
            String by = admin.actorName() == null || admin.actorName().isBlank() ? "unknown"
                    : admin.actorName().length() > 200 ? admin.actorName().substring(0, 200) : admin.actorName();
            s.update("UPDATE app.device_alert SET acknowledged_at = greatest(?, opened_at), acknowledged_by_name = ?"
                    + " WHERE id = ?", now, by, id);
            TreeMap<String, String> details = new TreeMap<>();
            details.put("kind", found.get().getString("kind"));
            details.put("device", found.get().getUuid("device_id").toString());
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, admin.actor(),
                    admin.actorName(), address, "alert.acknowledged", AuditResult.SUCCESS, "device_alert", id,
                    found.get().getString("name"), details));
            return new Result.Done();
        });
    }

    public Settings settings(ConsolePrincipal reader) {
        OrganizationId organization = organization(reader, "device.read");
        return storage.inOrganization(organization, Access.READ_ONLY, DeviceAlerts::settings);
    }

    private static Settings settings(StorageSession s) {
        return s.queryOne("SELECT array_to_string(disabled_kinds, ',') AS kinds, escalate_after_minutes, revision"
                + " FROM app.alert_setting").map(r -> new Settings(split(r.getString("kinds")),
                        r.getInteger("escalate_after_minutes"), r.getLong("revision")))
                .orElse(new Settings(List.of(), DEFAULT_ESCALATION, 0));
    }

    /**
     * Replaces the kinds the organization does not want raised and the escalation delay ({@code null} keeps it);
     * {@code revision} 0 while none were set.
     */
    public Result changeSettings(ConsolePrincipal admin, List<String> disabledKinds, Integer escalateAfterMinutes,
            Long revision, String requestId, String address) {
        OrganizationId organization = organization(admin, "policy.manage");
        List<String> kinds = kinds(disabledKinds);
        if (kinds == null) {
            return new Result.Invalid("disabledKinds");
        }
        if (revision == null || revision < 0) {
            return new Result.Invalid("revision");
        }
        if (escalateAfterMinutes != null && escalateAfterMinutes != 0
                && (escalateAfterMinutes < 5 || escalateAfterMinutes > 1440)) {
            return new Result.Invalid("escalateAfterMinutes");
        }
        storageState.refuseOrdinaryChange();
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Settings current = settings(s);
            if (current.revision() != revision) {
                return new Result.OldRevision();
            }
            String list = String.join(",", kinds);
            int minutes = escalateAfterMinutes == null ? current.escalateAfterMinutes() : escalateAfterMinutes;
            if (current.revision() == 0) {
                s.update("INSERT INTO app.alert_setting (organization_id, disabled_kinds, escalate_after_minutes,"
                        + " changed_at, revision) VALUES (?, string_to_array(?, ','), ?, ?, 1)", organization, list,
                        minutes, now);
            } else {
                s.update("UPDATE app.alert_setting SET disabled_kinds = string_to_array(?, ','),"
                        + " escalate_after_minutes = ?, changed_at = ?, revision = revision + 1", list, minutes, now);
            }
            TreeMap<String, String> details = new TreeMap<>();
            details.put("disabled_kinds", kinds.isEmpty() ? "none" : list);
            details.put("escalate_after_minutes", Integer.toString(minutes));
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, admin.actor(),
                    admin.actorName(), address, "alert.settings_changed", AuditResult.SUCCESS, "organization",
                    organization.value(), null, details));
            return new Result.SettingsDone(new Settings(kinds, minutes, current.revision() + 1));
        });
    }

    /** The kinds the reader does not want counted as new (nor e-mailed), and whether e-mail is on. */
    public Preferences preferences(ConsolePrincipal reader) {
        OrganizationId organization = organization(reader, "device.read");
        return storage.inOrganization(organization, Access.READ_ONLY, s -> new Preferences(muted(s, reader.actor()),
                s.queryOne("SELECT email FROM app.user_alert_preference WHERE user_id = ?", reader.actor())
                        .map(r -> r.getBoolean("email")).orElse(false),
                AlertMail.enabled(s) && services.enabled(organization, "email_alerts")));
    }

    /** Replaces the muted kinds; {@code email} null keeps the e-mail choice. */
    public Result changePreferences(ConsolePrincipal reader, List<String> mutedKinds, Boolean email) {
        OrganizationId organization = organization(reader, "device.read");
        List<String> kinds = kinds(mutedKinds);
        if (kinds == null) {
            return new Result.Invalid("mutedKinds");
        }
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            String list = String.join(",", kinds);
            if (s.update("UPDATE app.user_alert_preference SET muted_kinds = string_to_array(?, ','),"
                    + " email = coalesce(?::boolean, email) WHERE user_id = ?", list, email, reader.actor()) == 0) {
                s.update("INSERT INTO app.user_alert_preference (organization_id, user_id, muted_kinds, email)"
                        + " VALUES (?, ?, string_to_array(?, ','), ?)", organization, reader.actor(), list,
                        email != null && email);
            }
            return new Result.Done();
        });
    }

    private static List<String> muted(StorageSession s, UUID user) {
        return s.queryOne("SELECT array_to_string(muted_kinds, ',') AS kinds FROM app.user_alert_preference"
                + " WHERE user_id = ?", user).map(r -> split(r.getString("kinds"))).orElse(List.of());
    }

    /** Known kinds, each once, in the order of {@link #KINDS}; {@code null} for an unknown kind or no list. */
    static List<String> kinds(List<String> given) {
        if (given == null) {
            return null;
        }
        for (String k : given) {
            if (k == null || !KINDS.contains(k)) {
                return null;
            }
        }
        return KINDS.stream().filter(given::contains).toList();
    }

    private static List<String> split(String text) {
        return text == null || text.isEmpty() ? List.of() : Arrays.asList(text.split(","));
    }

    private static Alert alert(Row r) {
        return new Alert(r.getUuid("id"), r.getUuid("device_id"), r.getString("name"), r.getString("kind"),
                r.getString("level"), r.getInstant("opened_at"), r.getInstant("seen_at"), r.getInstant("closed_at"),
                r.getInstant("acknowledged_at"), r.getString("acknowledged_by_name"), r.getInstant("escalated_at"));
    }

    private static OrganizationId organization(ConsolePrincipal p, String permission) {
        return ConsolePrincipal.organizationWith(p, permission);
    }
}
