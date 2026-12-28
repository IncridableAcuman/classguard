package uz.classguard.device.internal;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import tools.jackson.databind.json.JsonMapper;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.device.api.AgentIdentity;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.RulesSigningKey;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;

/**
 * Typed device tasks (map section 11, D-200, D-201; FR-AGENT-006).
 * <ul>
 * <li><b>Console</b>: a holder of {@code device.manage} with a fresh verification (route rule) creates a task for one
 * device it reaches (D-186) or for every device of a room it reaches. Kinds: {@code lock}, {@code restart},
 * {@code shutdown}, {@code sign_out}, {@code diagnose}, {@code inventory} (D-239) and {@code command} with one name of
 * {@link #CATALOG}; a room
 * takes only the first four. Only an {@code active} device that is not a suspected copy (FR-DEV-003) gets a task. One
 * audit record {@code device.task_created} per task, {@code device.task_cancelled} for a cancellation of a waiting
 * task. {@code device.read} lists the last tasks of a device with their results.</li>
 * <li><b>Agent</b>: the device comes only from the key of the TLS connection ({@link AgentIdentity}). Fetching returns
 * the device's waiting and delivered tasks that have not expired and marks the waiting ones delivered; delivering the
 * same task again is harmless (the agent keeps the identities it ran). The agent reports one final result per task;
 * a repeated report of a finished task changes nothing, a report for a task of another device is not found.</li>
 * <li>A task has 15 minutes ({@link #LIFETIME}); after that an unfinished task is shown as expired and no longer
 * delivered. There is no task type, field or value that runs a free command or script (FR-AGENT-006/3).</li>
 * <li><b>Signed tasks</b> (map 11, D-256): each delivered task carries a document signed with the rules signing key
 * ({@link RulesSigningKey}, Ed25519; key change of D-249 included): {@code purpose = "device-task"}, format, task id,
 * device id, kind, command, issue and expiry time. The agent runs only the signed values, and only for its own device
 * and the task id it was given; without a key the server delivers tasks unsigned and current agents refuse them.</li>
 * <li><b>Wake and screen lock</b> (map 11, D-280): {@code wake} turns on a computer that is off with a Wake-on-LAN
 * packet. The packet cannot cross the internet, so the task goes to another usable computer that is online on the
 * same network (an IPv4 address of the same /24 in its last inventory) or in the same room, and its signed document
 * names the hardware and last IPv4 addresses of the one to wake; the audit record names the computer woken.
 * {@code screen_lock} covers the screen with a notice for 1 to 240 minutes (45 by default) and an optional text,
 * {@code screen_unlock} ends it. All three also work for a room.</li>
 * </ul>
 */
public class DeviceTasks {

    public static final Duration LIFETIME = Duration.ofMinutes(15);
    /** D-258: install and uninstall tasks wait 7 days for a computer that is off. */
    public static final Duration SOFTWARE_LIFETIME = Duration.ofDays(7);
    /** D-258 install and uninstall; D-269 file puts a file into the ClassGuard folder of the computer. */
    public static final Set<String> SOFTWARE_KINDS = Set.of("install", "uninstall", "file");
    /**
     * Where a software deployment goes; {@code earlier} (map 9.8, D-286) installs a newer version on every computer
     * where ClassGuard last installed an earlier version of the same program and it was not removed since.
     */
    public static final Set<String> LEVELS = Set.of("device", "room", "branch", "organization", "earlier");
    static final int MAX_DEPLOY_DEVICES = 2000;
    /** {@code inventory} (D-239): report the inventory at once (FR-INV-001 "on request"). */
    public static final Set<String> KINDS = Set.of("lock", "restart", "shutdown", "sign_out", "diagnose", "command",
            "inventory", "wake", "screen_lock", "screen_unlock");
    public static final Set<String> ROOM_KINDS = Set.of("lock", "restart", "shutdown", "sign_out", "wake",
            "screen_lock", "screen_unlock");
    /** D-280: the length of a screen lock in minutes, by default and at most, and the longest notice. */
    public static final int LOCK_DEFAULT_MINUTES = 45;
    public static final int LOCK_MAX_MINUTES = 240;
    static final int LOCK_MAX_MESSAGE = 200;
    static final int MAX_WAKE_MACS = 8;
    static final int MAX_RELAY_CANDIDATES = 200;

    /** D-280: what a {@code screen_lock} task asks for; {@code null} values take the defaults. */
    public record LockOptions(Integer minutes, String message) {
        public static final LockOptions NONE = new LockOptions(null, null);
    }
    /**
     * D-201: the named commands the agent knows; never free text. {@code agent_log} (map 6.14, D-251): the last lines
     * of the agent's own log. D-284 (map 23.4): {@code clean_temp} removes files older than 7 days from the system's
     * temporary folders, {@code restart_print_spooler} restarts the printing service.
     */
    public static final List<String> CATALOG = List.of("network_config", "route_table", "server_connection",
            "disk_space", "running_services", "flush_dns", "agent_log", "clean_temp", "restart_print_spooler");
    static final int MAX_OUTPUT = 16000;
    static final int MAX_MESSAGE = 500;
    static final int MAX_ROOM_DEVICES = 200;
    static final int LIST_SIZE = 50;

    /**
     * One task as the console shows it; {@code state} may be {@code expired} (derived). {@code wakeDevice} is the
     * computer a {@code wake} task wakes ({@code device} sends the packet), {@code lockMinutes} the length of a
     * {@code screen_lock} (D-280).
     */
    public record Task(UUID id, UUID device, UUID batch, String kind, String command, String state,
            Instant createdAt, String createdBy, Instant expiresAt, Instant deliveredAt, Instant finishedAt,
            String message, String output, UUID packageId, String programName, UUID wakeDevice,
            Integer lockMinutes) {

        public Task(UUID id, UUID device, UUID batch, String kind, String command, String state, Instant createdAt,
                String createdBy, Instant expiresAt, Instant deliveredAt, Instant finishedAt, String message,
                String output, UUID packageId, String programName) {
            this(id, device, batch, kind, command, state, createdAt, createdBy, expiresAt, deliveredAt, finishedAt,
                    message, output, packageId, programName, null, null);
        }

        public Task(UUID id, UUID device, UUID batch, String kind, String command, String state, Instant createdAt,
                String createdBy, Instant expiresAt, Instant deliveredAt, Instant finishedAt, String message,
                String output) {
            this(id, device, batch, kind, command, state, createdAt, createdBy, expiresAt, deliveredAt, finishedAt,
                    message, output, null, null);
        }
    }

