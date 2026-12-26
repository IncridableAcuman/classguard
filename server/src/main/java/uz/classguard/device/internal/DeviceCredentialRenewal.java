package uz.classguard.device.internal;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.PublicKey;
import java.security.Signature;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.device.api.AgentIdentity;
import uz.classguard.device.api.DeviceRegistration;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.DeviceKeys;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;

/**
 * FR-AGENT-004: the agent renews its device credential (device map 13.14, certificate rotation).
 * <ol>
 * <li>{@link #renew}: over TLS with its present key, which must be at least {@link #DUE} old, the agent sends a new
 * P-256 public key and a proof: the new key's ECDSA signature (SHA-256) over {@link #proofText}. The server stores the
 * new credential next to the old one; both work. An earlier unconfirmed new credential of the device is ended
 * ({@code replaced}). A false or missing proof is refused and the old credential keeps working (criterion 4).</li>
 * <li>{@link #firstUse}: the first use of the new credential (the confirmation {@link #confirm}, or a heartbeat) ends
 * every older credential of the device ({@code renewed}) with the record {@code device.credential_renewed}
 * (criterion 3). Until then an interrupted renewal leaves the old credential working (criterion 2).</li>
 * </ol>
 * The new credential has its own 90 days ({@link DeviceRegistration#CREDENTIAL_LIFETIME}). A revoked or retired
 * device has no open credential, so no key of it is accepted.
 */
public class DeviceCredentialRenewal {

    /** FR-AGENT-004 precondition: the credential is older than 30 days. */
    public static final Duration DUE = Duration.ofDays(30);

    /** What a renewal gave. */
    public sealed interface Outcome {
        record Renewed(String fingerprint, Instant expiresAt) implements Outcome {
        }

        record Confirmed(Instant expiresAt, int ended) implements Outcome {
        }

        /** The present credential is younger than {@link #DUE} (409 {@code renewal_not_due}). */
        record NotDue(Instant dueAt) implements Outcome {
        }

        /** Confirmation with a credential that is not the newest of the device (409 {@code not_newest}). */
        record NotNewest() implements Outcome {
        }

        record Refused() implements Outcome {
        }

        record Suspended() implements Outcome {
        }

        record Invalid(String field) implements Outcome {
        }
    }

    private final Storage storage;
    private final AgentIdentity identity;
    private final AuditLog audit;
    private final AuditStorageState storageState;

    public DeviceCredentialRenewal(Storage storage, AgentIdentity identity, AuditLog audit,
            AuditStorageState storageState) {
        this.storage = storage;
        this.identity = identity;
        this.audit = audit;
        this.storageState = storageState;
    }

    /** The text the new key signs: binds the proof to the device, the old and the new key. */
    public static String proofText(UUID device, String oldFingerprint, String newFingerprint) {
        return "classguard-renew-v1\n" + device + "\n" + oldFingerprint + "\n" + newFingerprint;
    }

