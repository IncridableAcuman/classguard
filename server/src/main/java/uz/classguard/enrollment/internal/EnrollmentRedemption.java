package uz.classguard.enrollment.internal;

import java.security.PublicKey;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.regex.Pattern;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.audit.api.CountedKind;
import uz.classguard.audit.api.FailureFamily;
import uz.classguard.device.api.DeviceRegistration;
import uz.classguard.device.api.RoomReach;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.DeviceKeys;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.SlidingWindowLimit;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageException;
import uz.classguard.platform.api.StorageSession;

/**
 * Redemption of an enrollment token by an agent ({@code POST /agent/v1/enroll}, FR-DEV-002; D-110 option A, D-156,
 * D-158, D-159, D-160, PA-11). Order of the steps:
 * <ol>
 * <li><b>Limit</b> (D-159): at most 10 failed attempts per direct network address (IPv6 as /64) in 15 minutes, checked
 * and counted in one step; above it 429 with a waiting time, before anything else. A new enrollment and a request with
 * an invalid fact give their count back; refusals and repeats keep it, so a holder of a token and key cannot fill the
 * audit log either.</li>
 * <li><b>Storage state</b> (FR-AUD-004/6): enrollment is an ordinary change and gets 503.</li>
 * <li><b>Facts</b>: the public key (P-256, DER SubjectPublicKeyInfo) and the basic facts; 422 with the field.</li>
 * <li><b>Token</b>: early lookup by the SHA-256 hash of the value (organization and identity only). Unknown: refused,
 * recorded in the platform log.</li>
 * <li><b>Proof of the key</b> (PA-11, AC-05.2): the key in the request must be the key of the TLS connection, which
 * the device proved in the handshake (D-156 condition 7). Otherwise refused.</li>
 * <li><b>Decision</b> in the token's organization under a row lock on the token (parallel use is serialized):
 * cancelled, expired, suspended organization: refused; a key already used by any device fails on the unique
 * fingerprint (23505) and is refused after the rollback. Open: the pending device
 * and its credential are created, the token becomes used, and {@code device.enrolled} and
 * {@code enrollment.token_used} are stored in the same transaction, before the answer (FR-AUD-004/4). Used: the same
 * key within 24 hours of the use, while the device is neither revoked nor retired and the credential has not ended,
 * gets the same device again (FR-DEV-002/4; no audit record, D-160 proposal); anything else is refused (FR-DEV-002/5,
 * PA-11).</li>
 * </ol>
 * Every refusal gets the same answer and is recorded as {@code enrollment.refused} with its reason (D-160): in the
 * token's organization while the token row exists, otherwise in the platform log; single records up to the
 * FR-AUD-004/1 limits, then counted into the 15-minute summary. No record, answer or log line contains the token, its
 * hash or the key.
 */
public class EnrollmentRedemption {

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(EnrollmentRedemption.class);

