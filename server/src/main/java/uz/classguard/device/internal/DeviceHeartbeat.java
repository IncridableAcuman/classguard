package uz.classguard.device.internal;

import java.security.PublicKey;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.regex.Pattern;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.device.api.DeviceRegistration;
import uz.classguard.device.api.RulesChecksum;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.DeviceKeys;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;

/**
 * The heartbeat of an agent ({@code POST /agent/v1/heartbeat}, SRS §6.3, FR-MON-001; classroom track C-5a, D-157,
 * D-169, D-173, D-174).
 * <ol>
 * <li><b>Who</b>: only the device key proven in the TLS handshake of the agent name (ADR-009, D-156 condition 7); no
 * field of the body names the device (FR-AGENT-003). Its fingerprint is looked up once across organizations
 * ({@code lookup.device_credential}, DATABASE_ARCHITECTURE §3.4) and everything else is decided under a row lock of the
 * device in that organization (D-156 conditions 5 and 6: the credential is checked on every request).</li>
 * <li><b>Refused</b> (401 {@code credential_refused}, one neutral answer): no key, unknown or ended credential, a
 * credential older than 90 days (FR-AGENT-004), a revoked or retired device. 403 {@code organization_suspended} for a
 * suspended organization (SRS §6.3).</li>
 * <li><b>Accepted</b>: the database time is stored as the last contact (FR-MON-001/2: the device clock plays no part);
 * a pending device becomes active at its first accepted heartbeat (FR-DEV-002 step 4) with a history entry and the
 * record {@code device.activated}; the credential's first use is set once; agent and system version are updated; the
 * account signed in now and whether it is an administrator are kept as the latest value only (D-173, D-174).</li>
 * </ol>
 * <b>Rules and events</b> (classroom track C-6): {@code policyChecksum} is the checksum of the rules the agent applies
 * now; a new value is stored with the database time ({@code applied_rules_*}), an absent one changes nothing. The
 * answer's {@code policyChanged} is true when the rules the device would get now ({@link RulesChecksum}) have another
 * checksum, so the agent fetches them at once. Up to {@value #MAX_EVENTS} events of the agent (other browsers stopped,
 * rules refused, browser policies not written) become history entries with a summary written by the server; a device
 * with {@value #MAX_EVENTS_PER_HOUR} such entries in the last hour gets no more (they are dropped, not refused).
 * <b>Copies</b> (FR-DEV-003, AC-05.6, D-27): {@code counter} rises with every heartbeat and is kept on the agent's
 * disk across restarts; {@code startId} names the agent's current start. The highest counter and the latest start are
 * stored. A counter that does not rise above the stored one means that two computers use one credential, or that a
 * snapshot was restored: the device is marked as a suspected copy with a history entry and the record
 * {@code device.suspected_copy}. A suspected copy keeps sending heartbeats but its answer never says
 * {@code policyChanged} and the rules route withholds new rules; only revocation and a new enrollment end it.
 * A heartbeat without a counter (an older agent) is not compared.
 * A key that a renewal replaced is refused like any ended key; {@link DeviceReplacedKeys} first marks its device as a
 * suspected copy when that is still meaningful (FR-DEV-003 main flow 3, map 5.19).
 * <b>Not built:</b> tasks (FR-AGENT-006) come later, so the answer has no task. A heartbeat writes no audit record
 * except the activation and the copy mark.
 */
public class DeviceHeartbeat {

    /** D-157: heartbeat every 30 s ±10 %. Returned to the agent, which adds its own variation. */
    public static final Duration INTERVAL = Duration.ofSeconds(30);
    static final int MAX_ACCOUNT = 256;
    private static final Pattern VERSION = Pattern.compile("[0-9A-Za-z][0-9A-Za-z.+_~-]{0,39}");
    private static final Set<String> LIVE = Set.of("pending", "active");
    static final int MAX_EVENTS = 10;
    static final int MAX_EVENTS_PER_HOUR = 120;
    static final int MAX_PROCESSES = 10;
    private static final Pattern CHECKSUM = Pattern.compile("[0-9a-f]{64}");
    private static final Pattern START_ID = Pattern.compile("[A-Za-z0-9-]{1,64}");
    private static final Pattern PROCESS = Pattern.compile("[A-Za-z0-9._ ()-]{1,64}");
    /** Event types of the agent and the history type each is stored as. */
    static final Set<String> EVENT_TYPES = Set.of("browsers_stopped", "rules_refused", "policies_failed");
    /** Why the agent refused rules, and how the history says it. */
    private static final java.util.Map<String, String> REFUSALS = java.util.Map.of(
            "signature", "the signature does not verify with the installed key",
            "device", "they are for another device",
            "older", "they are older than the rules applied",
            "format", "the computer does not understand them",
            "other", "they are not valid");

