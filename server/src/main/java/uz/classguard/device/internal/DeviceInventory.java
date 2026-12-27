package uz.classguard.device.internal;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import tools.jackson.databind.json.JsonMapper;
import uz.classguard.device.api.AgentIdentity;
import uz.classguard.device.api.DeviceRegistration;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;

/**
 * Hardware and system inventory of a device (FR-INV-001, FR-INV-003; SRS §7.3; device map 5.12 to 5.14).
 * <ul>
 * <li>{@code PUT /agent/v1/inventory}: the agent reports the facts of §7.3 (only those: undefined fields are refused
 * by the strict JSON reader) or {@code unchanged: true}, with its own {@code collectedAt}. The device comes only from
 * the key of the TLS connection ({@link AgentIdentity}). Only an {@code active} device that is not a suspected copy may
 * report (FR-INV-001 precondition; FR-DEV-003). A value the agent could not read is absent, optionally with a reason
 * in {@code unknown}. A change of any value but the free disk space writes a history entry naming the changed parts;
 * the first report writes "inventory received". No audit record (SRS §7.4).</li>
 * <li>{@code GET /api/v1/devices/{id}/inventory} ({@code device.read}, room reach of D-186): the stored values with the
 * collection time, the time of the last full report and of the last confirmation.</li>
 * </ul>
 * <li>Installed software (AC-07.2, application map 9.1, 9.5): the optional {@code software} list of a full report
 * replaces the stored list ({@code app.device_software}); absent, the stored list stays. The first list writes
 * "software received", later installs, removals and version changes one "software changed" history entry.
 * {@code GET /api/v1/devices/{id}/software} lists it, optionally filtered by a name search.</li>
 * </ul>
 * <li>Protection state (FR-INV-002, FR-INV-004, D-239): the optional {@code protection} part of a full report gives
 * disk encryption, firewall and screen lock as {@code on} or {@code off} and the number of missing system updates with
 * the device's time of the search; a part the agent could not read is absent, optionally with a reason in its own
 * {@code unknown}. Absent, the stored state stays. A change of a stored state writes one "protection changed" history
 * entry; the first part writes "protection state received".</li>
 * <li>On request (FR-INV-001 main flow 1, FR-AGENT-006): a device task of kind {@code inventory}
 * ({@code POST /api/v1/devices/{id}/inventory-request}) makes the agent report at once.</li>
 * </ul>
 */
public class DeviceInventory {

    /** A device clock may run ahead a little; more is refused. */
    static final Duration CLOCK_AHEAD = Duration.ofMinutes(10);
    static final int MAX_REASON = 200;

    /** Text facts: field name of the API, column, largest length, label in the history. */
    private record Text(String field, String column, int max, String label) {
    }

    private static final List<Text> TEXTS = List.of(
            new Text("hostName", "host_name", 255, "device name"),
            new Text("manufacturer", "manufacturer", 200, "manufacturer"),
            new Text("model", "model", 200, "model"),
            new Text("serialNumber", "serial_number", 200, "serial number"),
            new Text("processor", "processor", 200, "processor"),
            new Text("systemName", "system_name", 200, "system name"),
            new Text("systemVersion", "system_version", 100, "system version"),
            new Text("systemBuild", "system_build", 100, "system build"),
            new Text("architecture", "architecture", 40, "architecture"));

    /** Every field that may be named in {@code unknown}. */
    static final List<String> FIELDS = List.of("hostName", "manufacturer", "model", "serialNumber", "processor",
            "processorCores", "memoryBytes", "diskBytes", "diskFreeBytes", "systemName", "systemVersion",
            "systemBuild", "architecture");

    /** The facts of §7.3 as the agent reports them; every value may be absent. */
    public record Facts(String hostName, String manufacturer, String model, String serialNumber, String processor,
            Integer processorCores, Long memoryBytes, Long diskBytes, Long diskFreeBytes, String systemName,
            String systemVersion, String systemBuild, String architecture, Map<String, String> unknown) {

        String text(String field) {
            return switch (field) {
                case "hostName" -> hostName;
                case "manufacturer" -> manufacturer;
                case "model" -> model;
                case "serialNumber" -> serialNumber;
                case "processor" -> processor;
                case "systemName" -> systemName;
                case "systemVersion" -> systemVersion;
                case "systemBuild" -> systemBuild;
                case "architecture" -> architecture;
                default -> throw new IllegalArgumentException(field);
            };
        }

        Object value(String field) {
            return switch (field) {
                case "processorCores" -> processorCores;
                case "memoryBytes" -> memoryBytes;
                case "diskBytes" -> diskBytes;
                case "diskFreeBytes" -> diskFreeBytes;
                default -> text(field);
            };
        }
    }

