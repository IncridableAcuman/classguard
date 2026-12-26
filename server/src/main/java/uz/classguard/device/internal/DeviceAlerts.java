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
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;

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
 * <li>No e-mail is sent (D-182); escalation is not built (NOT-03, R2).</li>
 * </ul>
 */
public class DeviceAlerts implements AutoCloseable {

    public static final List<String> KINDS = List.of("offline_long", "metrics_missing", "agent_restarts",
            "rules_failing", "disk_low", "cpu_high", "memory_high", "suspected_copy");
    static final Duration KEEP_CLOSED = Duration.ofDays(90);
    static final Duration START_GRACE = Duration.ofMinutes(10);
    static final Duration EVERY = Duration.ofMinutes(1);
    static final Duration LOCK = Duration.ofMinutes(5);
    static final int MAX_LISTED = 500;
    static final String JOB = "alert_check";

    private static final Logger LOG = LoggerFactory.getLogger(DeviceAlerts.class);

    public record Alert(UUID id, UUID deviceId, String deviceName, String kind, String level, Instant openedAt,
            Instant seenAt, Instant closedAt, Instant acknowledgedAt, String acknowledgedByName) {
    }

    /** Alerts of one view and the number of open, unacknowledged, not muted alerts of the reader. */
    public record Listing(List<Alert> items, int fresh) {
    }

    public record Settings(List<String> disabledKinds, long revision) {
    }

    /** What one check of an organization changed. */
    public record Checked(int opened, int closed) {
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

    /** Alerts with the job running on its own thread every minute. */
    public static DeviceAlerts started(Storage storage, AuditLog audit, AuditStorageState storageState, Clock clock) {
        DeviceAlerts alerts = new DeviceAlerts(storage, audit, storageState, clock, true);
        alerts.runner.scheduleWithFixedDelay(alerts::runSafely, EVERY.toSeconds(), EVERY.toSeconds(),
                TimeUnit.SECONDS);
        return alerts;
    }

    /** Alerts whose job runs only when {@link #runJob()} is called (tests). */
    public DeviceAlerts(Storage storage, AuditLog audit, AuditStorageState storageState, Clock clock) {
        this(storage, audit, storageState, clock, false);
    }

    private DeviceAlerts(Storage storage, AuditLog audit, AuditStorageState storageState, Clock clock,
            boolean ownThread) {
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
                try {
                    check(new OrganizationId(r.getUuid("organization_id")));
                } catch (RuntimeException e) {
                    failed = true;
                    LOG.warn("alert check of an organization failed: {}", e.getClass().getSimpleName());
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
            Set<String> disabled = new LinkedHashSet<>(settings(s).disabledKinds());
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
                opened++;
            }
            s.update("DELETE FROM app.device_alert WHERE closed_at < ?", now.minus(KEEP_CLOSED));
            return new Checked(opened, closed);
        });
    }

    /** Text of a kind in the device history. */
    static String label(String kind) {
        return switch (kind) {
            case "offline_long" -> "offline for more than 24 hours";
            case "metrics_missing" -> "online but sends no metrics";
            case "agent_restarts" -> "the agent started three times or more in 24 hours";
            case "rules_failing" -> "the website rules cannot be applied";
            case "disk_low" -> "the system disk is almost full";
            case "cpu_high" -> "the processor is above 90 % for 15 minutes";
            case "memory_high" -> "memory is above 90 % for 15 minutes";
            case "suspected_copy" -> "the device looks like a copy of another one";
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
                    + " a.closed_at, a.acknowledged_at, a.acknowledged_by_name FROM app.device_alert a"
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
        return s.queryOne("SELECT array_to_string(disabled_kinds, ',') AS kinds, revision FROM app.alert_setting")
                .map(r -> new Settings(split(r.getString("kinds")), r.getLong("revision")))
                .orElse(new Settings(List.of(), 0));
    }

    /** Replaces the kinds the organization does not want raised; {@code revision} 0 while none were set. */
    public Result changeSettings(ConsolePrincipal admin, List<String> disabledKinds, Long revision, String requestId,
            String address) {
        OrganizationId organization = organization(admin, "policy.manage");
        List<String> kinds = kinds(disabledKinds);
        if (kinds == null) {
            return new Result.Invalid("disabledKinds");
        }
        if (revision == null || revision < 0) {
            return new Result.Invalid("revision");
        }
        storageState.refuseOrdinaryChange();
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Settings current = settings(s);
            if (current.revision() != revision) {
                return new Result.OldRevision();
            }
            String list = String.join(",", kinds);
            if (current.revision() == 0) {
                s.update("INSERT INTO app.alert_setting (organization_id, disabled_kinds, changed_at, revision)"
                        + " VALUES (?, string_to_array(?, ','), ?, 1)", organization, list, now);
            } else {
                s.update("UPDATE app.alert_setting SET disabled_kinds = string_to_array(?, ','), changed_at = ?,"
                        + " revision = revision + 1", list, now);
            }
            TreeMap<String, String> details = new TreeMap<>();
            details.put("disabled_kinds", kinds.isEmpty() ? "none" : list);
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, admin.actor(),
                    admin.actorName(), address, "alert.settings_changed", AuditResult.SUCCESS, "organization",
                    organization.value(), null, details));
            return new Result.SettingsDone(new Settings(kinds, current.revision() + 1));
        });
    }

    /** The kinds the reader does not want counted as new. */
    public List<String> preferences(ConsolePrincipal reader) {
        OrganizationId organization = organization(reader, "device.read");
        return storage.inOrganization(organization, Access.READ_ONLY, s -> muted(s, reader.actor()));
    }

    public Result changePreferences(ConsolePrincipal reader, List<String> mutedKinds) {
        OrganizationId organization = organization(reader, "device.read");
        List<String> kinds = kinds(mutedKinds);
        if (kinds == null) {
            return new Result.Invalid("mutedKinds");
        }
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            String list = String.join(",", kinds);
            if (s.update("UPDATE app.user_alert_preference SET muted_kinds = string_to_array(?, ',')"
                    + " WHERE user_id = ?", list, reader.actor()) == 0) {
                s.update("INSERT INTO app.user_alert_preference (organization_id, user_id, muted_kinds)"
                        + " VALUES (?, ?, string_to_array(?, ','))", organization, reader.actor(), list);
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
                r.getInstant("acknowledged_at"), r.getString("acknowledged_by_name"));
    }

    private static OrganizationId organization(ConsolePrincipal p, String permission) {
        if (p == null || p.organization() == null || !p.permissions().contains(permission)) {
            throw new IllegalStateException("alerts: not a user with " + permission);
        }
        return p.organization();
    }
}