    /** One event the agent reports: {@code processes} for browsers_stopped, {@code reason} for rules_refused. */
    public record Event(String type, List<String> processes, String reason) {
    }

    /** What the agent reports; the device itself comes only from the TLS key. */
    public record Beat(String agentVersion, String osVersion, String sessionAccount, Boolean sessionAccountAdmin,
            String policyChecksum, List<Event> events, Long counter, String startId) {

        public Beat(String agentVersion, String osVersion, String sessionAccount, Boolean sessionAccountAdmin,
                String policyChecksum, List<Event> events) {
            this(agentVersion, osVersion, sessionAccount, sessionAccountAdmin, policyChecksum, events, null, null);
        }

        public Beat(String agentVersion, String osVersion, String sessionAccount, Boolean sessionAccountAdmin) {
            this(agentVersion, osVersion, sessionAccount, sessionAccountAdmin, null, List.of());
        }
    }

    public sealed interface Outcome {
        /**
         * 200: the server's time, the interval, whether the device just became active, whether its rules changed,
         * and whether it is a suspected copy (which gets no agent update either, map 6.10).
         */
        record Accepted(UUID deviceId, Instant serverTime, Duration interval, boolean activated, boolean policyChanged,
                boolean suspectedCopy, DeviceRemovalCodes.Open removal) implements Outcome {

            public Accepted(UUID deviceId, Instant serverTime, Duration interval, boolean activated,
                    boolean policyChanged) {
                this(deviceId, serverTime, interval, activated, policyChanged, false, null);
            }

            public Accepted(UUID deviceId, Instant serverTime, Duration interval, boolean activated,
                    boolean policyChanged, boolean suspectedCopy) {
                this(deviceId, serverTime, interval, activated, policyChanged, suspectedCopy, null);
            }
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

    private final Storage storage;
    private final AuditLog audit;
    private final AuditStorageState storageState;
    private final RulesChecksum rules;
    private final DeviceReplacedKeys replacedKeys;

    public DeviceHeartbeat(Storage storage, AuditLog audit, AuditStorageState storageState) {
        this(storage, audit, storageState, RulesChecksum.NONE);
    }

    public DeviceHeartbeat(Storage storage, AuditLog audit, AuditStorageState storageState, RulesChecksum rules) {
        this.storage = storage;
        this.audit = audit;
        this.storageState = storageState;
        this.rules = rules;
        this.replacedKeys = new DeviceReplacedKeys(storage, audit, storageState);
    }

    /**
     * @param connectionCertificates the client certificates of the TLS connection (servlet attribute
     *     {@link DeviceKeys#CERTIFICATE_ATTRIBUTE})
     * @param address the address of the direct connection, for the activation record
     */
    public Outcome beat(Beat beat, Object connectionCertificates, String address, String requestId) {
        Optional<PublicKey> key = DeviceKeys.fromConnection(connectionCertificates);
        if (key.isEmpty()) {
            return new Outcome.Refused();
        }
        Beat checked;
        try {
            checked = check(beat);
        } catch (DeviceRegistration.InvalidFact e) {
            return new Outcome.Invalid(e.field());
        }
        String fingerprint = DeviceKeys.fingerprint(key.get());
        Optional<Row> found = storage.inPlatform(Access.READ_ONLY, s -> s.queryOne(
                "SELECT organization_id, device_id FROM lookup.device_credential(?)", fingerprint));
        if (found.isEmpty()) {
            replacedKeys.refused(fingerprint, address, requestId);
            return new Outcome.Refused();
        }
        OrganizationId organization = new OrganizationId(found.get().getUuid("organization_id"));
        UUID device = found.get().getUuid("device_id");
        return storage.inOrganization(organization, Access.READ_WRITE,
                s -> decide(s, organization, device, fingerprint, checked, address, requestId));
    }

    private Outcome decide(StorageSession s, OrganizationId organization, UUID device, String fingerprint, Beat beat,
            String address, String requestId) {
        String organizationState = s.queryOne("SELECT state FROM app.organization WHERE id = ?", organization)
                .map(r -> r.getString("state")).orElse("unknown");
        if (!"active".equals(organizationState)) {
            return new Outcome.Suspended();
        }
        Optional<Row> locked = s.queryOne("SELECT name, state, suspected_copy, heartbeat_counter,"
                + " removal_code_hash, removal_code_expires_at FROM app.device WHERE id = ? FOR UPDATE", device);
        if (locked.isEmpty() || !LIVE.contains(locked.get().getString("state"))) {
            return new Outcome.Refused();
        }
        Instant now = s.queryOne("SELECT now() AS now").map(r -> r.getInstant("now"))
                .orElseThrow(() -> new IllegalStateException("heartbeat: no database time"));
        Optional<Row> credential = s.queryOne("SELECT id, first_used_at FROM app.device_credential"
                + " WHERE device_id = ? AND fingerprint = ? AND ended_at IS NULL AND started_at > ?", device,
                fingerprint, now.minus(DeviceRegistration.CREDENTIAL_LIFETIME));
        if (credential.isEmpty()) {
            return new Outcome.Refused();
        }
        boolean activate = "pending".equals(locked.get().getString("state"));
        if (activate) {
            // The activation is an ordinary change with an audit record (FR-AUD-004/6: 503 while storage is short).
            storageState.refuseOrdinaryChange();
            s.update("UPDATE app.device SET state = 'active', activated_at = ?, revision = revision + 1 WHERE id = ?",
                    now, device);
            s.update("INSERT INTO app.device_event (organization_id, id, device_id, occurred_at, type, summary)"
                    + " VALUES (?, ?, ?, ?, 'activated', ?)", organization, UUID.randomUUID(), device, now,
                    "First heartbeat accepted; the device is active.");
            String name = shortName(locked.get().getString("name"));
            TreeMap<String, String> details = new TreeMap<>();
            details.put("state_before", "pending");
            details.put("state_after", "active");
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.DEVICE, device, name, address,
                    "device.activated", AuditResult.SUCCESS, "device", device, name, details));
        }
        s.update("UPDATE app.device SET last_seen_at = ?, agent_version = ?, os_version = coalesce(?, os_version),"
                + " session_account = ?, session_account_admin = ? WHERE id = ?", now, beat.agentVersion(),
                beat.osVersion(), beat.sessionAccount(), beat.sessionAccountAdmin(), device);
        if (credential.get().getInstant("first_used_at") == null) {
            // FR-AGENT-004: the first use of a renewed credential ends the older ones.
            DeviceCredentialRenewal.firstUse(s, audit, storageState, organization, device,
                    credential.get().getUuid("id"), shortName(locked.get().getString("name")), address, requestId);
        }
        if (beat.policyChecksum() != null) {
            s.update("UPDATE app.device SET applied_rules_checksum = ?, applied_rules_at = ? WHERE id = ?"
                    + " AND applied_rules_checksum IS DISTINCT FROM ?", beat.policyChecksum(), now, device,
                    beat.policyChecksum());
        }
        if (!beat.events().isEmpty()) {
            long recent = s.queryOne("SELECT count(*) AS n FROM app.device_event WHERE device_id = ?"
                    + " AND occurred_at > ? AND type IN ('browsers_stopped', 'rules_refused', 'policies_failed')",
                    device, now.minus(Duration.ofHours(1))).map(r -> r.getLong("n")).orElse(0L);
            for (Event e : beat.events()) {
                if (recent++ >= MAX_EVENTS_PER_HOUR) {
                    break;
                }
                s.update("INSERT INTO app.device_event (organization_id, id, device_id, occurred_at, type, summary)"
                        + " VALUES (?, ?, ?, ?, ?, ?)", organization, UUID.randomUUID(), device, now, e.type(),
                        summary(e));
            }
        }
        boolean copy = Boolean.TRUE.equals(locked.get().getBoolean("suspected_copy"));
        if (beat.counter() != null) {
            Long highest = locked.get().getLong("heartbeat_counter");
            if (!copy && highest != null && beat.counter() <= highest) {
                copy = true;
                markCopy(s, organization, device, locked.get().getString("name"), now, beat.counter(), highest,
                        address, requestId);
            }
            s.update("UPDATE app.device SET heartbeat_counter = greatest(coalesce(heartbeat_counter, 0), ?),"
                    + " heartbeat_start_id = ? WHERE id = ?", beat.counter(), beat.startId(), device);
        }
        // A suspected copy gets no new policy (FR-DEV-003 alternative flow).
        boolean changed = !copy && rules.current(s, organization, device)
                .map(current -> !current.equals(beat.policyChecksum())).orElse(false);
        // Map 6.15 (D-267): an open removal code reaches the agent with every answer until it expires or is cancelled.
        Instant removalEnds = locked.get().getInstant("removal_code_expires_at");
        DeviceRemovalCodes.Open removal = removalEnds != null && removalEnds.isAfter(now)
                ? new DeviceRemovalCodes.Open(locked.get().getString("removal_code_hash"), removalEnds) : null;
        return new Outcome.Accepted(device, now, INTERVAL, activate, changed, copy, removal);
    }