    /** Most programs one device may report. */
    public static final int MAX_PROGRAMS = 3000;
    static final int MAX_SUMMARY = 500;

    /** One installed program; {@code version} is empty when the system names none. */
    public record Program(String name, String version, String publisher) {
    }

    /** Parts of the protection state that may be named in its {@code unknown}. */
    static final List<String> PROTECTION_PARTS = List.of("diskEncryption", "firewall", "screenLock", "updates");

    /**
     * The protection state of §7.3 (FR-INV-002, FR-INV-004): {@code on} or {@code off} per part, absent when unknown;
     * {@code updatesMissing} with the device's time of the search; reasons for unknown parts.
     */
    public record Protection(String diskEncryption, String firewall, String screenLock, Integer updatesMissing,
            Instant updatesCheckedAt, Map<String, String> unknown) {

        String state(String part) {
            return switch (part) {
                case "diskEncryption" -> diskEncryption;
                case "firewall" -> firewall;
                case "screenLock" -> screenLock;
                default -> throw new IllegalArgumentException(part);
            };
        }
    }

    /**
     * One report: {@code unchanged} without facts, or the facts with the installed software and the protection
     * state when collected.
     */
    public record Report(Instant collectedAt, boolean unchanged, Facts facts, List<Program> software,
            Protection protection, List<Adapter> networks) {
        public Report(Instant collectedAt, boolean unchanged, Facts facts, List<Program> software,
                Protection protection) {
            this(collectedAt, unchanged, facts, software, protection, null);
        }

        public Report(Instant collectedAt, boolean unchanged, Facts facts, List<Program> software) {
            this(collectedAt, unchanged, facts, software, null, null);
        }

        public Report(Instant collectedAt, boolean unchanged, Facts facts) {
            this(collectedAt, unchanged, facts, null, null, null);
        }
    }

    /**
     * One network adapter (map 5.17, D-273): name, hardware address and IPv4 addresses. At most 8 adapters with at most
     * 4 addresses each; the addresses are what the device list shows and searches, the hardware address is for
     * Wake-on-LAN. An absent list leaves the stored one as it is.
     */
    public record Adapter(String name, String mac, List<String> ipv4) {
        public Adapter {
            ipv4 = ipv4 == null ? List.of() : List.copyOf(ipv4);
        }
    }

    static final int MAX_ADAPTERS = 8;
    static final int MAX_ADAPTER_ADDRESSES = 4;
    private static final java.util.regex.Pattern MAC = java.util.regex.Pattern.compile("^([0-9a-f]{2}:){5}[0-9a-f]{2}$");
    private static final java.util.regex.Pattern IPV4 = java.util.regex.Pattern.compile(
            "^((25[0-5]|2[0-4][0-9]|1[0-9][0-9]|[1-9]?[0-9])\\.){3}(25[0-5]|2[0-4][0-9]|1[0-9][0-9]|[1-9]?[0-9])$");

    /** Checks the adapters of a report; {@code null} stays {@code null}. */
    static List<Adapter> adapters(List<Adapter> list) {
        if (list == null) {
            return null;
        }
        if (list.size() > MAX_ADAPTERS) {
            throw new DeviceRegistration.InvalidFact("networks");
        }
        List<Adapter> out = new ArrayList<>();
        for (Adapter a : list) {
            if (a == null || a.name() == null || a.name().isBlank() || a.name().strip().length() > 100
                    || control(a.name()) || a.mac() == null || !MAC.matcher(a.mac()).matches()
                    || a.ipv4().size() > MAX_ADAPTER_ADDRESSES
                    || a.ipv4().stream().anyMatch(ip -> ip == null || !IPV4.matcher(ip).matches())) {
                throw new DeviceRegistration.InvalidFact("networks");
            }
            out.add(new Adapter(a.name().strip(), a.mac(), a.ipv4()));
        }
        return List.copyOf(out);
    }

    /** The stored software list of a device: collection time, number of programs, those matching the search. */
    public record Software(Instant collectedAt, int total, List<Program> items) {
    }

