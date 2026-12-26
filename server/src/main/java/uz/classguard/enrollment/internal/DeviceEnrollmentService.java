package uz.classguard.enrollment.internal;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Base64;
import java.util.Locale;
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
import uz.classguard.device.api.DeviceRegistration;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.AgentKey;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageException;
import uz.classguard.platform.api.StorageSession;

/**
 * Enrollment of a device with a token (FR-DEV-002, SRS §6.5 {@code POST /agent/v1/enroll}; D-110 A, D-156, D-158 A,
 * D-159, D-160).
 * <ol>
 * <li>The facts are checked (422 with the field) before anything about the token is looked at.</li>
 * <li>The failure limit of the address (D-159) reserves a place, or the request gets 429 with a waiting time.</li>
 * <li>The token is found by the SHA-256 hash of its value (early lookup); its organization comes only from that row,
 * never from the request (FR-AGENT-003). Then everything happens in that organization, under a lock of the token row,
 * so parallel use of one token is serialized.</li>
 * <li>The public key in the body must be the key of the TLS connection (proof of possession, D-156 condition 7).</li>
 * <li>An open token before its end, with a key that is no credential yet (AC-05.3): one transaction creates the device
 * (pending) with its credential, marks the token used, and stores {@code enrollment.token_used} and
 * {@code device.enrolled} before the answer (FR-AUD-004/4).</li>
 * <li>A used token with the same key within 24 hours of its use, while its device is pending or active, gives the same
 * device again (FR-DEV-002/4; the revoked-device rule proposed for PA-11) and records {@code enrollment.repeated}.</li>
 * <li>Every other case gets the same neutral refusal (FR-DEV-002/3, /5) and is recorded as {@code enrollment.refused}
 * with its reason: in the token's organization while the token row exists, otherwise in the platform log (D-160);
 * single records up to the FR-AUD-004/1 limits, then counted into the 15-minute summary. A record never contains the
 * token, its hash or the key.</li>
 * </ol>
 * In the storage state every enrollment gets 503 and changes nothing.
 */
public class DeviceEnrollmentService {