    /** D-258: one deployment (a batch of install or uninstall tasks) with the number of computers per state. */
    public record Deployment(UUID batch, String kind, UUID packageId, String programName, Instant createdAt,
            String createdBy, Map<String, Integer> states) {
    }

    /** D-258: one computer of a deployment. */
    public record DeploymentDevice(UUID device, String deviceName, Task task) {
    }

    /**
     * One task as the agent gets it; {@code document} (the exact signed bytes), {@code signature} and {@code keyId}
     * are {@code null} while the server has no signing key (D-256).
     */
    public record Delivery(UUID id, String kind, String command, long expiresInSeconds, byte[] document,
            byte[] signature, String keyId) {
    }

    /** D-256: the value of {@code purpose} in a signed task, so a task document is never taken for rules. */
    public static final String SIGNED_PURPOSE = "device-task";
    /** D-256: the format of the signed task document. */
    public static final int SIGNED_FORMAT = 1;
    private static final JsonMapper JSON = JsonMapper.builder().build();

    public sealed interface Creation {
        record Created(List<Task> tasks, int skipped) implements Creation {
        }

        /** Unknown, foreign or unreached device or room: 404. */
        record NotFound() implements Creation {
        }

        /** The device is not active or is a suspected copy, or the room has no such device: 409. */
        record NoActiveDevice() implements Creation {
        }

        /** 422 with the field. */
        record Invalid(String field) implements Creation {
        }

        /**
         * D-280, 409 with the code: {@code already_online}, {@code no_hardware_address} (the agent has not reported
         * a network adapter), {@code no_relay} (no usable computer online on its network or in its room) or
         * {@code nothing_to_wake} (every computer of the room is online or unknown).
         */
        record Unavailable(String code) implements Creation {
        }
    }

    public sealed interface Cancellation {
        record Cancelled(Task task) implements Cancellation {
        }

        record NotFound() implements Cancellation {
        }

        /** No longer waiting: 409 {@code state_conflict}. */
        record NotWaiting() implements Cancellation {
        }
    }

    public sealed interface AgentAnswer {
        record Tasks(List<Delivery> tasks) implements AgentAnswer {
        }

        record Stored() implements AgentAnswer {
        }

        /** The task is unknown, of another device, cancelled or expired: 404 {@code not_found}. */
        record NotFound() implements AgentAnswer {
        }

        /** The device is not active or a suspected copy: 409 {@code device_not_active}. */
        record NotActive() implements AgentAnswer {
        }

        record Refused() implements AgentAnswer {
        }

        record Suspended() implements AgentAnswer {
        }

        record Invalid(String field) implements AgentAnswer {
        }
    }

    private static final String COLUMNS = "t.id, t.device_id, t.batch_id, t.kind, t.command, t.state, t.created_at,"
            + " t.created_by_name, t.expires_at, t.delivered_at, t.finished_at, t.result_message, t.output,"
            + " t.package_id, t.program_name, t.wake_device_id, t.lock_minutes";

    private final Storage storage;
    private final AuditLog audit;
    private final AuditStorageState storageState;
    private final AgentIdentity identity;
    private final Clock clock;
    private final RulesSigningKey key;

    public DeviceTasks(Storage storage, AuditLog audit, AuditStorageState storageState, AgentIdentity identity,
            Clock clock) {
        this(storage, audit, storageState, identity, clock, RulesSigningKey.NONE);
    }

    public DeviceTasks(Storage storage, AuditLog audit, AuditStorageState storageState, AgentIdentity identity,
            Clock clock, RulesSigningKey key) {
        this.key = key;
        this.storage = storage;
        this.audit = audit;
        this.storageState = storageState;
        this.identity = identity;
        this.clock = clock;
    }

    // ---------------------------------------------------------------- console

    /** A task for one device. */
    public Creation forDevice(ConsolePrincipal actor, UUID device, String kind, String command, String requestId,
            String address) {
        return forDevice(actor, device, kind, command, LockOptions.NONE, requestId, address);
    }