    public sealed interface Outcome {
        /** 200: stored; {@code changed} names the parts that changed (empty: only free space or nothing). */
        record Stored(boolean first, List<String> changed) implements Outcome {
        }

        /** 200: {@code unchanged} confirmed. */
        record Confirmed() implements Outcome {
        }

        /** 409 {@code inventory_needed}: {@code unchanged} while the server has no inventory of the device. */
        record Needed() implements Outcome {
        }

        /** 409 {@code device_not_active}: pending, or a suspected copy. */
        record NotActive() implements Outcome {
        }

        /** 401 {@code credential_refused}. */
        record Refused() implements Outcome {
        }

        /** 403 {@code organization_suspended}. */
        record Suspended() implements Outcome {
        }

        /** 422 {@code invalid_value} with the field. */
        record Invalid(String field) implements Outcome {
        }
    }

    /** What the console shows; {@code protection} and {@code protectionAt} are null before the first part. */
    public record Stored(Facts facts, Instant collectedAt, Instant receivedAt, Instant confirmedAt,
            Protection protection, Instant protectionAt, List<Adapter> networks) {
        public Stored(Facts facts, Instant collectedAt, Instant receivedAt, Instant confirmedAt,
                Protection protection, Instant protectionAt) {
            this(facts, collectedAt, receivedAt, confirmedAt, protection, protectionAt, null);
        }

        public Stored(Facts facts, Instant collectedAt, Instant receivedAt, Instant confirmedAt) {
            this(facts, collectedAt, receivedAt, confirmedAt, null, null, null);
        }
    }

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String COLUMNS = "collected_at, received_at, confirmed_at, host_name, manufacturer, model,"
            + " serial_number, processor, processor_cores, memory_bytes, disk_bytes, disk_free_bytes, system_name,"
            + " system_version, system_build, architecture, unknown::text AS unknown, software_count, disk_encryption,"
            + " firewall, screen_lock, updates_missing, updates_checked_at, protection_unknown::text AS"
            + " protection_unknown, protection_at, networks::text AS networks";

    private final Storage storage;
    private final AgentIdentity identity;

    public DeviceInventory(Storage storage, AgentIdentity identity) {
        this.storage = storage;
        this.identity = identity;
    }

