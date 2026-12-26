package uz.classguard.device.internal;

import java.security.PublicKey;
import java.time.Duration;
import java.time.Instant;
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
 * <b>Not built:</b> the counter and start identifier of FR-DEV-003 (copy detection) are accepted but not compared;
 * tasks (FR-AGENT-006) and the policy checksum (FR-POL-005) come with C-4 and C-5b, so the answer has no task and
 * {@code policyChanged} is false. A heartbeat writes no audit record except the activation.
 */
public class DeviceHeartbeat {

    /** D-157: heartbeat every 30 s ±10 %. Returned to the agent, which adds its own variation. */
    public static final Duration INTERVAL = Duration.ofSeconds(30);
    static final int MAX_ACCOUNT = 256;
    private static final Pattern VERSION = Pattern.compile("[0-9A-Za-z][0-9A-Za-z.+_~-]{0,39}");
    private static final Set<String> LIVE = Set.of("pending", "active");

    /** What the agent reports; the device itself comes only from the TLS key. */
    public record Beat(String agentVersion, String osVersion, String sessionAccount, Boolean sessionAccountAdmin) {
    }

    public sealed interface Outcome {
        /** 200: the server's time, the interval and whether the device just became active. */
        record Accepted(UUID deviceId, Instant serverTime, Duration interval, boolean activated) implements Outcome {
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

    public DeviceHeartbeat(Storage storage, AuditLog audit, AuditStorageState storageState) {
        this.storage = storage;
        this.audit = audit;
        this.storageState = storageState;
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
        Optional<Row> locked = s.queryOne("SELECT name, state FROM app.device WHERE id = ? FOR UPDATE", device);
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
            s.update("UPDATE app.device_credential SET first_used_at = ? WHERE id = ?", now,
                    credential.get().getUuid("id"));
        }
        return new Outcome.Accepted(device, now, INTERVAL, activate);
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
        return new Beat(b.agentVersion(), osVersion, account, account == null ? null : b.sessionAccountAdmin());
    }

    private static String shortName(String name) {
        return name.length() > 200 ? name.substring(0, 200) : name;
    }
}
