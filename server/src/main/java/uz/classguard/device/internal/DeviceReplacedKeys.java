package uz.classguard.device.internal;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;

/**
 * FR-DEV-003 main flow 3 and acceptance criterion 4 (device map 5.19, AT-106): an agent presents a device key whose
 * credential a renewal replaced ({@code end_reason = 'renewed'}, ended when its successor was first used). The request
 * is always refused with 401; before that:
 * <ul>
 * <li>the device is pending or active and the successor was first used less than {@link #WINDOW} ago: the device is
 * marked as a suspected copy, once, with a history entry and the record {@code device.suspected_copy}
 * ({@code reason = replaced_key}). A copy renewed first and the real computer still has the earlier key, or the
 * other way round; ClassGuard cannot tell which one is real;</li>
 * <li>an older key, or a key of a revoked or retired device: only refused and recorded as a history entry
 * {@code replaced_key_refused}, at most once per device and hour (an agent retries a refused key at most once per
 * hour, FR-AGENT-004, but a copy may not follow that).</li>
 * </ul>
 * A restored server, which still holds the earlier key as not ended, never reaches this class: the key is accepted
 * there by the normal lookup.
 */
public class DeviceReplacedKeys {

    /** FR-DEV-003 main flow 3: a replaced key marks the device within 90 days after its successor was first used. */
    public static final Duration WINDOW = Duration.ofDays(90);
    private static final Set<String> LIVE = Set.of("pending", "active");

    private final Storage storage;
    private final AuditLog audit;
    private final AuditStorageState storageState;

    public DeviceReplacedKeys(Storage storage, AuditLog audit, AuditStorageState storageState) {
        this.storage = storage;
        this.audit = audit;
        this.storageState = storageState;
    }

    /** What happened to a refused key. */
    public enum Result {
        /** No renewed credential has this fingerprint. */
        UNKNOWN,
        /** The device is now marked as a suspected copy. */
        MARKED,
        /** The device was already marked. */
        ALREADY_MARKED,
        /** Only refused and recorded: an older key, or a device that is not pending or active. */
        RECORDED
    }

    /**
     * Looks the fingerprint up among renewed credentials and acts as described in the class comment. The caller
     * answers 401 in every case.
     */
    public Result refused(String fingerprint, String address, String requestId) {
        Optional<Row> found = storage.inPlatform(Access.READ_ONLY, s -> s.queryOne(
                "SELECT organization_id, device_id FROM lookup.replaced_device_credential(?)", fingerprint));
        if (found.isEmpty()) {
            return Result.UNKNOWN;
        }
        OrganizationId organization = new OrganizationId(found.get().getUuid("organization_id"));
        UUID device = found.get().getUuid("device_id");
        return storage.inOrganization(organization, Access.READ_WRITE,
                s -> decide(s, organization, device, fingerprint, address, requestId));
    }

    private Result decide(StorageSession s, OrganizationId organization, UUID device, String fingerprint,
            String address, String requestId) {
        Optional<Row> locked = s.queryOne("SELECT name, state, suspected_copy FROM app.device WHERE id = ? FOR UPDATE",
                device);
        Optional<Row> credential = s.queryOne("SELECT ended_at FROM app.device_credential WHERE device_id = ?"
                + " AND fingerprint = ? AND end_reason = 'renewed' ORDER BY ended_at DESC LIMIT 1", device, fingerprint);
        if (locked.isEmpty() || credential.isEmpty()) {
            return Result.UNKNOWN;
        }
        Instant now = s.queryOne("SELECT now() AS now").map(r -> r.getInstant("now"))
                .orElseThrow(() -> new IllegalStateException("replaced key: no database time"));
        Instant replacedAt = credential.get().getInstant("ended_at");
        boolean live = LIVE.contains(locked.get().getString("state"));
        boolean recent = replacedAt.isAfter(now.minus(WINDOW));
        if (live && recent) {
            if (Boolean.TRUE.equals(locked.get().getBoolean("suspected_copy"))) {
                return Result.ALREADY_MARKED;
            }
            mark(s, organization, device, locked.get().getString("name"), now, replacedAt, address, requestId);
            return Result.MARKED;
        }
        boolean recorded = s.queryOne("SELECT 1 AS x FROM app.device_event WHERE device_id = ?"
                + " AND type = 'replaced_key_refused' AND occurred_at > ? LIMIT 1", device,
                now.minus(Duration.ofHours(1))).isPresent();
        if (!recorded) {
            s.update("INSERT INTO app.device_event (organization_id, id, device_id, occurred_at, type, summary)"
                    + " VALUES (?, ?, ?, ?, 'replaced_key_refused', ?)", organization, UUID.randomUUID(), device, now,
                    live
                            ? "An earlier device key, replaced more than 90 days ago, was refused. The device is"
                                    + " not marked."
                            : "An earlier device key of this " + locked.get().getString("state")
                                    + " device was refused.");
        }
        return Result.RECORDED;
    }

    private void mark(StorageSession s, OrganizationId organization, UUID device, String deviceName, Instant now,
            Instant replacedAt, String address, String requestId) {
        // An ordinary change with an audit record (FR-AUD-004/6): 503 while storage is short; the next try marks it.
        storageState.refuseOrdinaryChange();
        s.update("UPDATE app.device SET suspected_copy = true, revision = revision + 1 WHERE id = ?", device);
        s.update("INSERT INTO app.device_event (organization_id, id, device_id, occurred_at, type, summary)"
                + " VALUES (?, ?, ?, ?, 'suspected_copy', ?)", organization, UUID.randomUUID(), device, now,
                "Suspected copy: a device key that a renewal replaced was used again. Two computers may use this"
                + " device's credential, or a snapshot of the system was restored. ClassGuard cannot tell which"
                + " computer is the real one; it sends no new rules and no tasks. Revoke the device and enroll the"
                + " real computer again.");
        String name = deviceName.length() > 200 ? deviceName.substring(0, 200) : deviceName;
        TreeMap<String, String> details = new TreeMap<>();
        details.put("reason", "replaced_key");
        details.put("replaced_at", replacedAt.toString());
        audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.DEVICE, device, name, address,
                "device.suspected_copy", AuditResult.SUCCESS, "device", device, name, details));
    }
}