    /**
     * @param connectionCertificates the client certificates of the TLS connection
     */
    public Outcome report(Report report, Object connectionCertificates) {
        Report checked;
        try {
            checked = check(report);
        } catch (DeviceRegistration.InvalidFact e) {
            return new Outcome.Invalid(e.field());
        }
        Optional<AgentIdentity.Claim> claim = identity.claim(connectionCertificates);
        if (claim.isEmpty()) {
            return new Outcome.Refused();
        }
        OrganizationId organization = claim.get().organization();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            switch (identity.check(s, claim.get(), true)) {
                case AgentIdentity.Check.Refused r -> {
                    return new Outcome.Refused();
                }
                case AgentIdentity.Check.Suspended x -> {
                    return new Outcome.Suspended();
                }
                case AgentIdentity.Check.Valid v -> {
                    return store(s, organization, v, checked);
                }
            }
        });
    }

    private Outcome store(StorageSession s, OrganizationId organization, AgentIdentity.Check.Valid device,
            Report report) {
        boolean copy = s.queryOne("SELECT suspected_copy FROM app.device WHERE id = ?", device.device())
                .map(r -> Boolean.TRUE.equals(r.getBoolean("suspected_copy"))).orElse(true);
        if (!"active".equals(device.state()) || copy) {
            return new Outcome.NotActive();
        }
        Instant now = s.queryOne("SELECT now() AS now").map(r -> r.getInstant("now"))
                .orElseThrow(() -> new IllegalStateException("inventory: no database time"));
        if (report.collectedAt().isAfter(now.plus(CLOCK_AHEAD))) {
            return new Outcome.Invalid("collectedAt");
        }
        Instant collected = report.collectedAt().isAfter(now) ? now : report.collectedAt();
        Optional<Row> before = s.queryOne("SELECT " + COLUMNS + " FROM app.device_inventory WHERE device_id = ?"
                + " FOR UPDATE", device.device());
        if (report.unchanged()) {
            if (before.isEmpty()) {
                return new Outcome.Needed();
            }
            s.update("UPDATE app.device_inventory SET confirmed_at = ?, collected_at = greatest(collected_at, ?)"
                    + " WHERE device_id = ?", now, collected, device.device());
            return new Outcome.Confirmed();
        }
        Facts f = report.facts();
        String unknown = JSON.writeValueAsString(new TreeMap<>(f.unknown()));
        Object[] values = {f.hostName(), f.manufacturer(), f.model(), f.serialNumber(), f.processor(),
            f.processorCores(), f.memoryBytes(), f.diskBytes(), f.diskFreeBytes(), f.systemName(), f.systemVersion(),
            f.systemBuild(), f.architecture()};
        List<String> changed;
        if (before.isEmpty()) {
            List<Object> parameters = new ArrayList<>(List.of(organization, device.device(), collected, now, now));
            parameters.addAll(java.util.Arrays.asList(values));
            parameters.add(unknown);
            s.update("INSERT INTO app.device_inventory (organization_id, device_id, collected_at, received_at,"
                    + " confirmed_at, host_name, manufacturer, model, serial_number, processor, processor_cores,"
                    + " memory_bytes, disk_bytes, disk_free_bytes, system_name, system_version, system_build,"
                    + " architecture, unknown) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?,"
                    + " CAST(? AS jsonb))", parameters.toArray());
            changed = List.of();
            history(s, organization, device.device(), now, "inventory_received",
                    "First hardware and system inventory received.");
            software(s, organization, device.device(), now, false, report.software());
            protection(s, organization, device.device(), now, null, report.protection());
            networks(s, device.device(), report.networks());
        } else {
            changed = changes(facts(before.get()), f);
            List<Object> parameters = new ArrayList<>(List.of(collected, now, now));
            parameters.addAll(java.util.Arrays.asList(values));
            parameters.add(unknown);
            parameters.add(device.device());
            s.update("UPDATE app.device_inventory SET collected_at = ?, received_at = ?, confirmed_at = ?,"
                    + " host_name = ?, manufacturer = ?, model = ?, serial_number = ?, processor = ?,"
                    + " processor_cores = ?, memory_bytes = ?, disk_bytes = ?, disk_free_bytes = ?, system_name = ?,"
                    + " system_version = ?, system_build = ?, architecture = ?, unknown = CAST(? AS jsonb)"
                    + " WHERE device_id = ?", parameters.toArray());
            if (!changed.isEmpty()) {
                history(s, organization, device.device(), now, "inventory_changed",
                        "Inventory changed: " + String.join(", ", changed) + ".");
            }
            software(s, organization, device.device(), now, before.get().getLong("software_count") != null,
                    report.software());
            protection(s, organization, device.device(), now, protectionOf(before.get()), report.protection());
            networks(s, device.device(), report.networks());
        }
        return new Outcome.Stored(before.isEmpty(), changed);
    }

    /** Stores reported adapters and their addresses, the latter searchable from the device list (D-273). */
    private static void networks(StorageSession s, UUID device, List<Adapter> networks) {
        if (networks == null) {
            return;
        }
        List<String> addresses = networks.stream().flatMap(a -> a.ipv4().stream()).distinct().toList();
        s.update("UPDATE app.device_inventory SET networks = CAST(? AS jsonb), addresses = string_to_array(?, ' ')"
                + " WHERE device_id = ?", JSON.writeValueAsString(networks), String.join(" ", addresses), device);
    }

    static List<Adapter> networksOf(Row r) {
        String text = r.getString("networks");
        if (text == null) {
            return null;
        }
        List<Adapter> out = new ArrayList<>();
        for (tools.jackson.databind.JsonNode n : JSON.readTree(text)) {
            List<String> ipv4 = new ArrayList<>();
            n.path("ipv4").forEach(ip -> ipv4.add(ip.asString()));
            out.add(new Adapter(n.path("name").asString(), n.path("mac").asString(), ipv4));
        }
        return List.copyOf(out);
    }

    /** Stores a reported protection state and writes the history entry of what changed. */
    private static void protection(StorageSession s, OrganizationId organization, UUID device, Instant now,
            Protection before, Protection after) {
        if (after == null) {
            return;
        }
        Instant checked = after.updatesCheckedAt() == null ? null
                : after.updatesCheckedAt().isAfter(now) ? now : after.updatesCheckedAt();
        s.update("UPDATE app.device_inventory SET disk_encryption = ?, firewall = ?, screen_lock = ?,"
                + " updates_missing = ?, updates_checked_at = ?, protection_unknown = CAST(? AS jsonb),"
                + " protection_at = ? WHERE device_id = ?", after.diskEncryption(), after.firewall(),
                after.screenLock(), after.updatesMissing(), checked,
                JSON.writeValueAsString(new TreeMap<>(after.unknown())), now, device);
        if (before == null) {
            history(s, organization, device, now, "protection_received", "Protection state received: "
                    + protectionText(after) + ".");
            return;
        }
        String changes = protectionChanges(before, after);
        if (changes != null) {
            history(s, organization, device, now, "protection_changed", changes);
        }
    }

    private static final Map<String, String> PART_LABELS = Map.of("diskEncryption", "disk encryption",
            "firewall", "firewall", "screenLock", "screen lock");

    static String protectionText(Protection p) {
        List<String> parts = new ArrayList<>();
        for (String part : List.of("diskEncryption", "firewall", "screenLock")) {
            parts.add(PART_LABELS.get(part) + " " + (p.state(part) == null ? "unknown" : p.state(part)));
        }
        parts.add("missing updates " + (p.updatesMissing() == null ? "unknown" : p.updatesMissing()));
        return String.join(", ", parts);
    }

    /** "Protection changed: firewall on → off, ..." or {@code null} when no state and no update count changed. */
    static String protectionChanges(Protection before, Protection after) {
        List<String> changed = new ArrayList<>();
        for (String part : List.of("diskEncryption", "firewall", "screenLock")) {
            if (!Objects.equals(before.state(part), after.state(part))) {
                changed.add(PART_LABELS.get(part) + " " + shownState(before.state(part)) + " → "
                        + shownState(after.state(part)));
            }
        }
        if (!Objects.equals(before.updatesMissing(), after.updatesMissing())) {
            changed.add("missing updates " + shownCount(before.updatesMissing()) + " → "
                    + shownCount(after.updatesMissing()));
        }
        return changed.isEmpty() ? null : "Protection changed: " + String.join(", ", changed) + ".";
    }

    private static String shownState(String state) {
        return state == null ? "unknown" : state;
    }

    private static String shownCount(Integer count) {
        return count == null ? "unknown" : count.toString();
    }

    @SuppressWarnings("unchecked")
    private static Protection protectionOf(Row r) {
        if (r.getInstant("protection_at") == null) {
            return null;
        }
        Map<String, String> unknown = JSON.readValue(r.getString("protection_unknown"), TreeMap.class);
        Integer missing = r.getLong("updates_missing") == null ? null : r.getLong("updates_missing").intValue();
        return new Protection(r.getString("disk_encryption"), r.getString("firewall"), r.getString("screen_lock"),
                missing, r.getInstant("updates_checked_at"), Map.copyOf(unknown));
    }

    /** Replaces the stored software list with a reported one and writes the history entry. */
    private static void software(StorageSession s, OrganizationId organization, UUID device, Instant now,
            boolean hadList, List<Program> software) {
        if (software == null) {
            return;
        }
        List<Program> before = hadList ? programs(s, device, null) : List.of();
        s.update("DELETE FROM app.device_software WHERE device_id = ?", device);
        for (Program p : software) {
            s.update("INSERT INTO app.device_software (organization_id, device_id, name, version, publisher)"
                    + " VALUES (?, ?, ?, ?, ?)", organization, device, p.name(), p.version(), p.publisher());
        }
        s.update("UPDATE app.device_inventory SET software_count = ? WHERE device_id = ?", software.size(), device);
        if (!hadList) {
            history(s, organization, device, now, "software_received", "Installed software received: "
                    + software.size() + (software.size() == 1 ? " program." : " programs."));
            return;
        }
        String changes = softwareChanges(before, software);
        if (changes != null) {
            history(s, organization, device, now, "software_changed", changes);
        }
    }

    private static List<Program> programs(StorageSession s, UUID device, String search) {
        String filter = search == null ? "" : " AND strpos(lower(name), ?) > 0";
        Object[] parameters = search == null ? new Object[] {device} : new Object[] {device, search.toLowerCase()};
        return s.query("SELECT name, version, publisher FROM app.device_software WHERE device_id = ?" + filter
                + " ORDER BY lower(name), name, version", parameters).stream()
                .map(r -> new Program(r.getString("name"), r.getString("version"), r.getString("publisher")))
                .toList();
    }

    /**
     * The history text of a software change, or {@code null} when no program was installed, removed or changed its
     * version; at most {@link #MAX_SUMMARY} characters, the rest counted.
     */
    static String softwareChanges(List<Program> before, List<Program> after) {
        Map<String, java.util.SortedSet<String>> old = versions(before);
        Map<String, java.util.SortedSet<String>> now = versions(after);
        List<String> installed = new ArrayList<>();
        List<String> removed = new ArrayList<>();
        List<String> updated = new ArrayList<>();
        for (Map.Entry<String, java.util.SortedSet<String>> e : now.entrySet()) {
            java.util.SortedSet<String> was = old.get(e.getKey());
            if (was == null) {
                installed.add(named(e.getKey(), e.getValue()));
            } else if (!was.equals(e.getValue())) {
                updated.add(e.getKey() + " " + shown(was) + " → " + shown(e.getValue()));
            }
        }
        for (Map.Entry<String, java.util.SortedSet<String>> e : old.entrySet()) {
            if (!now.containsKey(e.getKey())) {
                removed.add(named(e.getKey(), e.getValue()));
            }
        }
        if (installed.isEmpty() && removed.isEmpty() && updated.isEmpty()) {
            return null;
        }
        List<String> parts = new ArrayList<>();
        for (String p : installed) {
            parts.add("installed " + p);
        }
        for (String p : updated) {
            parts.add("updated " + p);
        }
        for (String p : removed) {
            parts.add("removed " + p);
        }
        StringBuilder text = new StringBuilder("Software changed: ");
        int shown = 0;
        for (String part : parts) {
            String next = (shown == 0 ? "" : "; ") + part;
            String rest = " (+" + (parts.size() - shown - 1) + " more).";
            if (text.length() + next.length() + (shown == parts.size() - 1 ? 1 : rest.length()) > MAX_SUMMARY) {
                break;
            }
            text.append(next);
            shown++;
        }
        if (shown == 0) {
            return "Software changed: " + parts.size() + " programs.";
        }
        return text + (shown < parts.size() ? " (+" + (parts.size() - shown) + " more)." : ".");
    }

    private static Map<String, java.util.SortedSet<String>> versions(List<Program> programs) {
        Map<String, java.util.SortedSet<String>> map = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (Program p : programs) {
            map.computeIfAbsent(p.name(), k -> new java.util.TreeSet<>()).add(p.version());
        }
        return map;
    }

    private static String named(String name, java.util.SortedSet<String> versions) {
        String v = shown(versions);
        return v.isEmpty() ? name : name + " " + v;
    }

    private static String shown(java.util.SortedSet<String> versions) {
        return String.join(", ", versions.stream().filter(v -> !v.isEmpty()).toList());
    }

    /** The labels of the changed values, in the order of §7.3; the free disk space is left out (it always moves). */
    static List<String> changes(Facts before, Facts after) {
        List<String> changed = new ArrayList<>();
        for (String field : FIELDS) {
            if (!"diskFreeBytes".equals(field) && !Objects.equals(before.value(field), after.value(field))) {
                changed.add(label(field));
            }
        }
        return changed;
    }

    private static String label(String field) {
        return switch (field) {
            case "processorCores" -> "processor cores";
            case "memoryBytes" -> "memory";
            case "diskBytes" -> "disk size";
            case "diskFreeBytes" -> "free disk space";
            default -> TEXTS.stream().filter(t -> t.field().equals(field)).findFirst().orElseThrow().label();
        };
    }

    private static void history(StorageSession s, OrganizationId organization, UUID device, Instant now, String type,
            String summary) {
        s.update("INSERT INTO app.device_event (organization_id, id, device_id, occurred_at, type, summary)"
                + " VALUES (?, ?, ?, ?, ?, ?)", organization, UUID.randomUUID(), device, now, type, summary);
    }

    /** The stored inventory of a device the reader reaches; empty for a foreign device or none stored yet. */
    public Optional<Optional<Stored>> read(ConsolePrincipal reader, UUID device) {
        OrganizationId organization = reader.organization();
        return storage.inOrganization(organization, Access.READ_ONLY, s -> {
            if (s.queryOne("SELECT id FROM app.device WHERE id = ?", device).isEmpty()
                    || !DeviceScope.reaches(s, reader, device)) {
                return Optional.<Optional<Stored>>empty();
            }
            return Optional.of(s.queryOne("SELECT " + COLUMNS + " FROM app.device_inventory WHERE device_id = ?",
                    device).map(r -> new Stored(facts(r), r.getInstant("collected_at"), r.getInstant("received_at"),
                    r.getInstant("confirmed_at"), protectionOf(r), r.getInstant("protection_at"), networksOf(r))));
        });
    }

    /**
     * The installed software of a device the reader reaches: empty for a foreign or unreached device; inside, empty
     * while no list was received. {@code search} filters names (case ignored).
     */
    public Optional<Optional<Software>> software(ConsolePrincipal reader, UUID device, String search) {
        String term = search == null || search.isBlank() ? null : search.strip();
        return storage.inOrganization(reader.organization(), Access.READ_ONLY, s -> {
            if (s.queryOne("SELECT id FROM app.device WHERE id = ?", device).isEmpty()
                    || !DeviceScope.reaches(s, reader, device)) {
                return Optional.<Optional<Software>>empty();
            }
            Optional<Row> inv = s.queryOne("SELECT collected_at, software_count FROM app.device_inventory"
                    + " WHERE device_id = ? AND software_count IS NOT NULL", device);
            return Optional.of(inv.map(r -> new Software(r.getInstant("collected_at"),
                    r.getLong("software_count").intValue(), programs(s, device, term))));
        });
    }

    @SuppressWarnings("unchecked")
    private static Facts facts(Row r) {
        Map<String, String> unknown = JSON.readValue(r.getString("unknown"), TreeMap.class);
        Integer cores = r.getLong("processor_cores") == null ? null : r.getLong("processor_cores").intValue();
        return new Facts(r.getString("host_name"), r.getString("manufacturer"), r.getString("model"),
                r.getString("serial_number"), r.getString("processor"), cores, r.getLong("memory_bytes"),
                r.getLong("disk_bytes"), r.getLong("disk_free_bytes"), r.getString("system_name"),
                r.getString("system_version"), r.getString("system_build"), r.getString("architecture"),
                Map.copyOf(unknown));
    }

    /**
     * Checks and normalizes a report: texts stripped, blank is absent; numbers in range; a reason only for a field
     * without a value.
     *
     * @throws DeviceRegistration.InvalidFact naming the first value that is not acceptable
     */
    static Report check(Report r) {
        if (r == null || r.collectedAt() == null) {
            throw new DeviceRegistration.InvalidFact("collectedAt");
        }
        if (r.unchanged()) {
            if (r.facts() != null || r.software() != null || r.protection() != null || r.networks() != null) {
                throw new DeviceRegistration.InvalidFact("unchanged");
            }
            return r;
        }
        Facts f = r.facts();
        if (f == null) {
            throw new DeviceRegistration.InvalidFact("unchanged");
        }
        Map<String, String> texts = new LinkedHashMap<>();
        for (Text t : TEXTS) {
            String v = f.text(t.field());
            v = v == null || v.isBlank() ? null : v.strip();
            if (v != null && (v.length() > t.max() || v.chars().anyMatch(Character::isISOControl))) {
                throw new DeviceRegistration.InvalidFact(t.field());
            }
            texts.put(t.field(), v);
        }
        if (f.processorCores() != null && (f.processorCores() < 1 || f.processorCores() > 4096)) {
            throw new DeviceRegistration.InvalidFact("processorCores");
        }
        if (f.memoryBytes() != null && f.memoryBytes() <= 0) {
            throw new DeviceRegistration.InvalidFact("memoryBytes");
        }
        if (f.diskBytes() != null && f.diskBytes() <= 0) {
            throw new DeviceRegistration.InvalidFact("diskBytes");
        }
        if (f.diskFreeBytes() != null && (f.diskFreeBytes() < 0
                || (f.diskBytes() != null && f.diskFreeBytes() > f.diskBytes()) || f.diskBytes() == null)) {
            throw new DeviceRegistration.InvalidFact("diskFreeBytes");
        }
        Map<String, String> unknown = new TreeMap<>();
        Map<String, String> given = f.unknown() == null ? Map.of() : f.unknown();
        for (Map.Entry<String, String> e : given.entrySet()) {
            String reason = e.getValue() == null ? "" : e.getValue().strip();
            boolean field = FIELDS.contains(e.getKey()) || "software".equals(e.getKey());
            if (!field || reason.isEmpty() || reason.length() > MAX_REASON
                    || reason.chars().anyMatch(Character::isISOControl)) {
                throw new DeviceRegistration.InvalidFact("unknown." + (field ? e.getKey() : "field"));
            }
            unknown.put(e.getKey(), reason);
        }
        Facts normalized = new Facts(texts.get("hostName"), texts.get("manufacturer"), texts.get("model"),
                texts.get("serialNumber"), texts.get("processor"), f.processorCores(), f.memoryBytes(),
                f.diskBytes(), f.diskFreeBytes(), texts.get("systemName"), texts.get("systemVersion"),
                texts.get("systemBuild"), texts.get("architecture"), Map.copyOf(unknown));
        for (String field : unknown.keySet()) {
            if ("software".equals(field) ? r.software() != null : normalized.value(field) != null) {
                throw new DeviceRegistration.InvalidFact("unknown." + field);
            }
        }
        return new Report(r.collectedAt(), false, normalized, programs(r.software()), protection(r.protection(),
                r.collectedAt()), adapters(r.networks()));
    }

    /**
     * Checks a protection part: each state {@code on}, {@code off} or absent; a missing-update count from 0 to 100,000
     * only with the time of its search, which is not after the collection time; a reason only for an absent part.
     */
    static Protection protection(Protection p, Instant collectedAt) {
        if (p == null) {
            return null;
        }
        for (String part : List.of("diskEncryption", "firewall", "screenLock")) {
            String state = p.state(part);
            if (state != null && !state.equals("on") && !state.equals("off")) {
                throw new DeviceRegistration.InvalidFact("protection." + part);
            }
        }
        if (p.updatesMissing() != null && (p.updatesMissing() < 0 || p.updatesMissing() > 100_000
                || p.updatesCheckedAt() == null)) {
            throw new DeviceRegistration.InvalidFact("protection.updatesMissing");
        }
        if (p.updatesCheckedAt() != null && (p.updatesMissing() == null
                || p.updatesCheckedAt().isAfter(collectedAt))) {
            throw new DeviceRegistration.InvalidFact("protection.updatesCheckedAt");
        }
        Map<String, String> unknown = new TreeMap<>();
        Map<String, String> given = p.unknown() == null ? Map.of() : p.unknown();
        for (Map.Entry<String, String> e : given.entrySet()) {
            String reason = e.getValue() == null ? "" : e.getValue().strip();
            boolean part = PROTECTION_PARTS.contains(e.getKey());
            boolean absent = part && (e.getKey().equals("updates") ? p.updatesMissing() == null
                    : p.state(e.getKey()) == null);
            if (!part || !absent || reason.isEmpty() || reason.length() > MAX_REASON || control(reason)) {
                throw new DeviceRegistration.InvalidFact("protection.unknown." + (part ? e.getKey() : "field"));
            }
            unknown.put(e.getKey(), reason);
        }
        return new Protection(p.diskEncryption(), p.firewall(), p.screenLock(), p.updatesMissing(),
                p.updatesCheckedAt(), Map.copyOf(unknown));
    }

    /**
     * Normalizes a software list: texts stripped, a blank version is empty, a blank publisher absent; a repeated name
     * and version is kept once; sorted by name.
     */
    static List<Program> programs(List<Program> given) {
        if (given == null) {
            return null;
        }
        if (given.size() > MAX_PROGRAMS) {
            throw new DeviceRegistration.InvalidFact("software");
        }
        Map<String, Program> unique = new TreeMap<>();
        for (int i = 0; i < given.size(); i++) {
            Program p = given.get(i);
            String at = "software[" + (i + 1) + "]";
            if (p == null) {
                throw new DeviceRegistration.InvalidFact(at);
            }
            String name = p.name() == null ? "" : p.name().strip();
            String version = p.version() == null ? "" : p.version().strip();
            String publisher = p.publisher() == null || p.publisher().isBlank() ? null : p.publisher().strip();
            if (name.isEmpty() || name.length() > 200 || control(name)) {
                throw new DeviceRegistration.InvalidFact(at + ".name");
            }
            if (version.length() > 100 || control(version)) {
                throw new DeviceRegistration.InvalidFact(at + ".version");
            }
            if (publisher != null && (publisher.length() > 200 || control(publisher))) {
                throw new DeviceRegistration.InvalidFact(at + ".publisher");
            }
            unique.putIfAbsent(name.toLowerCase(java.util.Locale.ROOT) + "\u0000" + name + "\u0000" + version,
                    new Program(name, version, publisher));
        }
        return List.copyOf(unique.values());
    }

    private static boolean control(String text) {
        return text.chars().anyMatch(Character::isISOControl);
    }
}
