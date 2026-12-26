package uz.classguard.device.internal;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.device.api.DeviceRegistration;
import uz.classguard.organization.api.Licensing;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.StorageSession;

/**
 * {@link DeviceRegistration}: the only code of the server that inserts devices and credentials (FR-DEV-002,
 * D-110 option A). A new device is {@code pending}, {@code corporate} (FR-DEV-006: only organization-owned devices),
 * not a suspected copy, with revision 1; its credential is the device key's fingerprint (the key itself never leaves
 * the device, AC-05.2) and ends 90 days after its start. The record {@code device.enrolled} names the device as actor
 * and the token by its identity; it never contains the token, its hash or the key. The device's creation and the
 * credential's start are the database time of the transaction, as the insert policies of 0020 check it.
 */
class DeviceEnrollment implements DeviceRegistration {

    static final Set<String> SYSTEMS = Set.of("linux", "windows", "macos");
    private static final Pattern FINGERPRINT = Pattern.compile("[0-9a-f]{64}");
    private static final Pattern PROTECTION = Pattern.compile("[a-z][a-z0-9_]{0,39}");
    private static final Pattern VERSION = Pattern.compile("[0-9A-Za-z][0-9A-Za-z.+_~-]{0,39}");
    /** A larger difference between the server and the database clock is logged (the database time is stored). */
    static final Duration CLOCK_SKEW_WARNING = Duration.ofMinutes(1);
    private static final Logger LOG = LoggerFactory.getLogger(DeviceEnrollment.class);

    private final AuditLog audit;
    private final Licensing licensing;

    /** Without a subscription check (tests of enrollment that are not about licensing). */
    DeviceEnrollment(AuditLog audit) {
        this(audit, null);
    }

    /** @param licensing the subscription check of map section 17 (D-220), or {@code null} for none */
    DeviceEnrollment(AuditLog audit, Licensing licensing) {
        this.audit = audit;
        this.licensing = licensing;
    }

    @Override
    public NewDevice check(NewDevice f) {
        String name = f.name() == null ? null : f.name().strip();
        if (name == null || name.isEmpty() || name.length() > 255 || name.chars().anyMatch(Character::isISOControl)) {
            throw new InvalidFact("name");
        }
        if (f.os() == null || !SYSTEMS.contains(f.os())) {
            throw new InvalidFact("os");
        }
        String osVersion = f.osVersion() == null || f.osVersion().isBlank() ? null : f.osVersion().strip();
        if (osVersion != null && (osVersion.length() > 100 || osVersion.chars().anyMatch(Character::isISOControl))) {
            throw new InvalidFact("osVersion");
        }
        if (f.agentVersion() == null || !VERSION.matcher(f.agentVersion()).matches()) {
            throw new InvalidFact("agentVersion");
        }
        if (f.keyProtection() != null && !PROTECTION.matcher(f.keyProtection()).matches()) {
            throw new InvalidFact("keyProtection");
        }
        if (f.fingerprint() == null || !FINGERPRINT.matcher(f.fingerprint()).matches()) {
            throw new InvalidFact("publicKey");
        }
        return new NewDevice(name, f.os(), osVersion, f.agentVersion(), f.fingerprint(), f.keyProtection());
    }