    public Outcome renew(String publicKey, String proof, String keyProtection, Object connectionCertificates,
            String address, String requestId) {
        Optional<PublicKey> key = DeviceKeys.parse(publicKey);
        if (key.isEmpty() || !DeviceKeys.isP256(key.get())) {
            return new Outcome.Invalid("publicKey");
        }
        if (keyProtection != null && (keyProtection.length() > 40 || !keyProtection.matches("[a-z0-9_-]+"))) {
            return new Outcome.Invalid("keyProtection");
        }
        byte[] signature;
        try {
            signature = proof == null ? null : Base64.getDecoder().decode(proof);
        } catch (IllegalArgumentException e) {
            signature = null;
        }
        if (signature == null || signature.length == 0 || signature.length > 200) {
            return new Outcome.Invalid("proof");
        }
        String newFingerprint = DeviceKeys.fingerprint(key.get());
        Optional<AgentIdentity.Claim> claim = identity.claim(connectionCertificates);
        if (claim.isEmpty()) {
            return new Outcome.Refused();
        }
        if (!verifies(key.get(), signature, proofText(claim.get().device(), claim.get().fingerprint(),
                newFingerprint))) {
            return new Outcome.Invalid("proof");
        }
        boolean taken = storage.inPlatform(Access.READ_ONLY, s -> s.queryOne(
                "SELECT device_id FROM lookup.device_credential(?)", newFingerprint).isPresent());
        if (taken || newFingerprint.equals(claim.get().fingerprint())) {
            return new Outcome.Invalid("publicKey");
        }
        OrganizationId organization = claim.get().organization();
        byte[] checkedSignature = signature;
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            AgentIdentity.Check check = identity.check(s, claim.get(), true);
            if (check instanceof AgentIdentity.Check.Suspended) {
                return new Outcome.Suspended();
            }
            if (!(check instanceof AgentIdentity.Check.Valid valid)) {
                return new Outcome.Refused();
            }
            Instant now = now(s);
            UUID device = claim.get().device();
            Row present = s.queryOne("SELECT id, started_at FROM app.device_credential WHERE device_id = ?"
                    + " AND fingerprint = ? AND ended_at IS NULL", device, claim.get().fingerprint()).orElseThrow();
            Row newest = s.queryOne("SELECT id, started_at, first_used_at FROM app.device_credential"
                    + " WHERE device_id = ? AND ended_at IS NULL ORDER BY started_at DESC, id LIMIT 1", device)
                    .orElseThrow();
            boolean replacing = !newest.getUuid("id").equals(present.getUuid("id"));
            if (!replacing && present.getInstant("started_at").isAfter(now.minus(DUE))) {
                return new Outcome.NotDue(present.getInstant("started_at").plus(DUE));
            }
            storageState.refuseOrdinaryChange();
            if (replacing) {
                s.update("UPDATE app.device_credential SET ended_at = greatest(?, started_at), end_reason ="
                        + " 'replaced' WHERE id = ? AND ended_at IS NULL", now, newest.getUuid("id"));
            }
            s.update("INSERT INTO app.device_credential (organization_id, id, device_id, fingerprint, key_protection,"
                    + " started_at) VALUES (?, ?, ?, ?, ?, ?)", organization, UUID.randomUUID(), device,
                    newFingerprint, keyProtection, now);
            s.update("INSERT INTO app.device_event (organization_id, id, device_id, occurred_at, type, summary)"
                    + " VALUES (?, ?, ?, ?, 'credential_requested', ?)", organization, UUID.randomUUID(), device,
                    now, "The agent asked for a new credential; the old one works until the new one is used.");
            TreeMap<String, String> details = new TreeMap<>();
            details.put("new_fingerprint", newFingerprint.substring(0, 16));
            details.put("proof_bytes", Integer.toString(checkedSignature.length));
            if (replacing) {
                details.put("replaced_unconfirmed", "true");
            }
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.DEVICE, device, valid.name(),
                    address, "device.credential_requested", AuditResult.SUCCESS, "device", device, valid.name(),
                    details));
            return new Outcome.Renewed(newFingerprint, now.plus(DeviceRegistration.CREDENTIAL_LIFETIME));
        });
    }

    /** The agent uses the new credential for the first time; only the newest credential of the device may confirm. */
    public Outcome confirm(Object connectionCertificates, String address, String requestId) {
        Optional<AgentIdentity.Claim> claim = identity.claim(connectionCertificates);
        if (claim.isEmpty()) {
            return new Outcome.Refused();
        }
        return storage.inOrganization(claim.get().organization(), Access.READ_WRITE, s -> {
            AgentIdentity.Check check = identity.check(s, claim.get(), true);
            if (check instanceof AgentIdentity.Check.Suspended) {
                return new Outcome.Suspended();
            }
            if (!(check instanceof AgentIdentity.Check.Valid valid)) {
                return new Outcome.Refused();
            }
            UUID device = claim.get().device();
            Row newest = s.queryOne("SELECT id, fingerprint, started_at FROM app.device_credential WHERE device_id = ?"
                    + " AND ended_at IS NULL ORDER BY started_at DESC, id LIMIT 1", device).orElseThrow();
            if (!newest.getString("fingerprint").equals(claim.get().fingerprint())) {
                return new Outcome.NotNewest();
            }
            int ended = firstUse(s, audit, storageState, claim.get().organization(), device, newest.getUuid("id"),
                    valid.name(), address, requestId);
            return new Outcome.Confirmed(newest.getInstant("started_at").plus(DeviceRegistration.CREDENTIAL_LIFETIME),
                    ended);
        });
    }

    /**
     * The first use of a credential: marks it used and ends every older open credential of the device. Returns how
     * many were ended; with none (the first credential after enrollment) nothing is recorded.
     */
    static int firstUse(StorageSession s, AuditLog audit, AuditStorageState storageState, OrganizationId organization,
            UUID device, UUID credential, String deviceName, String address, String requestId) {
        Instant now = now(s);
        s.update("UPDATE app.device_credential SET first_used_at = ? WHERE id = ? AND first_used_at IS NULL", now,
                credential);
        Instant started = s.queryOne("SELECT started_at FROM app.device_credential WHERE id = ?", credential)
                .orElseThrow().getInstant("started_at");
        boolean older = s.queryOne("SELECT id FROM app.device_credential WHERE device_id = ? AND ended_at IS NULL"
                + " AND started_at < ? LIMIT 1", device, started).isPresent();
        if (!older) {
            return 0;
        }
        storageState.refuseOrdinaryChange();
        int ended = s.update("UPDATE app.device_credential SET ended_at = greatest(?, started_at), end_reason ="
                + " 'renewed' WHERE device_id = ? AND ended_at IS NULL AND started_at < ?", now, device, started);
        s.update("INSERT INTO app.device_event (organization_id, id, device_id, occurred_at, type, summary)"
                + " VALUES (?, ?, ?, ?, 'credential_renewed', ?)", organization, UUID.randomUUID(), device, now,
                "The new credential is in use; the old one ended.");
        TreeMap<String, String> details = new TreeMap<>();
        details.put("ended", Integer.toString(ended));
        audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.DEVICE, device, deviceName, address,
                "device.credential_renewed", AuditResult.SUCCESS, "device", device, deviceName, details));
        return ended;
    }

    static boolean verifies(PublicKey key, byte[] signature, String text) {
        try {
            Signature verifier = Signature.getInstance("SHA256withECDSA");
            verifier.initVerify(key);
            verifier.update(text.getBytes(StandardCharsets.UTF_8));
            return verifier.verify(signature);
        } catch (GeneralSecurityException | RuntimeException e) {
            return false;
        }
    }

    private static Instant now(StorageSession s) {
        return s.queryOne("SELECT now() AS now").map(r -> r.getInstant("now"))
                .orElseThrow(() -> new IllegalStateException("credential renewal: no database time"));
    }
}
