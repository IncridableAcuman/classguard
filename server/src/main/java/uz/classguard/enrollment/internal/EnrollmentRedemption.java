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

    /** What the agent sends. {@link #toString()} never shows the token or the key. */
    public record Request(String token, String publicKey, String name, String os, String osVersion,
            String agentVersion, String keyProtection) {
        @Override
        public String toString() {
            return "Request[token=(hidden), publicKey=(hidden), os=" + os + ", agentVersion=" + agentVersion + "]";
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
    }

    private final Storage storage;
    private final AuditLog audit;
    private final AuditStorageState storageState;
    private final DeviceRegistration devices;
    private final SlidingWindowLimit failures;
    private final Clock clock;

    public EnrollmentRedemption(Storage storage, AuditLog audit, AuditStorageState storageState,
            DeviceRegistration devices, SlidingWindowLimit failures, Clock clock) {
        this.storage = storage;
        this.audit = audit;
        this.storageState = storageState;
        this.devices = devices;
        this.failures = failures;
        this.clock = clock;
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
            countLimited();
            return new Outcome.Limited(refusal.get().waitingTime());
        }
        boolean counts = true;
        try {
            Outcome outcome = decide(request, connectionCertificates, address, requestId);
            // D-159 counts failures only: a repeat (PA-11) is a success and needs the token and the private key.
            counts = !(outcome instanceof Outcome.Invalid) && !(outcome instanceof Outcome.Enrolled);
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
            return refuseInOrganization(organization, token, "key_not_proven", address, requestId);
        }

        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        try {
            return storage.inOrganization(organization, Access.READ_WRITE, s -> decideLocked(s, organization, token,
                    facts, now, address, requestId));
        } catch (StorageException.Conflict e) {
            if (!"23505".equals(e.sqlState())) {
                throw e;
            }
            // The same key became the credential of another device in parallel (unique fingerprint, AC-05.3).
            return refuseInOrganization(organization, token, "key_in_use", address, requestId);
        }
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
                DeviceRegistration.Registered device = devices.registerPending(s, facts, now, token, requestId,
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

    private Outcome refuseInOrganization(OrganizationId organization, UUID token, String reason, String address,
            String requestId) {
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            String label = s.queryOne("SELECT label FROM app.enrollment_token WHERE id = ?", token)
                    .map(r -> r.getString("label")).orElse(null);
            return refused(s, token, label, reason, address, requestId);
        });
    }

    private Outcome refused(StorageSession s, UUID token, String label, String reason, String address,
            String requestId) {
        refusal(s, token, label, reason, address, requestId);
        return new Outcome.Refused();
    }

    /** D-160: single record up to the FR-AUD-004/1 limits of this log, else counted into the 15-minute summary. */
    private void refusal(StorageSession s, UUID token, String label, String reason, String address,
            String requestId) {
        TreeMap<String, String> details = new TreeMap<>();
        details.put("reason", reason);
        AuditRecord record = new AuditRecord(requestId, ActorKind.DEVICE, null, null, address, "enrollment.refused",
                AuditResult.REFUSED, token == null ? null : "enrollment_token", token,
                token == null ? null : label == null ? "Enrollment token" : label, details);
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

    /**
     * D-160 Q7 (plan §7 item 2): an attempt refused by the address limit gets no single record, only a count in the
     * platform window. A failing count never changes the answer (429 stays 429).
     */
    private void countLimited() {
        try {
            storage.inPlatform(Access.READ_WRITE, s -> {
                audit.count(s, CountedKind.ENROLLMENT_REFUSED, null);
                return null;
            });
        } catch (RuntimeException e) {
            LOG.warn("enrollment: an address-limited attempt could not be counted ({})", e.getClass().getSimpleName());
        }
    }
}