    /** A task for one device, with the options of a screen lock (D-280). */
    public Creation forDevice(ConsolePrincipal actor, UUID device, String kind, String command, LockOptions lock,
            String requestId, String address) {
        Optional<String> wrong = checkKind(kind, command, false);
        if (wrong.isEmpty()) {
            wrong = checkLock(kind, lock);
        }
        if (wrong.isPresent()) {
            return new Creation.Invalid(wrong.get());
        }
        LockOptions options = lockOptions(kind, lock);
        OrganizationId organization = manager(actor);
        storageState.refuseOrdinaryChange();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            if (!DeviceScope.reaches(s, actor, device)) {
                return new Creation.NotFound();
            }
            Optional<Row> row = s.queryOne("SELECT name, state, suspected_copy FROM app.device WHERE id = ?"
                    + " FOR SHARE", device);
            if (row.isEmpty()) {
                return new Creation.NotFound();
            }
            if (!usable(row.get())) {
                return new Creation.NoActiveDevice();
            }
            if ("wake".equals(kind)) {
                Object woken = wake(s, actor, organization, device, row.get().getString("name"), null, requestId,
                        address);
                return woken instanceof Task t ? new Creation.Created(List.of(t), 0)
                        : new Creation.Unavailable((String) woken);
            }
            Task task = insert(s, actor, organization, device, row.get().getString("name"), null, kind, command,
                    null, null, options, requestId, address);
            return new Creation.Created(List.of(task), 0);
        });
    }

    /** One task of the same kind for every active device of a room (D-200); devices not active are skipped. */
    public Creation forRoom(ConsolePrincipal actor, UUID room, String kind, String requestId, String address) {
        return forRoom(actor, room, kind, LockOptions.NONE, requestId, address);
    }

    /**
     * {@link #forRoom(ConsolePrincipal, UUID, String, String, String)} with the options of a screen lock; for
     * {@code wake} only the computers that are off and have a hardware address get a task (D-280).
     */
    public Creation forRoom(ConsolePrincipal actor, UUID room, String kind, LockOptions lock, String requestId,
            String address) {
        Optional<String> wrong = checkKind(kind, null, true);
        if (wrong.isEmpty()) {
            wrong = checkLock(kind, lock);
        }
        if (wrong.isPresent()) {
            return new Creation.Invalid(wrong.get());
        }
        LockOptions options = lockOptions(kind, lock);
        OrganizationId organization = manager(actor);
        storageState.refuseOrdinaryChange();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            if (DeviceScope.limited(actor) && !actor.scope().reachesRoom(room)) {
                return new Creation.NotFound();
            }
            if (s.queryOne("SELECT id FROM app.room WHERE id = ?", room).isEmpty()) {
                return new Creation.NotFound();
            }
            List<Row> devices = s.query("SELECT d.id, d.name, d.state, d.suspected_copy FROM app.device d"
                    + " JOIN app.room_device r ON r.organization_id = d.organization_id AND r.device_id = d.id"
                    + " WHERE r.room_id = ? ORDER BY d.name, d.id LIMIT ? FOR SHARE OF d", room, MAX_ROOM_DEVICES);
            UUID batch = UUID.randomUUID();
            List<Task> tasks = new ArrayList<>();
            int skipped = 0;
            boolean noRelay = false;
            boolean offline = false;
            for (Row d : devices) {
                if (!usable(d)) {
                    skipped++;
                    continue;
                }
                if ("wake".equals(kind)) {
                    Object woken = wake(s, actor, organization, d.getUuid("id"), d.getString("name"), batch,
                            requestId, address);
                    if (woken instanceof Task t) {
                        tasks.add(t);
                    } else {
                        skipped++;
                        noRelay |= "no_relay".equals(woken);
                        offline |= !"already_online".equals(woken);
                    }
                    continue;
                }
                tasks.add(insert(s, actor, organization, d.getUuid("id"), d.getString("name"), batch, kind, null,
                        null, null, options, requestId, address));
            }
            if (tasks.isEmpty()) {
                if ("wake".equals(kind) && skipped > 0) {
                    return new Creation.Unavailable(noRelay ? "no_relay"
                            : offline ? "no_hardware_address" : "nothing_to_wake");
                }
                return new Creation.NoActiveDevice();
            }
            return new Creation.Created(List.copyOf(tasks), skipped);
        });
    }

    /**
     * D-280: a wake task for one usable computer: an online relay of its network or room sends the packet. The answer
     * is the task, or the code of {@link Creation.Unavailable}.
     */
    private Object wake(StorageSession s, ConsolePrincipal actor, OrganizationId organization, UUID target,
            String targetName, UUID batch, String requestId, String address) {
        Instant now = now();
        Row t = s.queryOne("SELECT d.last_seen_at, i.networks::text AS networks,"
                + " array_to_string(i.addresses, ' ') AS address_list,"
                + " (SELECT rd.room_id FROM app.room_device rd WHERE rd.organization_id = d.organization_id"
                + " AND rd.device_id = d.id) AS room_id FROM app.device d LEFT JOIN app.device_inventory i"
                + " ON i.organization_id = d.organization_id AND i.device_id = d.id WHERE d.id = ?", target)
                .orElseThrow();
        Instant seen = t.getInstant("last_seen_at");
        if (seen != null && !seen.isBefore(now.minus(Connection.ONLINE_LIMIT))) {
            return "already_online";
        }
        if (macs(t.getString("networks")).isEmpty()) {
            return "no_hardware_address";
        }
        Optional<Row> relay = relay(s, actor, target, t.getUuid("room_id"), words(t.getString("address_list")), now);
        if (relay.isEmpty()) {
            return "no_relay";
        }
        return insert(s, actor, organization, relay.get().getUuid("id"), relay.get().getString("name"), target,
                targetName, batch, "wake", null, null, null, LockOptions.NONE, requestId, address);
    }

    /**
     * D-280: the computer that sends the packet: usable, online, reached by the actor, preferably on the same /24
     * network as one of the target's last addresses, else in its room.
     */
    static Optional<Row> relay(StorageSession s, ConsolePrincipal actor, UUID target, UUID room,
            List<String> addresses, Instant now) {
        List<String> prefixes = addresses.stream().map(DeviceTasks::network).filter(p -> p != null).distinct()
                .toList();
        List<String> near = new ArrayList<>();
        List<Object> args = new ArrayList<>(List.of(now.minus(Connection.ONLINE_LIMIT), target));
        if (room != null) {
            near.add("EXISTS (SELECT 1 FROM app.room_device rr WHERE rr.organization_id = d.organization_id"
                    + " AND rr.device_id = d.id AND rr.room_id = ?)");
            args.add(room);
        }
        if (!prefixes.isEmpty()) {
            near.add("EXISTS (SELECT 1 FROM app.device_inventory ri, unnest(ri.addresses) AS a"
                    + " WHERE ri.organization_id = d.organization_id AND ri.device_id = d.id AND ("
                    + String.join(" OR ", prefixes.stream().map(p -> "strpos(a, ?) = 1").toList()) + "))");
            args.addAll(prefixes);
        }
        if (near.isEmpty()) {
            return Optional.empty();
        }
        args.add(MAX_RELAY_CANDIDATES);
        List<Row> candidates = s.query("SELECT d.id, d.name, (SELECT array_to_string(ci.addresses, ' ')"
                + " FROM app.device_inventory ci WHERE ci.organization_id = d.organization_id AND ci.device_id = d.id)"
                + " AS address_list FROM app.device d WHERE d.state = 'active' AND d.suspected_copy IS NOT TRUE"
                + " AND d.last_seen_at >= ? AND d.id <> ? AND (" + String.join(" OR ", near) + ")"
                + " ORDER BY lower(d.name), d.id LIMIT ?", args.toArray());
        Row best = null;
        for (Row c : candidates) {
            if (DeviceScope.limited(actor) && !DeviceScope.reaches(s, actor, c.getUuid("id"))) {
                continue;
            }
            boolean sameNetwork = words(c.getString("address_list")).stream().map(DeviceTasks::network)
                    .anyMatch(prefixes::contains);
            if (sameNetwork) {
                return Optional.of(c);
            }
            if (best == null) {
                best = c;
            }
        }
        return Optional.ofNullable(best);
    }

    /** The /24 network of an IPv4 address as its text prefix ("10.1.2."), or {@code null}. */
    static String network(String address) {
        if (address == null || !address.matches("\\d{1,3}(\\.\\d{1,3}){3}")) {
            return null;
        }
        return address.substring(0, address.lastIndexOf('.') + 1);
    }

    private static List<String> words(String text) {
        return text == null || text.isBlank() ? List.of() : List.of(text.trim().split(" +"));
    }

    /** The hardware addresses of a stored network list (D-273), each once, at most {@link #MAX_WAKE_MACS}. */
    static List<String> macs(String networks) {
        if (networks == null) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        for (tools.jackson.databind.JsonNode n : JSON.readTree(networks)) {
            String mac = n.path("mac").asString("");
            if (mac.matches("([0-9a-f]{2}:){5}[0-9a-f]{2}") && !mac.equals("00:00:00:00:00:00") && !out.contains(mac)
                    && out.size() < MAX_WAKE_MACS) {
                out.add(mac);
            }
        }
        return out;
    }

    /**
     * D-258: installs a ready package or removes a program on every usable computer of a level the actor reaches:
     * {@code device}, {@code room}, {@code branch} or {@code organization} (the whole organization needs an
     * organization-wide scope). One batch of tasks; computers not active or suspected copies are skipped. For
     * {@code uninstall} the program name comes from the package or, without a package, from {@code programName}.
     */
    public Creation software(ConsolePrincipal actor, String kind, UUID packageId, String programName, String level,
            UUID target, String requestId, String address) {
        if (kind == null || !SOFTWARE_KINDS.contains(kind)) {
            return new Creation.Invalid("kind");
        }
        if (level == null || !LEVELS.contains(level)) {
            return new Creation.Invalid("level");
        }
        if (target == null && !"organization".equals(level) && !"earlier".equals(level)) {
            return new Creation.Invalid("targetId");
        }
        if ("earlier".equals(level) && !"install".equals(kind)) {
            return new Creation.Invalid("level");
        }
        if (("install".equals(kind) || "file".equals(kind)) && packageId == null) {
            return new Creation.Invalid("packageId");
        }
        String program = programName == null ? null : SoftwarePackages.text(programName, 200);
        if (programName != null && program == null) {
            return new Creation.Invalid("programName");
        }
        if ("uninstall".equals(kind) && packageId == null && program == null) {
            return new Creation.Invalid("programName");
        }
        OrganizationId organization = manager(actor);
        storageState.refuseOrdinaryChange();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            UUID pkg = null;
            String remove = program;
            Optional<SoftwarePackages.Package> found = Optional.empty();
            if (packageId != null) {
                found = SoftwarePackages.find(s, packageId);
                if (found.isEmpty()) {
                    return new Creation.NotFound();
                }
                if (!"ready".equals(found.get().state()) || found.get().archivedAt() != null) {
                    return new Creation.Invalid("packageId");
                }
                // A plain file is only sent, an installer only installed or removed.
                if ("file".equals(kind) != "file".equals(found.get().fileType())) {
                    return new Creation.Invalid("packageId");
                }
                if ("install".equals(kind) || "file".equals(kind)) {
                    pkg = packageId;
                } else if (remove == null) {
                    remove = found.get().programName();
                    if (remove == null) {
                        return new Creation.Invalid("programName");
                    }
                }
            }
            List<Row> devices;
            switch (level) {
                case "device" -> {
                    if (!DeviceScope.reaches(s, actor, target)) {
                        return new Creation.NotFound();
                    }
                    devices = s.query("SELECT id, name, state, suspected_copy FROM app.device WHERE id = ? FOR SHARE",
                            target);
                }
                case "room" -> {
                    if ((DeviceScope.limited(actor) && !actor.scope().reachesRoom(target))
                            || s.queryOne("SELECT id FROM app.room WHERE id = ?", target).isEmpty()) {
                        return new Creation.NotFound();
                    }
                    devices = s.query("SELECT d.id, d.name, d.state, d.suspected_copy FROM app.device d"
                            + " JOIN app.room_device r ON r.organization_id = d.organization_id AND r.device_id = d.id"
                            + " WHERE r.room_id = ? ORDER BY d.name, d.id LIMIT ? FOR SHARE OF d", target,
                            MAX_DEPLOY_DEVICES);
                }
                case "branch" -> {
                    if ((DeviceScope.limited(actor) && !actor.scope().reachesBranch(target))
                            || s.queryOne("SELECT id FROM app.branch WHERE id = ?", target).isEmpty()) {
                        return new Creation.NotFound();
                    }
                    devices = s.query("SELECT d.id, d.name, d.state, d.suspected_copy FROM app.device d"
                            + " JOIN app.room_device r ON r.organization_id = d.organization_id AND r.device_id = d.id"
                            + " JOIN app.room m ON m.organization_id = r.organization_id AND m.id = r.room_id"
                            + " WHERE m.branch_id = ? ORDER BY d.name, d.id LIMIT ? FOR SHARE OF d", target,
                            MAX_DEPLOY_DEVICES);
                }
                case "earlier" -> devices = withEarlierVersion(s, actor, found.orElseThrow(), now());
                default -> {
                    if (DeviceScope.limited(actor)) {
                        return new Creation.NotFound();
                    }
                    devices = s.query("SELECT id, name, state, suspected_copy FROM app.device"
                            + " WHERE state = 'active' ORDER BY name, id LIMIT ? FOR SHARE", MAX_DEPLOY_DEVICES);
                }
            }
            if (devices.isEmpty() && "earlier".equals(level)) {
                return new Creation.NoActiveDevice();
            }
            if (devices.isEmpty() && "device".equals(level)) {
                return new Creation.NotFound();
            }
            UUID batch = UUID.randomUUID();
            List<Task> tasks = new ArrayList<>();
            int skipped = 0;
            for (Row d : devices) {
                if (!usable(d)) {
                    skipped++;
                    continue;
                }
                tasks.add(insert(s, actor, organization, d.getUuid("id"), d.getString("name"), batch, kind, null, pkg,
                        remove, LockOptions.NONE, requestId, address));
            }
            if (tasks.isEmpty()) {
                return new Creation.NoActiveDevice();
            }
            return new Creation.Created(List.copyOf(tasks), skipped);
        });
    }

    /**
     * Map 9.8, D-286: the computers the actor reaches whose last successful ClassGuard install of a program with the
     * package's name was an earlier version, with no successful removal of that program after it and no open install
     * task of this package. A computer whose last install was the same or a newer version is left alone.
     */
    static List<Row> withEarlierVersion(StorageSession s, ConsolePrincipal actor, SoftwarePackages.Package pkg,
            Instant now) {
        List<Row> rows = s.query("SELECT d.id, d.name, d.state, d.suspected_copy, last.version FROM app.device d"
                + " JOIN LATERAL (SELECT p.version, p.program_name, t.finished_at FROM app.device_task t"
                + " JOIN app.software_package p ON p.organization_id = t.organization_id AND p.id = t.package_id"
                + " WHERE t.organization_id = d.organization_id AND t.device_id = d.id AND t.kind = 'install'"
                + " AND t.state = 'succeeded' AND p.file_type IN ('msi', 'exe') AND lower(p.name) = lower(?)"
                + " ORDER BY t.finished_at DESC NULLS LAST, t.created_at DESC LIMIT 1) last ON true"
                + " WHERE NOT EXISTS (SELECT 1 FROM app.device_task u WHERE u.organization_id = d.organization_id"
                + " AND u.device_id = d.id AND u.kind = 'uninstall' AND u.state = 'succeeded'"
                + " AND u.program_name = last.program_name AND u.finished_at > last.finished_at)"
                + " AND NOT EXISTS (SELECT 1 FROM app.device_task o WHERE o.organization_id = d.organization_id"
                + " AND o.device_id = d.id AND o.kind = 'install' AND o.package_id = ? AND o.state IN ('waiting',"
                + " 'delivered') AND o.expires_at > ?)"
                + " ORDER BY d.name, d.id LIMIT ? FOR SHARE OF d", pkg.name(), pkg.id(), now,
                MAX_DEPLOY_DEVICES);
        return rows.stream().filter(r -> compareVersions(r.getString("version"), pkg.version()) < 0)
                .filter(r -> DeviceScope.reaches(s, actor, r.getUuid("id"))).toList();
    }

    /**
     * Compares two version texts part by part ("1.10.2" after "1.9"): parts of digits by value, other parts by text
     * ignoring case, a missing part as 0 ("1.2" equals "1.2.0").
     */
    static int compareVersions(String a, String b) {
        String[] x = a == null ? new String[0] : a.strip().split("[^A-Za-z0-9]+|(?<=\\d)(?=\\D)|(?<=\\D)(?=\\d)");
        String[] y = b == null ? new String[0] : b.strip().split("[^A-Za-z0-9]+|(?<=\\d)(?=\\D)|(?<=\\D)(?=\\d)");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            String p = i < x.length && !x[i].isEmpty() ? x[i] : "0";
            String q = i < y.length && !y[i].isEmpty() ? y[i] : "0";
            int c;
            if (p.chars().allMatch(Character::isDigit) && q.chars().allMatch(Character::isDigit)) {
                c = new java.math.BigInteger(p).compareTo(new java.math.BigInteger(q));
            } else {
                c = p.compareToIgnoreCase(q);
            }
            if (c != 0) {
                return Integer.signum(c);
            }
        }
        return 0;
    }

    /**
     * D-258: the deployments of a package (or, with {@code null}, every install and uninstall batch), newest first, at
     * most 50, counting only computers the reader reaches.
     */
    public List<Deployment> deployments(ConsolePrincipal reader, UUID packageId) {
        OrganizationId organization = reader(reader);
        boolean limited = DeviceScope.limited(reader);
        return storage.inOrganization(organization, Access.READ_ONLY, s -> {
            Instant now = now();
            List<Object> args = new ArrayList<>();
            StringBuilder sql = new StringBuilder("SELECT t.batch_id, t.kind, t.package_id, t.program_name,"
                    + " min(t.created_at) AS created_at, min(t.created_by_name) AS created_by,"
                    + " count(*) FILTER (WHERE t.state = 'waiting' AND t.expires_at > ?) AS waiting,"
                    + " count(*) FILTER (WHERE t.state = 'delivered' AND t.expires_at > ?) AS delivered,"
                    + " count(*) FILTER (WHERE t.state = 'succeeded') AS succeeded,"
                    + " count(*) FILTER (WHERE t.state = 'failed') AS failed,"
                    + " count(*) FILTER (WHERE t.state = 'cancelled') AS cancelled,"
                    + " count(*) FILTER (WHERE t.state IN ('waiting', 'delivered') AND t.expires_at <= ?) AS expired"
                    + " FROM app.device_task t JOIN app.device d ON d.organization_id = t.organization_id"
                    + " AND d.id = t.device_id WHERE t.kind IN ('install', 'uninstall') AND t.batch_id IS NOT NULL");
            args.add(now);
            args.add(now);
            args.add(now);
            if (packageId != null) {
                sql.append(" AND (t.package_id = ? OR (t.kind = 'uninstall' AND t.program_name = (SELECT program_name"
                        + " FROM app.software_package WHERE id = ?)))");
                args.add(packageId);
                args.add(packageId);
            }
            if (limited) {
                sql.append(DeviceScope.IN_REACH);
                args.add(reader.actor());
            }
            sql.append(" GROUP BY t.batch_id, t.kind, t.package_id, t.program_name ORDER BY min(t.created_at) DESC"
                    + " LIMIT 50");
            return s.query(sql.toString(), args.toArray()).stream().map(r -> {
                Map<String, Integer> states = new LinkedHashMap<>();
                for (String state : List.of("waiting", "delivered", "succeeded", "failed", "cancelled", "expired")) {
                    states.put(state, r.getLong(state).intValue());
                }
                return new Deployment(r.getUuid("batch_id"), r.getString("kind"), r.getUuid("package_id"),
                        r.getString("program_name"), r.getInstant("created_at"), r.getString("created_by"), states);
            }).toList();
        });
    }

    /** D-258: the computers of one deployment the reader reaches, by name, with their task. */
    public List<DeploymentDevice> deployment(ConsolePrincipal reader, UUID batch) {
        OrganizationId organization = reader(reader);
        boolean limited = DeviceScope.limited(reader);
        return storage.inOrganization(organization, Access.READ_ONLY, s -> {
            Instant now = now();
            List<Object> args = new ArrayList<>(List.of(batch));
            String reach = "";
            if (limited) {
                reach = DeviceScope.IN_REACH;
                args.add(reader.actor());
            }
            return s.query("SELECT " + COLUMNS + ", d.name AS device_name FROM app.device_task t JOIN app.device d"
                    + " ON d.organization_id = t.organization_id AND d.id = t.device_id WHERE t.batch_id = ?"
                    + " AND t.kind IN ('install', 'uninstall')" + reach + " ORDER BY lower(d.name), d.id",
                    args.toArray()).stream()
                    .map(r -> new DeploymentDevice(r.getUuid("device_id"), r.getString("device_name"), task(r, now)))
                    .toList();
        });
    }

    private static OrganizationId reader(ConsolePrincipal p) {
        if (p == null || p.organization() == null || !p.permissions().contains("device.read")) {
            throw new IllegalStateException("device tasks: not a reader of devices");
        }
        return p.organization();
    }

    /** The last tasks of a device the reader reaches; empty for an unknown or unreached device. */
    public Optional<List<Task>> list(ConsolePrincipal reader, UUID device) {
        if (reader == null || reader.organization() == null || !reader.permissions().contains("device.read")) {
            throw new IllegalStateException("device tasks: not a reader of devices");
        }
        return storage.inOrganization(reader.organization(), Access.READ_ONLY, s -> {
            if (!DeviceScope.reaches(s, reader, device)
                    || s.queryOne("SELECT id FROM app.device WHERE id = ?", device).isEmpty()) {
                return Optional.<List<Task>>empty();
            }
            Instant now = now();
            // D-280: a wake task sent by another computer is listed with the computer it wakes.
            List<Task> tasks = s.query("SELECT " + COLUMNS + " FROM app.device_task t WHERE (t.device_id = ?"
                    + " OR t.wake_device_id = ?) ORDER BY t.created_at DESC, t.id DESC LIMIT ?", device, device,
                    LIST_SIZE).stream()
                    .map(r -> task(r, now)).toList();
            return Optional.of(tasks);
        });
    }

    /** Cancels a task that no agent has fetched yet. */
    public Cancellation cancel(ConsolePrincipal actor, UUID task, String requestId, String address) {
        OrganizationId organization = manager(actor);
        storageState.refuseOrdinaryChange();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Optional<Row> row = s.queryOne("SELECT " + COLUMNS + ", d.name AS device_name FROM app.device_task t"
                    + " JOIN app.device d ON d.organization_id = t.organization_id AND d.id = t.device_id"
                    + " WHERE t.id = ? FOR UPDATE OF t", task);
            if (row.isEmpty() || !DeviceScope.reaches(s, actor, row.get().getUuid("device_id"))) {
                return new Cancellation.NotFound();
            }
            Instant now = now();
            Task current = task(row.get(), now);
            if (!"waiting".equals(current.state())) {
                return new Cancellation.NotWaiting();
            }
            s.update("UPDATE app.device_task SET state = 'cancelled', finished_at = ? WHERE id = ?", now, task);
            TreeMap<String, String> details = new TreeMap<>();
            details.put("task", task.toString());
            details.put("kind", current.kind());
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, actor.actor(), actor.actorName(),
                    address, "device.task_cancelled", AuditResult.SUCCESS, "device", current.device(),
                    shortName(row.get().getString("device_name")), details));
            return new Cancellation.Cancelled(new Task(current.id(), current.device(), current.batch(),
                    current.kind(), current.command(), "cancelled", current.createdAt(), current.createdBy(),
                    current.expiresAt(), null, now, null, null, current.packageId(), current.programName(),
                    current.wakeDevice(), current.lockMinutes()));
        });
    }

    // ---------------------------------------------------------------- agent

    /** The open tasks of the device of the connection's key; waiting ones become delivered. */
    public AgentAnswer fetch(Object connectionCertificates) {
        Optional<AgentIdentity.Claim> claim = identity.claim(connectionCertificates);
        if (claim.isEmpty()) {
            return new AgentAnswer.Refused();
        }
        return storage.inOrganization(claim.get().organization(), Access.READ_WRITE, s -> {
            switch (identity.check(s, claim.get(), false)) {
                case AgentIdentity.Check.Refused r -> {
                    return new AgentAnswer.Refused();
                }
                case AgentIdentity.Check.Suspended x -> {
                    return new AgentAnswer.Suspended();
                }
                case AgentIdentity.Check.Valid v -> {
                    if (!activeCopyFree(s, v)) {
                        return new AgentAnswer.NotActive();
                    }
                    Instant now = now();
                    List<Row> open = s.query("SELECT t.id, t.kind, t.command, t.state, t.created_at, t.expires_at,"
                            + " t.program_name, p.id AS package_id, p.name AS package_name, p.version AS package_version,"
                            + " p.file_type, p.silent, p.size AS package_size, p.sha256, t.screen_session_id,"
                            + " ss.requested_by_name AS viewer, ss.control AS screen_control,"
                            + " t.wake_device_id, t.lock_minutes, t.lock_message, wi.networks::text AS wake_networks,"
                            + " array_to_string(wi.addresses, ' ') AS wake_addresses FROM app.device_task t"
                            + " LEFT JOIN app.device_inventory wi ON wi.organization_id = t.organization_id"
                            + " AND wi.device_id = t.wake_device_id"
                            + " LEFT JOIN app.software_package p ON p.organization_id = t.organization_id"
                            + " AND p.id = t.package_id"
                            + " LEFT JOIN app.screen_session ss ON ss.organization_id = t.organization_id"
                            + " AND ss.id = t.screen_session_id"
                            + " WHERE t.device_id = ? AND t.state IN ('waiting', 'delivered') AND t.expires_at > ?"
                            + " ORDER BY t.created_at, t.id LIMIT 20 FOR UPDATE OF t", v.device(), now);
                    List<Delivery> tasks = new ArrayList<>();
                    for (Row r : open) {
                        if ("waiting".equals(r.getString("state"))) {
                            s.update("UPDATE app.device_task SET state = 'delivered', delivered_at = ? WHERE id = ?",
                                    now, r.getUuid("id"));
                        }
                        long left = Math.max(1, Duration.between(now, r.getInstant("expires_at")).toSeconds());
                        tasks.add(delivery(v.device(), r, left));
                    }
                    return new AgentAnswer.Tasks(List.copyOf(tasks));
                }
            }
        });
    }

    /**
     * The final result of one task of the device of the connection's key.
     *
     * @param outcome {@code succeeded} or {@code failed}
     */
    public AgentAnswer report(Object connectionCertificates, UUID task, String outcome, String message,
            String output) {
        if (!"succeeded".equals(outcome) && !"failed".equals(outcome)) {
            return new AgentAnswer.Invalid("result");
        }
        String cleanMessage = clean(message, MAX_MESSAGE, false);
        String cleanOutput = clean(output, MAX_OUTPUT, true);
        if (message != null && cleanMessage == null && !message.isEmpty()) {
            return new AgentAnswer.Invalid("message");
        }
        Optional<AgentIdentity.Claim> claim = identity.claim(connectionCertificates);
        if (claim.isEmpty()) {
            return new AgentAnswer.Refused();
        }
        return storage.inOrganization(claim.get().organization(), Access.READ_WRITE, s -> {
            switch (identity.check(s, claim.get(), false)) {
                case AgentIdentity.Check.Refused r -> {
                    return new AgentAnswer.Refused();
                }
                case AgentIdentity.Check.Suspended x -> {
                    return new AgentAnswer.Suspended();
                }
                case AgentIdentity.Check.Valid v -> {
                    Optional<Row> row = s.queryOne("SELECT state, kind, created_at FROM app.device_task"
                            + " WHERE id = ? AND device_id = ? FOR UPDATE", task, v.device());
                    if (row.isEmpty()) {
                        return new AgentAnswer.NotFound();
                    }
                    String state = row.get().getString("state");
                    if ("succeeded".equals(state) || "failed".equals(state)) {
                        return new AgentAnswer.Stored();
                    }
                    if (!"delivered".equals(state)) {
                        return new AgentAnswer.NotFound();
                    }
                    String kind = row.get().getString("kind");
                    String kept = "diagnose".equals(kind) || "command".equals(kind) ? cleanOutput : null;
                    Instant now = now();
                    s.update("UPDATE app.device_task SET state = ?, finished_at = ?, result_message = ?, output = ?"
                            + " WHERE id = ?", outcome, now, cleanMessage, kept, task);
                    return new AgentAnswer.Stored();
                }
            }
        });
    }

    // ---------------------------------------------------------------- helpers

    static Optional<String> checkKind(String kind, String command, boolean room) {
        if (kind == null || !(room ? ROOM_KINDS : KINDS).contains(kind)) {
            return Optional.of("kind");
        }
        if ("command".equals(kind) ? command == null || !CATALOG.contains(command) : command != null) {
            return Optional.of("command");
        }
        return Optional.empty();
    }

    /** D-280: lock options only for a screen lock, 1 to 240 minutes and a notice of at most 200 characters. */
    static Optional<String> checkLock(String kind, LockOptions lock) {
        if (lock == null || (lock.minutes() == null && lock.message() == null)) {
            return Optional.empty();
        }
        if (!"screen_lock".equals(kind)) {
            return Optional.of(lock.minutes() != null ? "minutes" : "message");
        }
        if (lock.minutes() != null && (lock.minutes() < 1 || lock.minutes() > LOCK_MAX_MINUTES)) {
            return Optional.of("minutes");
        }
        if (lock.message() != null) {
            String m = lock.message().strip();
            if (m.length() > LOCK_MAX_MESSAGE || (!m.isEmpty() && !m.equals(clean(m, LOCK_MAX_MESSAGE, false)))) {
                return Optional.of("message");
            }
        }
        return Optional.empty();
    }

    private static LockOptions lockOptions(String kind, LockOptions lock) {
        if (!"screen_lock".equals(kind)) {
            return LockOptions.NONE;
        }
        Integer minutes = lock == null || lock.minutes() == null ? LOCK_DEFAULT_MINUTES : lock.minutes();
        String message = lock == null || lock.message() == null || lock.message().isBlank() ? null
                : lock.message().strip();
        return new LockOptions(minutes, message);
    }

    private Task insert(StorageSession s, ConsolePrincipal actor, OrganizationId organization, UUID device,
            String deviceName, UUID batch, String kind, String command, UUID packageId, String programName,
            LockOptions lock, String requestId, String address) {
        return insert(s, actor, organization, device, deviceName, null, null, batch, kind, command, packageId,
                programName, lock, requestId, address);
    }

    /**
     * Stores one task and its audit record; for a wake task (D-280) {@code device} is the relay and the record is about
     * {@code wakeDevice}, the computer woken.
     */
    private Task insert(StorageSession s, ConsolePrincipal actor, OrganizationId organization, UUID device,
            String deviceName, UUID wakeDevice, String wakeName, UUID batch, String kind, String command,
            UUID packageId, String programName, LockOptions lock, String requestId, String address) {
        Instant now = now();
        UUID id = UUID.randomUUID();
        String by = actor.actorName() == null || actor.actorName().isBlank() ? "?" : shortName(actor.actorName());
        Instant expires = now.plus(SOFTWARE_KINDS.contains(kind) ? SOFTWARE_LIFETIME : LIFETIME);
        Integer lockMinutes = lock == null ? null : lock.minutes();
        String lockMessage = lock == null ? null : lock.message();
        s.update("INSERT INTO app.device_task (organization_id, id, device_id, batch_id, kind, command, state,"
                + " created_at, created_by, created_by_name, expires_at, package_id, program_name, wake_device_id,"
                + " lock_minutes, lock_message) VALUES (?, ?, ?, ?, ?, ?, 'waiting', ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                organization, id, device, batch, kind, command, now, actor.actor(), by, expires, packageId,
                programName, wakeDevice, lockMinutes, lockMessage);
        TreeMap<String, String> details = new TreeMap<>();
        details.put("task", id.toString());
        details.put("kind", kind);
        if (command != null) {
            details.put("command", command);
        }
        if (packageId != null) {
            details.put("package", packageId.toString());
        }
        if (programName != null) {
            details.put("program", programName);
        }
        if (batch != null) {
            details.put("batch", batch.toString());
        }
        if (lockMinutes != null) {
            details.put("minutes", lockMinutes.toString());
        }
        UUID subject = device;
        String subjectName = deviceName;
        if (wakeDevice != null) {
            details.put("relay", device.toString());
            details.put("relay_name", shortName(deviceName));
            subject = wakeDevice;
            subjectName = wakeName;
        }
        audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, actor.actor(), actor.actorName(),
                address, "device.task_created", AuditResult.SUCCESS, "device", subject, shortName(subjectName),
                details));
        return new Task(id, device, batch, kind, command, "waiting", now, by, expires, null, null, null, null,
                packageId, programName, wakeDevice, lockMinutes);
    }

    private static boolean usable(Row device) {
        return "active".equals(device.getString("state")) && !Boolean.TRUE.equals(device.getBoolean("suspected_copy"));
    }

    private static boolean activeCopyFree(StorageSession s, AgentIdentity.Check.Valid v) {
        return "active".equals(v.state()) && s.queryOne("SELECT suspected_copy FROM app.device WHERE id = ?",
                v.device()).map(r -> !Boolean.TRUE.equals(r.getBoolean("suspected_copy"))).orElse(false);
    }

    private static Task task(Row r, Instant now) {
        String state = r.getString("state");
        if (("waiting".equals(state) || "delivered".equals(state)) && !r.getInstant("expires_at").isAfter(now)) {
            state = "expired";
        }
        return new Task(r.getUuid("id"), r.getUuid("device_id"), r.getUuid("batch_id"), r.getString("kind"),
                r.getString("command"), state, r.getInstant("created_at"), r.getString("created_by_name"),
                r.getInstant("expires_at"), r.getInstant("delivered_at"), r.getInstant("finished_at"),
                r.getString("result_message"), r.getString("output"), r.getUuid("package_id"),
                r.getString("program_name"), r.getUuid("wake_device_id"), r.getInteger("lock_minutes"));
    }

    /**
     * Text of the agent cut to its limit; control characters other than line breaks and tabs (output only) are
     * dropped. {@code null} for nothing.
     */
    static String clean(String value, int max, boolean lines) {
        if (value == null || value.isEmpty()) {
            return null;
        }
        StringBuilder b = new StringBuilder(Math.min(value.length(), max));
        for (int i = 0; i < value.length() && b.length() < max; i++) {
            char c = value.charAt(i);
            boolean allowedControl = lines && (c == '\n' || c == '\t' || c == '\r');
            if (c == 0 || (Character.isISOControl(c) && !allowedControl)) {
                continue;
            }
            b.append(c);
        }
        if (b.length() > 0 && Character.isHighSurrogate(b.charAt(b.length() - 1))) {
            b.setLength(b.length() - 1);
        }
        return b.isEmpty() ? null : b.toString();
    }

    private static String shortName(String name) {
        return name != null && name.length() > 200 ? name.substring(0, 200) : name;
    }

    /** The task for the agent, signed when the server has a key (D-256). */
    private Delivery delivery(UUID device, Row r, long left) {
        UUID id = r.getUuid("id");
        String kind = r.getString("kind");
        String command = r.getString("command");
        if (!key.available()) {
            return new Delivery(id, kind, command, left, null, null, null);
        }
        Map<String, Object> document = new LinkedHashMap<>();
        document.put("purpose", SIGNED_PURPOSE);
        document.put("format", SIGNED_FORMAT);
        document.put("taskId", id.toString());
        document.put("deviceId", device.toString());
        document.put("kind", kind);
        document.put("command", command);
        document.put("issuedAt", r.getInstant("created_at").truncatedTo(ChronoUnit.SECONDS).toString());
        document.put("expiresAt", r.getInstant("expires_at").truncatedTo(ChronoUnit.SECONDS).toString());
        // D-258: what to install (its SHA-256 binds the file) or which program to remove.
        if (r.getUuid("package_id") != null) {
            Map<String, Object> pkg = new LinkedHashMap<>();
            pkg.put("id", r.getUuid("package_id").toString());
            pkg.put("name", r.getString("package_name"));
            pkg.put("version", r.getString("package_version"));
            pkg.put("fileType", r.getString("file_type"));
            pkg.put("silent", r.getString("silent"));
            pkg.put("size", r.getLong("package_size"));
            pkg.put("sha256", r.getString("sha256"));
            document.put("package", pkg);
        }
        if (r.getString("program_name") != null) {
            document.put("programName", r.getString("program_name"));
        }
        // D-270: the screen session and the viewer the person at the computer is asked to accept.
        if (r.getUuid("screen_session_id") != null) {
            document.put("screenSessionId", r.getUuid("screen_session_id").toString());
            document.put("viewer", r.getString("viewer"));
            // D-272: control of mouse and keyboard is asked only when the signed task says so.
            document.put("control", Boolean.TRUE.equals(r.getBoolean("screen_control")));
        }
        // D-280: the computer to wake, with its hardware and last addresses read now; the length and notice of a lock.
        if (r.getUuid("wake_device_id") != null) {
            Map<String, Object> wake = new LinkedHashMap<>();
            wake.put("deviceId", r.getUuid("wake_device_id").toString());
            wake.put("macs", macs(r.getString("wake_networks")));
            wake.put("addresses", words(r.getString("wake_addresses")));
            document.put("wake", wake);
        }
        if (r.getInteger("lock_minutes") != null) {
            document.put("lockMinutes", r.getInteger("lock_minutes"));
            document.put("lockMessage", r.getString("lock_message"));
        }
        byte[] bytes = JSON.writeValueAsBytes(document);
        return new Delivery(id, kind, command, left, bytes, key.sign(bytes), key.keyId());
    }

    /** The id of the key that signs tasks now, or {@code null} when tasks go unsigned (D-256). */
    public String signingKeyId() {
        return key.available() ? key.keyId() : null;
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    private static OrganizationId manager(ConsolePrincipal p) {
        if (p == null || p.organization() == null || !p.permissions().contains("device.manage")) {
            throw new IllegalStateException("device tasks: not a user with device.manage");
        }
        return p.organization();
    }
}