    @Override
    public Registered registerPending(StorageSession s, NewDevice facts, Instant now, Enrollment enrolledWith,
            String requestId, String address) {
        NewDevice f = check(facts);
        OrganizationId organization = s.organization()
                .orElseThrow(() -> new IllegalStateException("device registration: not in an organization context"));
        // The stored times come from the database clock, the one the insert policies of 0020 check (a start within
        // 5 minutes of now()): a server clock that differs from the database clock can never refuse an enrollment.
        Instant started = s.queryOne("SELECT now() AS now").map(r -> r.getInstant("now"))
                .orElseThrow(() -> new IllegalStateException("device registration: no database time"));
        if (licensing != null) {
            Optional<String> refusal = licensing.refuseEnrollment(s, started);
            if (refusal.isPresent()) {
                throw new NotLicensed(refusal.get());
            }
        }
        Duration skew = Duration.between(now, started).abs();
        if (skew.compareTo(CLOCK_SKEW_WARNING) > 0) {
            LOG.warn("device registration: the server clock differs from the database clock by {} s;"
                    + " the database time is stored", skew.toSeconds());
        }
        UUID device = UUID.randomUUID();
        s.update("INSERT INTO app.device (organization_id, id, name, os, os_version, agent_version, state, ownership,"
                + " created_at, suspected_copy, revision) VALUES (?, ?, ?, ?, ?, ?, 'pending', 'corporate', ?, false, 1)",
                organization, device, f.name(), f.os(), f.osVersion(), f.agentVersion(), started);
        s.update("INSERT INTO app.device_credential (organization_id, id, device_id, fingerprint, key_protection,"
                + " started_at) VALUES (?, ?, ?, ?, ?, ?)",
                organization, UUID.randomUUID(), device, f.fingerprint(), f.keyProtection(), started);
        s.update("INSERT INTO app.device_event (organization_id, id, device_id, occurred_at, type, summary)"
                + " VALUES (?, ?, ?, ?, 'enrolled', ?)",
                organization, UUID.randomUUID(), device, started,
                enrolledWith.room() == null ? "Enrolled with an enrollment token; waiting for the first contact."
                        : "Enrolled with a room code; waiting for the first contact.");
        TreeMap<String, String> details = new TreeMap<>();
        if (enrolledWith.token() != null) {
            details.put("token_id", enrolledWith.token().toString());
        } else {
            details.put("room_code_id", enrolledWith.roomCode().toString());
            details.put("room_id", enrolledWith.room().toString());
        }
        details.put("os", f.os());
        details.put("state", "pending");
        details.put("ownership", "corporate");
        details.put("key_protection", f.keyProtection() == null ? "not_reported" : f.keyProtection());
        audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.DEVICE, device, shortName(f.name()),
                address, "device.enrolled", AuditResult.SUCCESS, "device", device, shortName(f.name()), details));
        if (enrolledWith.room() != null) {
            placeInRoom(s, organization, device, f.name(), enrolledWith.room(), started, requestId, address);
        }
        return new Registered(device, f.fingerprint(), started.plus(CREDENTIAL_LIFETIME));
    }

    /** D-176: the new device lands in the room of its code; the caller holds the room's lock. */
    private void placeInRoom(StorageSession s, OrganizationId organization, UUID device, String deviceName, UUID room,
            Instant started, String requestId, String address) {
        String roomName = s.queryOne("SELECT name FROM app.room WHERE id = ?", room).map(r -> r.getString("name"))
                .orElseThrow(() -> new IllegalStateException("device registration: the room of the code is gone"));
        s.update("INSERT INTO app.room_device (organization_id, device_id, room_id, added_at) VALUES (?, ?, ?, ?)",
                organization, device, room, started);
        s.update("UPDATE app.room SET revision = revision + 1 WHERE id = ?", room);
        TreeMap<String, String> details = new TreeMap<>();
        details.put("added", "1");
        details.put("added_by_enrollment", "true");
        details.put("device_id", device.toString());
        audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.DEVICE, device, shortName(deviceName),
                address, "room.changed", AuditResult.SUCCESS, "room", room, roomName, details));
    }

    @Override
    public Optional<Present> present(StorageSession s, UUID deviceId, String fingerprint, Instant now) {
        Optional<Row> device = s.queryOne("SELECT state FROM app.device WHERE id = ?", deviceId);
        if (device.isEmpty()) {
            return Optional.empty();
        }
        Optional<Row> credential = s.queryOne("SELECT started_at FROM app.device_credential WHERE device_id = ?"
                + " AND fingerprint = ? AND ended_at IS NULL AND started_at > ?", deviceId, fingerprint,
                now.minus(CREDENTIAL_LIFETIME));
        return Optional.of(new Present(deviceId, device.get().getString("state"), credential.isPresent(),
                credential.map(c -> c.getInstant("started_at").plus(CREDENTIAL_LIFETIME)).orElse(null)));
    }

    private static String shortName(String name) {
        return name.length() > 200 ? name.substring(0, 200) : name;
    }
}