    /** FR-DEV-002/4: the window in which the same token and key give the same device again. */
    public static final Duration REPEAT_WINDOW = Duration.ofHours(24);
    /** FR-AUD-004/1: single failure records per log, apart from sign-in failures (D-160). */
    static final int RECORDS_PER_HOUR = 200;
    static final int RECORDS_PER_DAY = 2000;
    private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9_-]{" + 43 + "}");
    private static final Set<String> USABLE_DEVICE = Set.of("pending", "active");

    /** Why an enrollment was refused; only in the audit record, never in the answer. */
    enum Reason {
        UNKNOWN, EXPIRED, CANCELLED, USED, KEY_MISMATCH, KEY_IN_USE, DEVICE_ENDED;

        String code() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** What the agent sent. {@link #toString()} never shows the token. */
    public record Request(String token, String publicKey, DeviceRegistration.Facts facts) {
        @Override
        public String toString() {
            return "Request[token=(hidden), facts=" + facts + "]";
        }
    }

    public sealed interface Result {
        /** The device, the fingerprint of its accepted key and the end of the credential. */
        record Enrolled(UUID deviceId, String fingerprint, Instant expiresAt, boolean repeated) implements Result {
        }

        /** The neutral 401 {@code credential_refused}. */
        record Refused() implements Result {
        }

        /** 429 {@code limit_reached} with the seconds to wait (D-159). */
        record Limited(long retryAfterSeconds) implements Result {
        }
    }

    private final Storage storage;
    private final AuditLog audit;
    private final AuditStorageState storageState;
    private final DeviceRegistration devices;
    private final FailureLimit limit;
    private final Clock clock;

    public DeviceEnrollmentService(Storage storage, AuditLog audit, AuditStorageState storageState,
            DeviceRegistration devices, Clock clock) {
        this.storage = storage;
        this.audit = audit;
        this.storageState = storageState;
        this.devices = devices;
        this.limit = new FailureLimit(clock);
        this.clock = clock;
    }

    public Result enroll(AgentKey connectionKey, Request request, String requestId, String address) {
        if (connectionKey == null) {
            throw new IllegalStateException("enrollment: no device key in the connection");
        }
        DeviceRegistration.checkFacts(request.facts()).ifPresent(field -> {
            throw new EnrollmentInvalid(field);
        });
        byte[] bodyKey = publicKey(request.publicKey());
        FailureLimit.Decision decision = limit.acquire(address);
        if (!decision.allowed()) {
            return new Result.Limited(decision.retryAfterSeconds());
        }
        boolean refused = false;
        try {
            storageState.refuseOrdinaryChange();
            Result result = attempt(connectionKey, bodyKey, request, requestId, address);
            refused = result instanceof Result.Refused;
            return result;
        } finally {
            decision.ticket().finish(refused);
        }
    }

    private Result attempt(AgentKey key, byte[] bodyKey, Request request, String requestId, String address) {
        if (request.token() == null || !TOKEN.matcher(request.token()).matches()) {
            return refuseUnknown(requestId, address);
        }
        String hash = TokenSecrets.hash(request.token());
        Optional<Row> found = storage.inPlatform(Access.READ_ONLY, s -> s.queryOne(
                "SELECT organization_id, token_id FROM lookup.enrollment_token(?)", hash));
        if (found.isEmpty()) {
            return refuseUnknown(requestId, address);
        }
        OrganizationId organization = new OrganizationId(found.get().getUuid("organization_id"));
        UUID token = found.get().getUuid("token_id");
        boolean keyMatches = Arrays.equals(bodyKey, key.publicKey());
        Instant now = now();
        try {
            Optional<Result> result = storage.inOrganization(organization, Access.READ_WRITE,
                    s -> redeem(s, token, key, keyMatches, request.facts(), now, requestId, address));
            return result.orElseGet(() -> refuseUnknown(requestId, address));
        } catch (StorageException.Conflict e) {
            // The fingerprint is unique on the platform (AC-05.3): another enrollment took this key at the same time.
            return storage.inOrganization(organization, Access.READ_WRITE,
                    s -> refuse(s, Reason.KEY_IN_USE, token, null, requestId, address));
        }
    }

    /** Empty when the token row disappeared between lookup and lock (retention): then it is unknown. */
    private Optional<Result> redeem(StorageSession s, UUID token, AgentKey key, boolean keyMatches,
            DeviceRegistration.Facts facts, Instant now, String requestId, String address) {
        Optional<Row> locked = s.queryOne("SELECT state, label, expires_at, used_at, device_id"
                + " FROM app.enrollment_token WHERE id = ? FOR UPDATE", token);
        if (locked.isEmpty()) {
            return Optional.empty();
        }
        Row t = locked.get();
        String label = t.getString("label");
        if (!keyMatches) {
            return Optional.of(refuse(s, Reason.KEY_MISMATCH, token, label, requestId, address));
        }
        switch (t.getString("state")) {
            case "cancelled" -> {
                return Optional.of(refuse(s, Reason.CANCELLED, token, label, requestId, address));
            }
            case "used" -> {
                return Optional.of(repeat(s, t, token, label, key, now, requestId, address));
            }
            default -> {
                if (!t.getInstant("expires_at").isAfter(now)) {
                    return Optional.of(refuse(s, Reason.EXPIRED, token, label, requestId, address));
                }
                if (s.queryOne("SELECT device_id FROM lookup.device_credential(?)", key.fingerprint()).isPresent()) {
                    return Optional.of(refuse(s, Reason.KEY_IN_USE, token, label, requestId, address));
                }
                DeviceRegistration.Enrolled device = devices.register(s, facts, key.fingerprint(), now);
                int changed = s.update("UPDATE app.enrollment_token SET state = 'used', used_at = ?, device_id = ?"
                        + " WHERE id = ? AND state = 'open'", now, device.deviceId(), token);
                if (changed != 1) {
                    throw new IllegalStateException("enrollment: the locked token changed");
                }
                TreeMap<String, String> used = new TreeMap<>();
                used.put("device_id", device.deviceId().toString());
                record(s, requestId, address, device, "enrollment.token_used", "enrollment_token", token,
                        label == null ? "Enrollment token" : label, used);
                TreeMap<String, String> enrolled = new TreeMap<>();
                enrolled.put("token_id", token.toString());
                enrolled.put("os", facts.os());
                enrolled.put("key_protection", facts.keyProtection());
                enrolled.put("credential_expires_at", device.credentialExpiresAt().toString());
                record(s, requestId, address, device, "device.enrolled", "device", device.deviceId(), device.name(),
                        enrolled);
                return Optional.of(new Result.Enrolled(device.deviceId(), device.fingerprint(),
                        device.credentialExpiresAt(), false));
            }
        }
    }

    /** FR-DEV-002/4 and the PA-11 proposal: the same key, within 24 hours, and the device still pending or active. */
    private Result repeat(StorageSession s, Row t, UUID token, String label, AgentKey key, Instant now,
            String requestId, String address) {
        Optional<DeviceRegistration.Existing> device = devices.find(s, t.getUuid("device_id"));
        boolean sameKey = device.isPresent() && key.fingerprint().equals(device.get().fingerprint());
        if (!sameKey) {
            return refuse(s, Reason.USED, token, label, requestId, address);
        }
        if (!now.isBefore(t.getInstant("used_at").plus(REPEAT_WINDOW))) {
            return refuse(s, Reason.EXPIRED, token, label, requestId, address);
        }
        DeviceRegistration.Existing d = device.get();
        if (!USABLE_DEVICE.contains(d.state()) || d.credentialEnded()) {
            return refuse(s, Reason.DEVICE_ENDED, token, label, requestId, address);
        }
        TreeMap<String, String> details = new TreeMap<>();
        details.put("token_id", token.toString());
        record(s, requestId, address, new DeviceRegistration.Enrolled(d.deviceId(), d.name(), d.fingerprint(),
                d.credentialExpiresAt()), "enrollment.repeated", "device", d.deviceId(), d.name(), details);
        return new Result.Enrolled(d.deviceId(), d.fingerprint(), d.credentialExpiresAt(), true);
    }

    private Result refuse(StorageSession s, Reason reason, UUID token, String label, String requestId,
            String address) {
        TreeMap<String, String> details = new TreeMap<>();
        details.put("reason", reason.code());
        AuditRecord record = new AuditRecord(requestId, ActorKind.DEVICE, null, null, address, "enrollment.refused",
                AuditResult.REFUSED, "enrollment_token", token, label == null ? "Enrollment token" : label, details);
        if (audit.recordFailureWithinLimit(s, record, RECORDS_PER_HOUR, RECORDS_PER_DAY).isEmpty()) {
            audit.count(s, CountedKind.ENROLLMENT_REFUSED, null);
        }
        return new Result.Refused();
    }

    /** No organization can be named: the platform log (D-160). */
    private Result refuseUnknown(String requestId, String address) {
        return storage.inPlatform(Access.READ_WRITE, s -> {
            TreeMap<String, String> details = new TreeMap<>();
            details.put("reason", Reason.UNKNOWN.code());
            AuditRecord record = new AuditRecord(requestId, ActorKind.DEVICE, null, null, address,
                    "enrollment.refused", AuditResult.REFUSED, null, null, null, details);
            if (audit.recordFailureWithinLimit(s, record, RECORDS_PER_HOUR, RECORDS_PER_DAY).isEmpty()) {
                audit.count(s, CountedKind.ENROLLMENT_REFUSED, null);
            }
            return new Result.Refused();
        });
    }

    private void record(StorageSession s, String requestId, String address, DeviceRegistration.Enrolled device,
            String action, String targetKind, UUID target, String targetName, TreeMap<String, String> details) {
        audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.DEVICE, device.deviceId(),
                shorten(device.name()), address, action, AuditResult.SUCCESS, targetKind, target, shorten(targetName),
                details));
    }

    /** The DER SubjectPublicKeyInfo in the body (standard Base64), or 422 {@code publicKey}. */
    static byte[] publicKey(String value) {
        if (value == null || value.length() > 200) {
            throw new EnrollmentInvalid("publicKey");
        }
        try {
            byte[] der = Base64.getDecoder().decode(value);
            if (!AgentKey.isP256(der)) {
                throw new EnrollmentInvalid("publicKey");
            }
            return der;
        } catch (IllegalArgumentException e) {
            throw new EnrollmentInvalid("publicKey");
        }
    }

    private static String shorten(String name) {
        return name == null || name.length() <= 200 ? name : name.substring(0, 200);
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