    /** FR-DEV-003 main flow 3 and 4: the mark, its history entry and its audit record. */
    private void markCopy(StorageSession s, OrganizationId organization, UUID device, String deviceName, Instant now,
            long counter, long highest, String address, String requestId) {
        // An ordinary change with an audit record (FR-AUD-004/6): 503 while storage is short; the next heartbeat
        // marks it again.
        storageState.refuseOrdinaryChange();
        s.update("UPDATE app.device SET suspected_copy = true, revision = revision + 1 WHERE id = ?", device);
        s.update("INSERT INTO app.device_event (organization_id, id, device_id, occurred_at, type, summary)"
                + " VALUES (?, ?, ?, ?, 'suspected_copy', ?)", organization, UUID.randomUUID(), device, now,
                "Suspected copy: the heartbeat counter went back (" + counter + " after " + highest + "). Two"
                + " computers may use this device's credential, or a snapshot of the system was restored. ClassGuard"
                + " cannot tell which computer is the real one; it sends no new rules and no tasks. Revoke the device"
                + " and enroll the real computer again.");
        String name = shortName(deviceName);
        TreeMap<String, String> details = new TreeMap<>();
        details.put("counter", Long.toString(counter));
        details.put("highest_counter", Long.toString(highest));
        audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.DEVICE, device, name, address,
                "device.suspected_copy", AuditResult.SUCCESS, "device", device, name, details));
    }

    /**
     * Checks and normalizes what the agent reports.
     *
     * @throws DeviceRegistration.InvalidFact naming the first value that is not acceptable
     */
    static Beat check(Beat b) {
        if (b == null || b.agentVersion() == null || !VERSION.matcher(b.agentVersion()).matches()) {
            throw new DeviceRegistration.InvalidFact("agentVersion");
        }
        String osVersion = b.osVersion() == null || b.osVersion().isBlank() ? null : b.osVersion().strip();
        if (osVersion != null && (osVersion.length() > 100 || osVersion.chars().anyMatch(Character::isISOControl))) {
            throw new DeviceRegistration.InvalidFact("osVersion");
        }
        String account = b.sessionAccount() == null || b.sessionAccount().isBlank() ? null : b.sessionAccount().strip();
        if (account != null && (account.length() > MAX_ACCOUNT || account.chars().anyMatch(Character::isISOControl))) {
            throw new DeviceRegistration.InvalidFact("sessionAccount");
        }
        if (account != null && b.sessionAccountAdmin() == null) {
            throw new DeviceRegistration.InvalidFact("sessionAccountAdmin");
        }
        String checksum = b.policyChecksum() == null || b.policyChecksum().isEmpty() ? null : b.policyChecksum();
        if (checksum != null && !CHECKSUM.matcher(checksum).matches()) {
            throw new DeviceRegistration.InvalidFact("policyChecksum");
        }
        List<Event> events = b.events() == null ? List.of() : b.events();
        if (events.size() > MAX_EVENTS) {
            throw new DeviceRegistration.InvalidFact("events");
        }
        for (int i = 0; i < events.size(); i++) {
            Event e = events.get(i);
            boolean valid = e != null && e.type() != null && EVENT_TYPES.contains(e.type());
            if (valid && "browsers_stopped".equals(e.type())) {
                valid = e.processes() != null && !e.processes().isEmpty() && e.processes().size() <= MAX_PROCESSES
                        && e.processes().stream().allMatch(p -> p != null && PROCESS.matcher(p).matches());
            }
            if (valid && "rules_refused".equals(e.type())) {
                valid = e.reason() != null && REFUSALS.containsKey(e.reason());
            }
            if (!valid) {
                throw new DeviceRegistration.InvalidFact("events[" + (i + 1) + "]");
            }
        }
        if (b.counter() != null && b.counter() <= 0) {
            throw new DeviceRegistration.InvalidFact("counter");
        }
        String startId = b.startId() == null || b.startId().isEmpty() ? null : b.startId();
        if (startId != null && !START_ID.matcher(startId).matches()) {
            throw new DeviceRegistration.InvalidFact("startId");
        }
        if ((startId == null) != (b.counter() == null)) {
            throw new DeviceRegistration.InvalidFact(startId == null ? "startId" : "counter");
        }
        return new Beat(b.agentVersion(), osVersion, account, account == null ? null : b.sessionAccountAdmin(),
                checksum, List.copyOf(events), b.counter(), startId);
    }

    /** The history line of an agent event, written by the server from checked values only. */
    static String summary(Event e) {
        return switch (e.type()) {
            case "browsers_stopped" -> "Other browsers stopped while website rules are active: "
                    + String.join(", ", new java.util.TreeSet<>(e.processes())) + ".";
            case "rules_refused" -> "The computer refused new website rules: " + REFUSALS.get(e.reason()) + ".";
            default -> "The computer could not write the browser policies; it will try again.";
        };
    }

    private static String shortName(String name) {
        return name.length() > 200 ? name.substring(0, 200) : name;
    }
}