    public static final int FAILURES = 10;
    public static final Duration FAILURE_WINDOW = Duration.ofMinutes(15);
    /** FR-DEV-002/4: a repeat with the same token and key is answered with the same device within 24 hours. */
    public static final Duration REPEAT_WINDOW = Duration.ofHours(24);
    /** FR-AUD-004/1: single failure records per log, hour and day. */
    static final int RECORDS_PER_HOUR = 200;
    static final int RECORDS_PER_DAY = 2_000;
    private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9_-]{43}");
    private static final Set<String> LIVE = Set.of("pending", "active");

    /**
     * What the agent sends: a single-use {@code token} or a {@code roomCode} (D-176), never both. {@link #toString()}
     * never shows the token, the code or the key.
     */
    public record Request(String token, String roomCode, String publicKey, String name, String os, String osVersion,
            String agentVersion, String keyProtection) {

        public Request(String token, String publicKey, String name, String os, String osVersion, String agentVersion,
                String keyProtection) {
            this(token, null, publicKey, name, os, osVersion, agentVersion, keyProtection);
        }

        @Override
        public String toString() {
            return "Request[token=(hidden), roomCode=(hidden), publicKey=(hidden), os=" + os + ", agentVersion="
                    + agentVersion + "]";
        }
    }

    /** What a refusal or use names in the record: a token or a room code. */
    private record Subject(String kind, UUID id) {
        static final String TOKEN = "enrollment_token";
        static final String CODE = "room_enrollment_code";

        String table() {
            return TOKEN.equals(kind) ? "app.enrollment_token" : "app.room_enrollment_code";
        }

        String shownName(String label) {
            return label != null ? label : TOKEN.equals(kind) ? "Enrollment token" : "Room enrollment code";
        }
    }

    public sealed interface Outcome {
        /** The device of this token and key; {@code repeated} when it existed before (FR-DEV-002/4). */
        record Enrolled(UUID deviceId, String fingerprint, Instant expiresAt, boolean repeated) implements Outcome {
        }

        /** The one neutral refusal (401 {@code credential_refused}); the reason is only in the record. */
        record Refused() implements Outcome {
        }

        /** 429 {@code limit_reached} with the waiting time (D-159). */
        record Limited(Duration waitingTime) implements Outcome {
        }

        /** 503 {@code overloaded}: the limit table is full (plan §6); nothing was looked up or recorded. */
        record Overloaded(Duration waitingTime) implements Outcome {
        }

        /** 422 {@code invalid_value} with the field. */
        record Invalid(String field) implements Outcome {
        }

        /**
         * 403 with the reason ({@code subscription_expired} or {@code device_limit_reached}, D-220): the token or code
         * was right but the subscription allows no new computer; the token or code stays usable.
         */
        record NotLicensed(String reason) implements Outcome {
        }
    }

    private final Storage storage;
    private final AuditLog audit;
    private final AuditStorageState storageState;
    private final DeviceRegistration devices;
    private final SlidingWindowLimit failures;
    private final Clock clock;
    private final LimitedAttempts limited;
    private final RoomReach rooms;

    /** Every address-limited attempt counted at once in the request (tests); without room codes. */
    public EnrollmentRedemption(Storage storage, AuditLog audit, AuditStorageState storageState,
            DeviceRegistration devices, SlidingWindowLimit failures, Clock clock) {
        this(storage, audit, storageState, devices, null, failures, clock, LimitedAttempts.atOnce(storage, audit));
    }

    /** Every address-limited attempt counted at once in the request (tests). */
    public EnrollmentRedemption(Storage storage, AuditLog audit, AuditStorageState storageState,
            DeviceRegistration devices, RoomReach rooms, SlidingWindowLimit failures, Clock clock) {
        this(storage, audit, storageState, devices, rooms, failures, clock, LimitedAttempts.atOnce(storage, audit));
    }

    /**
     * @param rooms the rooms of room codes (D-176); {@code null} refuses every room code as unknown
     * @param limited where address-limited attempts are counted (in memory, written once a second by the server)
     */
    EnrollmentRedemption(Storage storage, AuditLog audit, AuditStorageState storageState,
            DeviceRegistration devices, RoomReach rooms, SlidingWindowLimit failures, Clock clock,
            LimitedAttempts limited) {
        this.storage = storage;
        this.audit = audit;
        this.storageState = storageState;
        this.devices = devices;
        this.rooms = rooms;
        this.failures = failures;
        this.clock = clock;
        this.limited = limited;
    }

    /**
     * @param connectionCertificates the client certificates of the TLS connection (servlet attribute
     *     {@link DeviceKeys#CERTIFICATE_ATTRIBUTE}); present only on the agent TLS name
     * @param address the address of the direct connection, never a request header (D-159)
     */
    public Outcome redeem(Request request, Object connectionCertificates, String address, String requestId) {
        String network = SlidingWindowLimit.network(address);
        Optional<SlidingWindowLimit.Refusal> refusal = failures.admit(network);
        if (refusal.isPresent()) {
            if (refusal.get().full()) {
                return new Outcome.Overloaded(refusal.get().waitingTime());
            }
            limited.count();
            return new Outcome.Limited(refusal.get().waitingTime());
        }
        boolean counts = true;
        try {
            Outcome outcome = decide(request, connectionCertificates, address, requestId);
            // D-159 counts failures only: a repeat (PA-11) is a success and needs the token and the private key.
            counts = !(outcome instanceof Outcome.Invalid) && !(outcome instanceof Outcome.Enrolled)
                    && !(outcome instanceof Outcome.NotLicensed);
            return outcome;
        } catch (RuntimeException e) {
            counts = false; // 503 or 500: not a failure of the caller
            throw e;
        } finally {
            if (!counts) {
                failures.release(network);
            }
        }
    }

    private Outcome decide(Request request, Object connectionCertificates, String address, String requestId) {
        storageState.refuseOrdinaryChange();
        Optional<PublicKey> key = DeviceKeys.parse(request.publicKey());
        if (key.isEmpty()) {
            return new Outcome.Invalid("publicKey");
        }
        String fingerprint = DeviceKeys.fingerprint(key.get());
        DeviceRegistration.NewDevice facts;
        try {
            facts = devices.check(new DeviceRegistration.NewDevice(request.name(), request.os(), request.osVersion(),
                    request.agentVersion(), fingerprint, request.keyProtection()));
        } catch (DeviceRegistration.InvalidFact e) {
            return new Outcome.Invalid(e.field());
        }
        if (request.roomCode() != null) {
            if (request.token() != null) {
                return new Outcome.Invalid("roomCode");
            }
            return decideRoomCode(request, facts, fingerprint, connectionCertificates, address, requestId);
        }

        Optional<Row> found = request.token() == null || !TOKEN.matcher(request.token()).matches() ? Optional.empty()
                : storage.inPlatform(Access.READ_ONLY, s -> s.queryOne(
                        "SELECT organization_id, token_id FROM lookup.enrollment_token(?)",
                        TokenSecrets.hash(request.token())));
        if (found.isEmpty()) {
            storage.inPlatform(Access.READ_WRITE, s -> {
                refusal(s, null, null, "unknown", address, requestId);
                return null;
            });
            return new Outcome.Refused();
        }
        OrganizationId organization = new OrganizationId(found.get().getUuid("organization_id"));
        UUID token = found.get().getUuid("token_id");

        Optional<PublicKey> proven = DeviceKeys.fromConnection(connectionCertificates);
        if (proven.isEmpty() || !DeviceKeys.fingerprint(proven.get()).equals(fingerprint)) {
            return refuseInOrganization(organization, new Subject(Subject.TOKEN, token), "key_not_proven", address,
                    requestId);
        }

        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        try {
            return storage.inOrganization(organization, Access.READ_WRITE, s -> decideLocked(s, organization, token,
                    facts, now, address, requestId));
        } catch (DeviceRegistration.NotLicensed e) {
            refuseInOrganization(organization, new Subject(Subject.TOKEN, token), e.reason(), address, requestId);
            return new Outcome.NotLicensed(e.reason());
        } catch (StorageException.Conflict e) {
            if (!"23505".equals(e.sqlState())) {
                throw e;
            }
            // The same key became the credential of another device in parallel (unique fingerprint, AC-05.3).
            return refuseInOrganization(organization, new Subject(Subject.TOKEN, token), "key_in_use", address,
                    requestId);
        }
    }

    // ---------------------------------------------------------------- room codes (D-176)

    private Outcome decideRoomCode(Request request, DeviceRegistration.NewDevice facts, String fingerprint,
            Object connectionCertificates, String address, String requestId) {
        String normal = RoomCodeSecrets.normalize(request.roomCode());
        Optional<Row> found = normal == null || rooms == null ? Optional.empty()
                : storage.inPlatform(Access.READ_ONLY, s -> s.queryOne(
                        "SELECT organization_id, code_id FROM lookup.room_enrollment_code(?)",
                        RoomCodeSecrets.hash(normal)));
        if (found.isEmpty()) {
            storage.inPlatform(Access.READ_WRITE, s -> {
                refusal(s, null, null, "unknown", address, requestId);
                return null;
            });
            return new Outcome.Refused();
        }
        OrganizationId organization = new OrganizationId(found.get().getUuid("organization_id"));
        Subject code = new Subject(Subject.CODE, found.get().getUuid("code_id"));

        Optional<PublicKey> proven = DeviceKeys.fromConnection(connectionCertificates);
        if (proven.isEmpty() || !DeviceKeys.fingerprint(proven.get()).equals(fingerprint)) {
            return refuseInOrganization(organization, code, "key_not_proven", address, requestId);
        }
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        try {
            return storage.inOrganization(organization, Access.READ_WRITE, s -> decideCodeLocked(s, organization, code,
                    facts, now, address, requestId));
        } catch (DeviceRegistration.NotLicensed e) {
            refuseInOrganization(organization, code, e.reason(), address, requestId);
            return new Outcome.NotLicensed(e.reason());
        } catch (StorageException.Conflict e) {
            if (!"23505".equals(e.sqlState())) {
                throw e;
            }
            return refuseInOrganization(organization, code, "key_in_use", address, requestId);
        }
    }

    /**
     * Lock order as the room's own changes: the room first (against its deletion, which takes the codes with it), then
     * the code row (parallel uses of one code are serialized, so the count holds).
     */
    private Outcome decideCodeLocked(StorageSession s, OrganizationId organization, Subject code,
            DeviceRegistration.NewDevice facts, Instant now, String address, String requestId) {
        Optional<UUID> roomOfCode = s.queryOne("SELECT room_id FROM app.room_enrollment_code WHERE id = ?", code.id())
                .map(r -> r.getUuid("room_id"));
        if (roomOfCode.isEmpty() || rooms.lockExisting(s, java.util.List.of(roomOfCode.get())).isEmpty()) {
            refusal(s, null, null, "unknown", address, requestId);
            return new Outcome.Refused();
        }
        Optional<Row> locked = s.queryOne("SELECT room_id, state, label, expires_at, max_uses, use_count"
                + " FROM app.room_enrollment_code WHERE id = ? FOR UPDATE", code.id());
        if (locked.isEmpty()) {
            refusal(s, null, null, "unknown", address, requestId);
            return new Outcome.Refused();
        }
        Row c = locked.get();
        String label = c.getString("label");
        UUID room = c.getUuid("room_id");
        String organizationState = s.queryOne("SELECT state FROM app.organization WHERE id = ?", organization)
                .map(r -> r.getString("state")).orElse("unknown");
        if (!"active".equals(organizationState)) {
            return refused(s, code, label, "organization_suspended", address, requestId);
        }
        if ("cancelled".equals(c.getString("state"))) {
            return refused(s, code, label, "cancelled", address, requestId);
        }
        // FR-DEV-002/4 for codes: a device already enrolled with this code and this key gets the same device within 24
        // hours of its use, while it is live; any other earlier device of this key is refused as for tokens.
        Optional<Row> earlier = s.queryOne("SELECT u.device_id, u.used_at FROM app.room_enrollment_code_use u"
                + " JOIN app.device_credential k ON k.organization_id = u.organization_id AND k.device_id = u.device_id"
                + " WHERE u.code_id = ? AND k.fingerprint = ?", code.id(), facts.fingerprint());
        if (earlier.isPresent()) {
            return repeatOfCode(s, code, label, earlier.get(), facts.fingerprint(), now, address, requestId);
        }
        if (!c.getInstant("expires_at").isAfter(now)) {
            return refused(s, code, label, "expired", address, requestId);
        }
        if (c.getInteger("use_count") >= c.getInteger("max_uses")) {
            return refused(s, code, label, "used_up", address, requestId);
        }
        DeviceRegistration.Registered device = devices.registerPending(s, facts, now,
                DeviceRegistration.Enrollment.roomCode(code.id(), room), requestId, address);
        s.update("INSERT INTO app.room_enrollment_code_use (organization_id, device_id, code_id, used_at)"
                + " VALUES (?, ?, ?, ?)", organization, device.deviceId(), code.id(), now);
        int changed = s.update("UPDATE app.room_enrollment_code SET use_count = use_count + 1, last_used_at = ?"
                + " WHERE id = ? AND state = 'open' AND use_count < max_uses", now, code.id());
        if (changed != 1) {
            throw new IllegalStateException("enrollment: the locked room code changed");
        }
        TreeMap<String, String> details = new TreeMap<>();
        details.put("device_id", device.deviceId().toString());
        details.put("room_id", room.toString());
        details.put("use", Integer.toString(c.getInteger("use_count") + 1));
        details.put("max_uses", Integer.toString(c.getInteger("max_uses")));
        String actor = facts.name().length() > 200 ? facts.name().substring(0, 200) : facts.name();
        audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.DEVICE, device.deviceId(), actor, address,
                "enrollment.room_code_used", AuditResult.SUCCESS, code.kind(), code.id(), code.shownName(label),
                details));
        return new Outcome.Enrolled(device.deviceId(), device.fingerprint(), device.credentialExpiresAt(), false);
    }

    private Outcome repeatOfCode(StorageSession s, Subject code, String label, Row use, String fingerprint,
            Instant now, String address, String requestId) {
        UUID deviceId = use.getUuid("device_id");
        Optional<DeviceRegistration.Present> present = devices.present(s, deviceId, fingerprint, now);
        if (present.isEmpty() || !LIVE.contains(present.get().state())) {
            return refused(s, code, label, "revoked", address, requestId);
        }
        boolean inWindow = use.getInstant("used_at").plus(REPEAT_WINDOW).isAfter(now);
        if (!inWindow || !present.get().keyIsPresentCredential()) {
            return refused(s, code, label, "used", address, requestId);
        }
        LOG.info("enrollment repeated: device {}", deviceId);
        return new Outcome.Enrolled(deviceId, fingerprint, present.get().credentialExpiresAt(), true);
    }

    private Outcome decideLocked(StorageSession s, OrganizationId organization, UUID token,
            DeviceRegistration.NewDevice facts, Instant now, String address, String requestId) {
        Optional<Row> locked = s.queryOne("SELECT state, label, expires_at, used_at, device_id"
                + " FROM app.enrollment_token WHERE id = ? FOR UPDATE", token);
        if (locked.isEmpty()) {
            // Deleted by retention after the lookup: from now on unknown (D-160).
            refusal(s, null, null, "unknown", address, requestId);
            return new Outcome.Refused();
        }
        Row t = locked.get();
        String label = t.getString("label");
        String organizationState = s.queryOne("SELECT state FROM app.organization WHERE id = ?", organization)
                .map(r -> r.getString("state")).orElse("unknown");
        if (!"active".equals(organizationState)) {
            return refused(s, token, label, "organization_suspended", address, requestId);
        }
        switch (t.getString("state")) {
            case "cancelled" -> {
                return refused(s, token, label, "cancelled", address, requestId);
            }
            case "used" -> {
                return repeat(s, token, label, t, facts.fingerprint(), now, address, requestId);
            }
            default -> {
                if (!t.getInstant("expires_at").isAfter(now)) {
                    return refused(s, token, label, "expired", address, requestId);
                }
                // A key that is already any device's credential fails on the UNIQUE fingerprint (23505); the whole
                // transaction is rolled back and the refusal recorded in a new one (AC-05.3, plan §5: no lookup of
                // credentials across organizations).
                DeviceRegistration.Registered device = devices.registerPending(s, facts, now,
                        DeviceRegistration.Enrollment.token(token), requestId,
                        address);
                int changed = s.update("UPDATE app.enrollment_token SET state = 'used', used_at = ?, device_id = ?"
                        + " WHERE id = ? AND state = 'open'", now, device.deviceId(), token);
                if (changed != 1) {
                    throw new IllegalStateException("enrollment: the locked token changed");
                }
                record(s, "enrollment.token_used", AuditResult.SUCCESS, device.deviceId(), facts.name(), token,
                        label, address, requestId);
                return new Outcome.Enrolled(device.deviceId(), device.fingerprint(), device.credentialExpiresAt(),
                        false);
            }
        }
    }

    /** A used token: the same device for the same key within 24 hours while it is live (FR-DEV-002/4, PA-11). */
    private Outcome repeat(StorageSession s, UUID token, String label, Row t, String fingerprint, Instant now,
            String address, String requestId) {
        UUID deviceId = t.getUuid("device_id");
        Optional<DeviceRegistration.Present> present = devices.present(s, deviceId, fingerprint, now);
        if (present.isEmpty()) {
            return refused(s, token, label, "used", address, requestId);
        }
        DeviceRegistration.Present p = present.get();
        if (!LIVE.contains(p.state())) {
            return refused(s, token, label, "revoked", address, requestId);
        }
        boolean inWindow = t.getInstant("used_at").plus(REPEAT_WINDOW).isAfter(now);
        if (!inWindow || !p.keyIsPresentCredential()) {
            return refused(s, token, label, "used", address, requestId);
        }
        // D-160 proposal (plan §7 item 4): a repeat is no new fact and gets no audit record; it is counted in the
        // operational log only (no token, key or address).
        LOG.info("enrollment repeated: device {}", deviceId);
        return new Outcome.Enrolled(deviceId, fingerprint, p.credentialExpiresAt(), true);
    }

    private Outcome refuseInOrganization(OrganizationId organization, Subject subject, String reason,
            String address, String requestId) {
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            String label = s.queryOne("SELECT label FROM " + subject.table() + " WHERE id = ?", subject.id())
                    .map(r -> r.getString("label")).orElse(null);
            return refused(s, subject, label, reason, address, requestId);
        });
    }

    private Outcome refused(StorageSession s, UUID token, String label, String reason, String address,
            String requestId) {
        return refused(s, new Subject(Subject.TOKEN, token), label, reason, address, requestId);
    }

    private Outcome refused(StorageSession s, Subject subject, String label, String reason, String address,
            String requestId) {
        refusal(s, subject, label, reason, address, requestId);
        return new Outcome.Refused();
    }

    /** D-160: single record up to the FR-AUD-004/1 limits of this log, else counted into the 15-minute summary. */
    private void refusal(StorageSession s, Subject subject, String label, String reason, String address,
            String requestId) {
        TreeMap<String, String> details = new TreeMap<>();
        details.put("reason", reason);
        AuditRecord record = new AuditRecord(requestId, ActorKind.DEVICE, null, null, address, "enrollment.refused",
                AuditResult.REFUSED, subject == null ? null : subject.kind(), subject == null ? null : subject.id(),
                subject == null ? null : subject.shownName(label), details);
        if (audit.recordFailureWithinLimit(s, record, FailureFamily.ENROLLMENT, RECORDS_PER_HOUR, RECORDS_PER_DAY)
                .isEmpty()) {
            audit.count(s, CountedKind.ENROLLMENT_REFUSED, null);
        }
    }

    private void record(StorageSession s, String action, AuditResult result, UUID device, String deviceName,
            UUID token, String label, String address, String requestId) {
        TreeMap<String, String> details = new TreeMap<>();
        details.put("device_id", device.toString());
        String actor = deviceName.length() > 200 ? deviceName.substring(0, 200) : deviceName;
        audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.DEVICE, device, actor, address, action,
                result, "enrollment_token", token, label == null ? "Enrollment token" : label, details));
    }
}
